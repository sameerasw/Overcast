package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.os.SystemClock
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.features.weather.atSkyTime
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.model.WeatherSnapshot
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
)

internal suspend fun loadWidgetWeather(context: Context): WidgetWeather {
    WeatherRepository.ensureLoaded(context)
    val settings = SettingsRepository(context)
    val simulation = settings.getSimulatedWeather()
    val timeOverride = settings.getSimulatedTimeOfDay()
    val tempOverride = settings.getSimulatedTempC()
    val alertOverride = settings.getSimulatedAlertId()
    val real = WeatherRepository.state.value.snapshot
    val now = WeatherSimulation.timeFor(real, timeOverride, System.currentTimeMillis())
    val resolved = real?.let { if (simulation == null) it.atTime(now) { condition -> WeatherFormat.conditionLabel(context, condition) } else it }
    val simulated = resolved?.let { r -> simulation?.let { WeatherSimulation.apply(r, it) } ?: r }
    val snapshot = simulated?.let { WeatherSimulation.withTimeOfDay(it, timeOverride) }
        ?.let { s -> tempOverride?.let { s.copy(tempC = it) } ?: s }
        ?.let { s -> WeatherSimulation.alertsFor(alertOverride, System.currentTimeMillis())?.let { s.copy(alerts = it) } ?: s }
    val shown = snapshot?.atSkyTime(now)
    return WidgetWeather(
        snapshot = shown,
        now = now,
        timeOverride = timeOverride,
        units = WeatherUnits.from(settings),
        style = WeatherIconPacks.resolve(context, settings.getWeatherIconStyle()),
        effectSpec = shown?.takeIf { settings.isWeatherEffectsEnabled() }
            ?.let { simulation?.spec ?: WeatherEffectSpec.from(it) } ?: WeatherEffectSpec.None,
    )
}

internal object WidgetHub {
    private val _weather = MutableStateFlow<WidgetWeather?>(null)
    val weather: StateFlow<WidgetWeather?> = _weather.asStateFlow()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val loadLock = Mutex()
    private var loadedAt = 0L

    // Reuse the snapshot during a resize burst. Actual weather and settings updates
    // call refresh directly and never wait for this window to expire.
    suspend fun ensureLoaded(context: Context) = loadLock.withLock {
        if (_weather.value == null || SystemClock.elapsedRealtime() - loadedAt >= 30_000L) {
            load(context)
        }
    }

    suspend fun refresh(context: Context) = loadLock.withLock { load(context) }

    private suspend fun load(context: Context) {
        _weather.value = loadWidgetWeather(context)
        loadedAt = SystemClock.elapsedRealtime()
        configurationChanged()
    }

    fun configurationChanged() {
        _revision.update { it + 1 }
    }
}
