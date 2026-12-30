package com.sameerasw.overcast.weather.widget

import android.content.Context
import androidx.annotation.Keep
import com.google.gson.Gson
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.TimeZoneResolver
import com.sameerasw.overcast.weather.WeatherConfig
import com.sameerasw.overcast.weather.WeatherLocationMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.WeatherProviders
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Keep
internal data class PlaceWeather(val snapshot: WeatherSnapshot, val latitude: Double, val longitude: Double, val sourceId: String) {
    fun isFresh(sourceId: String, now: Long, maxAgeMs: Long): Boolean = this.sourceId == sourceId && now - snapshot.updatedAt < maxAgeMs
}

@Keep
private data class SavedPlaceWeather(val places: Map<String, PlaceWeather>)

// Weather for widgets that show somewhere other than the app does.
internal object WidgetPlaces {
    private const val CACHE_FILE = "widget_places.json"
    private const val PARALLEL_FETCHES = 4

    private val gson = Gson()
    private val loadLock = Mutex()
    private val refreshLock = Mutex()

    @Volatile private var entries: Map<String, PlaceWeather>? = null

    fun followsApp(context: Context, location: WidgetLocation): Boolean {
        val config = WeatherRepository.config(context)
        return when (location) {
            WidgetLocation.App -> true
            WidgetLocation.Device -> config.locationMode == WeatherLocationMode.DEVICE
            is WidgetLocation.Place -> config.locationMode == WeatherLocationMode.MANUAL &&
                config.manualLocation?.let { location.place.sameSpotAs(it.latitude, it.longitude) } == true
        }
    }

    suspend fun snapshot(context: Context, location: WidgetLocation): WeatherSnapshot? {
        val shared = if (followsApp(context, location)) WeatherRepository.state.value.snapshot else null
        return shared ?: if (location == WidgetLocation.App) null else load(context)[location.key]?.snapshot
    }

    suspend fun spot(context: Context, location: WidgetLocation): WeatherLocation? =
        if (location is WidgetLocation.Place) location.spot else load(context)[location.key]?.let { WeatherLocation(it.latitude, it.longitude) }

    // Covers every placed widget unless one location is given. Returns true when something new was stored.
    suspend fun refresh(context: Context, maxAgeMs: Long, only: List<WidgetLocation>? = null): Boolean {
        val wanted = (only ?: WeatherWidgetUpdater.placedLocations(context)).filter { it != WidgetLocation.App }
        if (only != null && wanted.isEmpty()) return false
        WeatherRepository.ensureLoaded(context)
        return refreshLock.withLock {
            val known = load(context)
            val config = WeatherRepository.config(context)
            val frozen = SettingsRepository(context).isApiFrozen()
            val next = if (only == null) known.filterKeys { key -> wanted.any { it.key == key } }.toMutableMap() else known.toMutableMap()
            suspend fun updated(location: WidgetLocation): PlaceWeather? {
                val entry = known[location.key]
                return when {
                    followsApp(context, location) -> sharedWithApp(location, config)
                    entry != null && (frozen || entry.isFresh(config.providerId, System.currentTimeMillis(), maxAgeMs)) -> null
                    else -> fetch(context, location, config)
                }
            }
            wanted.chunked(PARALLEL_FETCHES).forEach { group ->
                coroutineScope { group.map { location -> async { location.key to updated(location) } }.awaitAll() }
                    .forEach { (key, weather) -> if (weather != null) next[key] = weather }
            }
            if (next == known) return@withLock false
            entries = next
            save(context, next)
            true
        }
    }

    suspend fun openInApp(context: Context, key: String) {
        val location = WeatherWidgetUpdater.placedLocations(context).firstOrNull { it.key == key } ?: return
        if (followsApp(context, location)) return
        val settings = SettingsRepository(context)
        when (location) {
            WidgetLocation.App -> return
            WidgetLocation.Device -> settings.setWeatherLocationMode("device")
            is WidgetLocation.Place -> {
                settings.setWeatherManualLocation(location.place.latitude, location.place.longitude, location.place.name)
                settings.setWeatherLocationMode("manual")
            }
        }
        val known = load(context)[location.key]
        WeatherRepository.switchTo(context, known?.snapshot, known?.let { WeatherLocation(it.latitude, it.longitude, it.snapshot.locationName) })
        WeatherRepository.refresh(context, force = true)
    }

    // Kept so the widget still has weather when the app moves on to another place.
    private fun sharedWithApp(location: WidgetLocation, config: WeatherConfig): PlaceWeather? {
        val snapshot = WeatherRepository.state.value.snapshot ?: return null
        val spot = WeatherRepository.lastFetchLocation() ?: return null
        if (location is WidgetLocation.Place && !location.place.sameSpotAs(spot.latitude, spot.longitude)) return null
        return PlaceWeather(snapshot, spot.latitude, spot.longitude, config.providerId)
    }

    private suspend fun fetch(context: Context, location: WidgetLocation, config: WeatherConfig): PlaceWeather? {
        val spot = when (location) {
            is WidgetLocation.Place -> location.spot
            else -> DeviceLocationSource.current(context) ?: return null
        }
        val chosen = WeatherProviders.byId(config.providerId)
        // A source with a daily request limit is already used up by the app's own refreshes.
        val usable = chosen.minRefreshMinutes == 0 && chosen.covers(spot) && (!chosen.requiresApiKey || !config.apiKey.isNullOrBlank())
        for (source in listOfNotNull(chosen.takeIf { usable }, WeatherProviders.default).distinct()) {
            try {
                val fetched = source.fetch(spot, config.apiKey.takeIf { source === chosen })
                val snapshot = fetched.copy(zoneId = fetched.zoneId ?: TimeZoneResolver.resolve(context, spot), conditionTextLanguage = context.resources.configuration.locales[0].language, latitude = spot.latitude, longitude = spot.longitude)
                return PlaceWeather(snapshot, spot.latitude, spot.longitude, config.providerId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return null
    }

    private suspend fun load(context: Context): Map<String, PlaceWeather> = entries ?: loadLock.withLock {
        entries ?: withContext(Dispatchers.IO) {
            runCatching { gson.fromJson(file(context).readText(), SavedPlaceWeather::class.java).places }.getOrNull().orEmpty()
        }.also { entries = it }
    }

    private suspend fun save(context: Context, places: Map<String, PlaceWeather>) = withContext(Dispatchers.IO) {
        runCatching { file(context).writeText(gson.toJson(SavedPlaceWeather(places))) }
        Unit
    }

    private fun file(context: Context) = File(context.applicationContext.cacheDir, CACHE_FILE)
}
