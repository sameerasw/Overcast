package com.sameerasw.overcast.weather.scene

import com.sameerasw.overcast.weather.effects.lightningGlow
import com.sameerasw.overcast.weather.model.WeatherCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneWeatherTest {
    private fun weather(condition: WeatherCondition, humidity: Int? = 50) = SceneWeather.of(condition, humidity)

    @Test fun clearDryAirChangesNothing() {
        assertEquals(SceneWeather.Clear, weather(WeatherCondition.CLEAR))
        assertEquals(SceneWeather.Clear, weather(WeatherCondition.CLEAR, humidity = null))
    }

    @Test fun fogIsHaziestAndHumidityAddsALittle() {
        assertTrue(weather(WeatherCondition.FOG).haze > weather(WeatherCondition.HEAVY_RAIN).haze)
        assertTrue(weather(WeatherCondition.CLEAR, humidity = 95).haze in 0.1f..0.25f)
        assertEquals(1f, weather(WeatherCondition.FOG, humidity = 100).haze, 0f)
    }

    @Test fun onlySnowAndSleetSettle() {
        assertTrue(weather(WeatherCondition.SNOW).snow > weather(WeatherCondition.SLEET).snow)
        assertEquals(0f, weather(WeatherCondition.HAIL).snow, 0f)
        assertEquals(0f, weather(WeatherCondition.RAIN).snow, 0f)
    }

    @Test fun lightningFlashesBrieflyOncePerCycle() {
        val lit = (0 until 6_000).count { lightningGlow(it / 1000f) > 0f }
        assertTrue(lit in 100..500)
    }
}
