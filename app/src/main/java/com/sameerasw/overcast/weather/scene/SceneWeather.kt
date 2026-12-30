package com.sameerasw.overcast.weather.scene

import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot

private const val MUGGY_HUMIDITY = 80
private const val MUGGY_HAZE = 0.25f

// What the weather does to the scene itself. Both run from 0 to 1.
internal data class SceneWeather(val haze: Float = 0f, val snow: Float = 0f) {
    companion object {
        val Clear = SceneWeather()

        fun of(snapshot: WeatherSnapshot): SceneWeather = of(snapshot.condition, snapshot.humidity)

        fun of(condition: WeatherCondition, humidity: Int?): SceneWeather {
            val weather = when (condition) {
                WeatherCondition.FOG -> SceneWeather(haze = 0.95f)
                WeatherCondition.DRIZZLE -> SceneWeather(haze = 0.3f)
                WeatherCondition.RAIN -> SceneWeather(haze = 0.45f)
                WeatherCondition.HEAVY_RAIN -> SceneWeather(haze = 0.65f)
                WeatherCondition.THUNDERSTORM -> SceneWeather(haze = 0.5f)
                WeatherCondition.SLEET -> SceneWeather(haze = 0.45f, snow = 0.4f)
                WeatherCondition.SNOW -> SceneWeather(haze = 0.5f, snow = 1f)
                WeatherCondition.HAIL -> SceneWeather(haze = 0.4f)
                WeatherCondition.CLOUDY -> SceneWeather(haze = 0.1f)
                else -> Clear
            }
            val muggy = (((humidity ?: 0) - MUGGY_HUMIDITY) / (100f - MUGGY_HUMIDITY)).coerceIn(0f, 1f) * MUGGY_HAZE
            return weather.copy(haze = (weather.haze + muggy).coerceAtMost(1f))
        }
    }
}
