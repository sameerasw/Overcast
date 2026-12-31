package com.sameerasw.overcast.weather

import android.content.Context
import android.location.Location
import androidx.annotation.Keep
import com.google.gson.Gson
import java.util.Locale
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.alerts.EarthquakeAlerts
import com.sameerasw.overcast.weather.alerts.PublicAlerts
import com.sameerasw.overcast.weather.alerts.TsunamiBulletins
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import com.sameerasw.overcast.weather.location.WeatherPlaces
import com.sameerasw.overcast.weather.model.WeatherError
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.model.WeatherState
import com.sameerasw.overcast.weather.provider.WeatherProviderException
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.provider.WeatherProviders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object WeatherRepository {
    private const val CACHE_FILE = "weather_cache.json"
    private const val MIN_INTERVAL_MS = 5 * 60_000L
    private const val MOVED_THRESHOLD_M = 3_000f
    private const val PRECISE_MOVED_THRESHOLD_M = 1_000f
    private const val MAX_LOCATION_AGE_MS = 3 * 60 * 60_000L

    private val gson = Gson()
    private val mutex = Mutex()
    private val _state = MutableStateFlow(WeatherState())
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    private var cache = WeatherCache()
    @Volatile private var loaded = false
    val isLoaded: Boolean get() = loaded

    @Keep
    private data class WeatherCache(
        val snapshot: WeatherSnapshot? = null,
        val lastDeviceLocation: WeatherLocation? = null,
        val lastDeviceLocationAt: Long? = null,
        val notifiedAlertIds: Set<String>? = null,
        val lastFetchKey: String? = null,
        val lastFetchLocation: WeatherLocation? = null,
    )

    fun config(context: Context): WeatherConfig = SettingsWeatherConfig(SettingsRepository(context.applicationContext))

    suspend fun ensureLoaded(context: Context) {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            cache = withContext(Dispatchers.IO) {
                try {
                    File(context.applicationContext.cacheDir, CACHE_FILE).takeIf { it.exists() }?.readText()
                        ?.let { gson.fromJson(it, WeatherCache::class.java) } ?: WeatherCache()
                } catch (_: Exception) {
                    WeatherCache()
                }
            }
            loaded = true
            WeatherTime.update(cache.snapshot)
            _state.update { it.copy(snapshot = cache.snapshot) }
        }
    }

    fun lastFetchLocation(): WeatherLocation? = cache.lastFetchLocation

    suspend fun lastKnownLocation(context: Context): WeatherLocation? {
        val app = context.applicationContext
        ensureLoaded(app)
        cache.lastFetchLocation?.let { return it }
        val config = config(app)
        return when (config.locationMode) {
            WeatherLocationMode.MANUAL -> config.manualLocation
            WeatherLocationMode.DEVICE -> cache.lastDeviceLocation ?: DeviceLocationSource.current(app)
        }
    }

    fun isStale(context: Context): Boolean {
        val snapshot = _state.value.snapshot ?: return true
        val settings = config(context)
        val interval = maxOf(settings.refreshIntervalMinutes, WeatherProviders.byId(settings.providerId).minRefreshMinutes) * 60_000L
        return System.currentTimeMillis() - snapshot.updatedAt >= interval
    }

    // Returns true when fresh data was stored. Picking the current location only takes where the phone is now, never where it was earlier.
    suspend fun refresh(context: Context, force: Boolean = false, fallbackToSaved: Boolean = false, pickedCurrent: Boolean = false): Boolean {
        val refreshed = refreshForecast(context, force, fallbackToSaved, pickedCurrent)
        if (refreshed) {
            WeatherWidgetUpdater.refreshPlacesLater(context, config(context).refreshIntervalMinutes * 60_000L)
            refreshPublicAlerts(context.applicationContext)
            refreshEarthquakes(context.applicationContext)
        }
        return refreshed
    }

    // Runs after the forecast is shown, so a slow alert server never holds it back. The alerts already known stay if this fails.
    private suspend fun refreshPublicAlerts(app: Context) {
        val (snapshot, location) = mutex.withLock { cache.snapshot to cache.lastFetchLocation }
        if (snapshot == null || location == null || WeatherProviders.byId(snapshot.providerId).hasAlerts) return
        val alerts = try {
            PublicAlerts.fetch(location)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        val changed = mutex.withLock {
            val latest = cache.snapshot?.takeIf { it.updatedAt == snapshot.updatedAt && it.providerId == snapshot.providerId && it.alerts != alerts }
                ?: return@withLock false
            val updated = latest.copy(alerts = alerts)
            cache = cache.copy(snapshot = updated)
            persist(app)
            _state.update { it.copy(snapshot = updated) }
            true
        }
        if (changed) WeatherWidgetUpdater.updateAll(app)
    }

    suspend fun refreshEarthquakes(app: Context) {
        val (snapshot, location) = mutex.withLock { cache.snapshot to cache.lastFetchLocation }
        if (snapshot == null || location == null) return
        val earthquakes = try {
            if (SettingsRepository(app).isEarthquakeAlertsEnabled()) TsunamiBulletins.attach(EarthquakeAlerts.fetch(app, location)) else emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        mutex.withLock {
            val latest = cache.snapshot?.takeIf { it.updatedAt == snapshot.updatedAt && it.providerId == snapshot.providerId && it.earthquakes != earthquakes }
                ?: return@withLock
            val updated = latest.copy(earthquakes = earthquakes)
            cache = cache.copy(snapshot = updated)
            persist(app)
            _state.update { it.copy(snapshot = updated) }
        }
    }

    private suspend fun refreshForecast(context: Context, force: Boolean, fallbackToSaved: Boolean, pickedCurrent: Boolean): Boolean {
        val app = context.applicationContext
        ensureLoaded(app)
        return mutex.withLock {
            val current = _state.value.snapshot
            if (current != null && SettingsRepository(app).isApiFrozen()) return@withLock false
            if (!force && current != null && System.currentTimeMillis() - current.updatedAt < MIN_INTERVAL_MS) {
                return@withLock false
            }
            val config = config(app)
            val provider = WeatherProviders.byId(config.providerId)
            if (provider.requiresApiKey && config.apiKey.isNullOrBlank()) {
                _state.update { it.copy(error = WeatherError.MissingApiKey, loading = false) }
                return@withLock false
            }
            _state.update { it.copy(loading = true) }
            val location = resolveLocation(app, config, pickedCurrent)
                ?: if (fallbackToSaved) fallbackLocation(app, config) else null
            if (location == null) {
                val error = if (config.locationMode == WeatherLocationMode.DEVICE && !DeviceLocationSource.hasPermission(app)) {
                    WeatherError.LocationPermission
                } else {
                    WeatherError.NoLocation
                }
                _state.update { it.copy(error = error, loading = false) }
                return@withLock false
            }
            val fetchKey = "${provider.id}:${"%.2f".format(Locale.US, location.latitude)},${"%.2f".format(Locale.US, location.longitude)}"
            if (provider.minRefreshMinutes > 0 && current != null && cache.lastFetchKey == fetchKey &&
                System.currentTimeMillis() - current.updatedAt < provider.minRefreshMinutes * 60_000L
            ) {
                _state.update { it.copy(loading = false) }
                return@withLock false
            }
            try {
                val language = context.resources.configuration.locales[0].language
                val fetched = provider.fetch(location, config.apiKey).copy(conditionTextLanguage = language)
                    .let { if (SettingsRepository(app).isFillGapsEnabled()) ForecastGaps.fill(app, it, location) else it }
                val knownAlerts = current?.alerts?.takeIf { !provider.hasAlerts && cache.lastFetchKey == fetchKey }
                val snapshot = fetched.copy(
                    zoneId = fetched.zoneId ?: TimeZoneResolver.resolve(app, location),
                    alerts = knownAlerts ?: fetched.alerts,
                    earthquakes = current?.earthquakes?.takeIf { cache.lastFetchKey == fetchKey },
                    latitude = location.latitude,
                    longitude = location.longitude,
                )
                cache = cache.copy(snapshot = snapshot, lastFetchKey = fetchKey, lastFetchLocation = location)
                persist(app)
                ForecastChangeTracker.record(current, snapshot)
                WeatherTime.update(snapshot)
                _state.value = WeatherState(snapshot = snapshot)
                WeatherWidgetUpdater.updateAll(app)
                true
            } catch (e: WeatherProviderException) {
                val error = when (e.reason) {
                    WeatherProviderException.Reason.INVALID_KEY -> WeatherError.InvalidApiKey
                    WeatherProviderException.Reason.RATE_LIMITED -> WeatherError.RateLimited
                    WeatherProviderException.Reason.NETWORK -> WeatherError.Network
                    WeatherProviderException.Reason.BAD_RESPONSE -> WeatherError.Unknown(e.message)
                }
                _state.update { it.copy(error = error, loading = false) }
                false
            } catch (e: Exception) {
                _state.update { it.copy(error = WeatherError.Unknown(e.message), loading = false) }
                false
            }
        }
    }

    // Shows weather already loaded for a new location, so the app doesn't go blank while it refreshes.
    suspend fun switchTo(context: Context, snapshot: WeatherSnapshot?, location: WeatherLocation?) {
        val app = context.applicationContext
        ensureLoaded(app)
        mutex.withLock {
            cache = cache.copy(snapshot = snapshot, lastFetchKey = null, lastFetchLocation = location ?: cache.lastFetchLocation)
            persist(app)
            WeatherTime.update(snapshot)
            _state.value = WeatherState(snapshot = snapshot)
        }
    }

    suspend fun clear(context: Context) {
        ensureLoaded(context)
        mutex.withLock {
            cache = cache.copy(snapshot = null)
            persist(context.applicationContext)
            WeatherTime.update(null)
            _state.value = WeatherState()
        }
    }

    // Returns the ids that haven't been announced yet and records them as announced.
    suspend fun takeUnnotifiedAlerts(context: Context, ids: Collection<String>): Set<String> {
        ensureLoaded(context)
        return mutex.withLock {
            val notified = cache.notifiedAlertIds.orEmpty()
            val fresh = ids.filterNot { it in notified }.toSet()
            if (fresh.isNotEmpty()) {
                val activeIds = _state.value.snapshot?.alerts?.map { it.id }?.toSet().orEmpty()
                cache = cache.copy(notifiedAlertIds = (notified.filter { it in activeIds } + fresh).toSet())
                persist(context.applicationContext)
            }
            fresh
        }
    }

    private fun fallbackLocation(context: Context, config: WeatherConfig): WeatherLocation? =
        if (config.locationMode == WeatherLocationMode.DEVICE) cache.lastDeviceLocation else savedFallback(context)

    suspend fun hasMoved(context: Context): Boolean {
        val app = context.applicationContext
        ensureLoaded(app)
        if (config(app).locationMode != WeatherLocationMode.DEVICE) return false
        val now = DeviceLocationSource.current(app) ?: return false
        // Where the shown weather is for. The phone's own location is known even when loading weather for it failed.
        val last = cache.lastFetchLocation ?: return true
        val result = FloatArray(1)
        Location.distanceBetween(last.latitude, last.longitude, now.latitude, now.longitude, result)
        return result[0] > if (DeviceLocationSource.hasPrecisePermission(app)) PRECISE_MOVED_THRESHOLD_M else MOVED_THRESHOLD_M
    }

    private fun savedFallback(context: Context): WeatherLocation? =
        WeatherPlaces(context).saved().firstOrNull()?.let { WeatherLocation(it.latitude, it.longitude, it.name) }

    private suspend fun resolveLocation(context: Context, config: WeatherConfig, pickedCurrent: Boolean): WeatherLocation? =
        when (config.locationMode) {
            WeatherLocationMode.MANUAL -> config.manualLocation
            WeatherLocationMode.DEVICE -> {
                val fresh = DeviceLocationSource.current(context, pickedCurrent)
                if (fresh != null) {
                    cache = cache.copy(lastDeviceLocation = fresh, lastDeviceLocationAt = System.currentTimeMillis())
                    fresh
                } else if (pickedCurrent) {
                    null
                } else {
                    val age = System.currentTimeMillis() - (cache.lastDeviceLocationAt ?: 0L)
                    cache.lastDeviceLocation.takeIf { DeviceLocationSource.hasPermission(context) && age < MAX_LOCATION_AGE_MS }
                }
            }
        }

    private suspend fun persist(context: Context) = withContext(Dispatchers.IO) {
        try {
            File(context.cacheDir, CACHE_FILE).writeText(gson.toJson(cache))
        } catch (_: Exception) {
        }
    }
}
