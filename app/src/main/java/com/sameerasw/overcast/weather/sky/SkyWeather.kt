package com.sameerasw.overcast.weather.sky

import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.effects.WeatherSimulationPreset
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val CURRENT_REACH_MS = 30 * 60_000L
private const val CURRENT_MAX_AGE_MS = 2 * 60 * 60_000L
private const val HOURLY_REACH_MS = 2 * 60 * 60_000L
private const val CALM_DRIFT = 0.006f
private const val DRIFT_PER_KPH = 0.0006f

/** Everything runs from 0 to 1 except drift, which is how far the clouds move east and north each second. */
class SkyWeather(
    val cover: Float = 0f,
    val fog: Float = 0f,
    val gloom: Float = 0f,
    val driftEast: Float = CALM_DRIFT,
    val driftNorth: Float = 0f,
    val rain: Float = 0f,
    val snow: Float = 0f,
    val hail: Float = 0f,
    val lightning: Float = 0f,
) {
    companion object {
        val Clear = SkyWeather()
    }
}

// Beyond the forecast the sky is taken as clear.
fun WeatherSnapshot.skyWeatherAt(millis: Long, now: Long = System.currentTimeMillis()): SkyWeather {
    if (abs(millis - now) <= CURRENT_REACH_MS && now - updatedAt <= CURRENT_MAX_AGE_MS) {
        return skyWeather(condition, extras?.cloudCover, windKph, extras?.windDirectionDeg)
    }
    val hour = hourly.minByOrNull { abs(it.timeMillis - millis) }?.takeIf { abs(it.timeMillis - millis) <= HOURLY_REACH_MS } ?: return SkyWeather.Clear
    return skyWeather(hour.condition, hour.cloudCover, hour.windKph, hour.windDirectionDeg)
}

// A simulated sky ignores the reported cover, which belongs to the real weather.
fun WeatherSimulationPreset.skyWeather(snapshot: WeatherSnapshot): SkyWeather {
    val clouds = spec.layers.firstOrNull { it is WeatherEffectLayer.Clouds }?.intensity
    val fog = spec.layers.firstOrNull { it is WeatherEffectLayer.Fog }?.intensity ?: 0f
    val base = skyWeather(
        condition = WeatherSimulation.apply(snapshot, this).condition,
        cloudCover = clouds?.let { (it * 100).roundToInt() },
        windKph = snapshot.windKph,
        windFrom = snapshot.extras?.windDirectionDeg,
    )
    return SkyWeather(
        cover = base.cover,
        fog = fog,
        gloom = base.gloom,
        driftEast = base.driftEast,
        driftNorth = base.driftNorth,
        rain = spec.layers.firstOrNull { it is WeatherEffectLayer.Rain }?.intensity ?: 0f,
        snow = spec.layers.firstOrNull { it is WeatherEffectLayer.Snow }?.intensity ?: 0f,
        hail = spec.layers.firstOrNull { it is WeatherEffectLayer.Hail }?.intensity ?: 0f,
        lightning = spec.layers.firstOrNull { it is WeatherEffectLayer.Lightning }?.intensity ?: 0f,
    )
}

private fun skyWeather(condition: WeatherCondition, cloudCover: Int?, windKph: Double?, windFrom: Double?): SkyWeather {
    val reported = cloudCover?.let { it / 100f }
    val cover = when (condition) {
        WeatherCondition.CLEAR -> (reported ?: 0f).coerceAtMost(0.25f)
        WeatherCondition.PARTLY_CLOUDY -> reported ?: 0.45f
        WeatherCondition.CLOUDY -> reported ?: 0.9f
        WeatherCondition.FOG, WeatherCondition.UNKNOWN -> reported ?: 0f
        WeatherCondition.DRIZZLE, WeatherCondition.SLEET, WeatherCondition.SNOW -> (reported ?: 0.9f).coerceAtLeast(0.75f)
        WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.HAIL, WeatherCondition.THUNDERSTORM -> (reported ?: 1f).coerceAtLeast(0.85f)
    }
    val gloom = when (condition) {
        WeatherCondition.DRIZZLE, WeatherCondition.SLEET -> 0.3f
        WeatherCondition.RAIN, WeatherCondition.HAIL -> 0.5f
        WeatherCondition.HEAVY_RAIN -> 0.75f
        WeatherCondition.THUNDERSTORM -> 0.9f
        else -> 0f
    }
    val rain = when (condition) {
        WeatherCondition.DRIZZLE -> 0.3f
        WeatherCondition.SLEET -> 0.45f
        WeatherCondition.RAIN -> 0.6f
        WeatherCondition.THUNDERSTORM -> 0.8f
        WeatherCondition.HEAVY_RAIN -> 1f
        else -> 0f
    }
    val speed = CALM_DRIFT + DRIFT_PER_KPH * (windKph ?: 0.0).toFloat()
    // Wind direction is where it blows from.
    val heading = Math.toRadians((windFrom ?: 270.0) + 180.0)
    return SkyWeather(
        cover = cover.coerceIn(0f, 1f),
        fog = if (condition == WeatherCondition.FOG) 1f else 0f,
        gloom = gloom,
        driftEast = speed * sin(heading).toFloat(),
        driftNorth = speed * cos(heading).toFloat(),
        rain = rain,
        snow = when (condition) {
            WeatherCondition.SNOW -> 0.75f
            WeatherCondition.SLEET -> 0.4f
            else -> 0f
        },
        hail = if (condition == WeatherCondition.HAIL) 0.8f else 0f,
        lightning = if (condition == WeatherCondition.THUNDERSTORM) 1f else 0f,
    )
}
