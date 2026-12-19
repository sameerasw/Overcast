package com.sameerasw.overcast.weather.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherSnapshotTest {
    @Test
    fun `projects only an hourly forecast that covers the requested time`() {
        val forecastStart = 3_600_000L
        val forecast = HourlyForecast(
            timeMillis = forecastStart,
            tempC = 25.0,
            condition = WeatherCondition.RAIN,
            isDay = true,
            chanceOfRain = 80,
        )
        val snapshot = WeatherSnapshot(
            locationName = "Test location",
            region = "",
            tempC = 18.0,
            feelsLikeC = 17.0,
            condition = WeatherCondition.CLEAR,
            conditionText = "Clear",
            isDay = true,
            humidity = null,
            windKph = 0.0,
            chanceOfRain = 0,
            highC = 25.0,
            lowC = 18.0,
            hourly = listOf(forecast),
            alerts = emptyList(),
            updatedAt = 0L,
            providerId = "test",
        )

        val during = snapshot.atTime(forecastStart)
        assertEquals(forecast.tempC, during.tempC, 0.0)
        assertEquals(forecast.condition, during.condition)

        for (time in listOf(forecastStart - 1, forecastStart + 3_600_000L)) {
            val outside = snapshot.atTime(time)
            assertEquals(snapshot.tempC, outside.tempC, 0.0)
            assertEquals(snapshot.condition, outside.condition)
        }
    }
}
