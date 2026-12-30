package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.adviceLines
import com.sameerasw.overcast.ui.features.weather.atSkyTime
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.ai.AiAdvisor
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class WidgetWeather(
    val snapshot: WeatherSnapshot?,
    val now: Long,
    val timeOverride: String?,
    val units: WeatherUnits,
    val style: WeatherIconSet,
    val effectSpec: WeatherEffectSpec,
    val ownPlace: String? = null,
    val location: WidgetLocation = WidgetLocation.App,
    val brief: String? = null,
    val latitude: Double? = null,
    val scene: LocationScene? = null,
    val light: Boolean = false,
) {
    fun withScene(scene: LocationScene?) =
        WidgetWeather(snapshot, now, timeOverride, units, style, effectSpec, ownPlace, location, brief, latitude, scene, light)

    fun withPlaceName(): WidgetWeather {
        val name = ownPlace ?: (snapshot?.locationName?.takeIf { it.isNotBlank() } ?: (location as? WidgetLocation.Place)?.place?.name)?.let(DemoMode::name)
        return WidgetWeather(snapshot, now, timeOverride, units, style, effectSpec, name, location, brief, latitude, scene, light)
    }

    fun hasLightSky(mode: WidgetBackground): Boolean = light && mode == WidgetBackground.AMBIENT
}

internal fun usesLightSky(fullLight: Boolean, themeMode: String, systemDark: Boolean): Boolean = fullLight && when (themeMode) {
    SettingsRepository.THEME_LIGHT -> true
    SettingsRepository.THEME_DARK -> false
    else -> !systemDark
}

internal fun Context.isSystemDark(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

internal suspend fun loadWidgetWeather(context: Context, location: WidgetLocation = WidgetLocation.App, showsScene: Boolean = false): WidgetWeather {
    WeatherRepository.ensureLoaded(context)
    val settings = SettingsRepository(context)
    val simulation = settings.getSimulatedWeather()
    val timeOverride = settings.getSimulatedTimeOfDay()
    val tempOverride = settings.getSimulatedTempC()
    val alertOverride = settings.getSimulatedAlertId()
    val real = WidgetPlaces.snapshot(context, location)
    val now = WeatherSimulation.timeFor(real, timeOverride, System.currentTimeMillis())
    val resolved = real?.let { if (simulation == null) it.atTime(now) { condition -> WeatherFormat.conditionLabel(context, condition) } else it }
    val simulated = resolved?.let { r -> simulation?.let { WeatherSimulation.apply(r, it, context) } ?: r }
    val snapshot = simulated?.let { WeatherSimulation.withTimeOfDay(it, timeOverride) }
        ?.let { s -> tempOverride?.let { s.copy(tempC = it) } ?: s }
        ?.let { s -> WeatherSimulation.alertsFor(alertOverride, System.currentTimeMillis(), context)?.let { s.copy(alerts = it) } ?: s }
    val shown = snapshot?.atSkyTime(now)
    val units = WeatherUnits.from(settings)
    return WidgetWeather(
        snapshot = shown,
        now = now,
        timeOverride = timeOverride,
        units = units,
        style = WeatherIconPacks.resolve(context, settings.getWeatherIconStyle()),
        effectSpec = shown?.takeIf { settings.isWeatherEffectsEnabled() }
            ?.let { simulation?.spec ?: WeatherEffectSpec.from(it) } ?: WeatherEffectSpec.None,
        ownPlace = shown?.locationName?.takeIf { location != WidgetLocation.App && it.isNotBlank() }?.let(DemoMode::name),
        location = location,
        brief = real?.let { AiAdvisor.cached(context, it, units) }?.let { adviceLines(it).joinToString(" ") },
        latitude = if (WidgetPlaces.followsApp(context, location)) WeatherRepository.lastFetchLocation()?.latitude else WidgetPlaces.spot(context, location)?.latitude,
        scene = if (showsScene) WidgetScenes.scene(context, location, shown?.locationName) else null,
        light = usesLightSky(settings.isFullLightModeEnabled(), settings.getThemeMode(), context.isSystemDark()),
    )
}

internal object WidgetHub {
    private val _weather = MutableStateFlow<Map<String, WidgetWeather>>(emptyMap())
    val weather: StateFlow<Map<String, WidgetWeather>> = _weather.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val loadLock = Mutex()
    private var loadedAt = 0L

    // Reuse the snapshot during a resize burst. Actual weather and settings updates
    // call refresh directly and never wait for this window to expire.
    suspend fun ensureLoaded(context: Context, id: GlanceId) {
        val locations = WidgetConfigStore(context).locations(GlanceAppWidgetManager(context).getAppWidgetId(id))
        loadLock.withLock {
            if (locations.any { it.key !in _weather.value } || SystemClock.elapsedRealtime() - loadedAt >= 30_000L) load(context, locations)
        }
    }

    suspend fun refresh(context: Context, extra: List<WidgetLocation> = emptyList()) = loadLock.withLock { load(context, extra + WidgetLocation.App) }

    // Earlier places stay in the map, so a widget still showing one isn't blanked before it hears about its new location.
    private suspend fun load(context: Context, extra: List<WidgetLocation>) {
        val locations = (WeatherWidgetUpdater.placedLocations(context) + extra).distinctBy { it.key }
        val scenic = WeatherWidgetUpdater.sceneLocations(context)
        val loaded = locations.associate { it.key to loadWidgetWeather(context, it, showsScene = it.key in scenic) }
        _weather.update { it + loaded }
        loadedAt = SystemClock.elapsedRealtime()
        configurationChanged()
    }

    fun configurationChanged() {
        _revision.update { it + 1 }
    }
}
