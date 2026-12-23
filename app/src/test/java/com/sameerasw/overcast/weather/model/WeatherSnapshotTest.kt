package com.sameerasw.overcast.weather.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

        val during = snapshot.atTime(forecastStart) { it.name }
        assertEquals(forecast.tempC, during.tempC, 0.0)
        assertEquals(forecast.condition, during.condition)

        for (time in listOf(forecastStart - 1, forecastStart + 3_600_000L)) {
            val outside = snapshot.atTime(time) { it.name }
            assertEquals(snapshot.tempC, outside.tempC, 0.0)
            assertEquals(snapshot.condition, outside.condition)
        }
    }

    @Test
    fun `a three hour forecast entry lasts until the next one`() {
        val snapshot = snapshot(listOf(hour(0, 18.0), hour(3, 24.0), hour(6, 30.0)))
        for (minutes in 30..8 * 60 + 59) {
            val at = snapshot.atTime(FETCHED + minutes * MINUTE) { it.name }
            assertEquals("condition after $minutes min", WeatherCondition.CLEAR, at.condition)
            assertEquals("temperature after $minutes min", minOf(18.0 + minutes / 30.0, 30.0), at.tempC, 0.001)
        }
        assertEquals(18.0, snapshot.atTime(FETCHED + 9 * HOUR) { it.name }.tempC, 0.0)
    }

    @Test
    fun `eases from the measured temperature onto the forecast`() {
        val snapshot = snapshot(List(6) { hour(it, 22.0) })
        val temps = (0..180).map { snapshot.atTime(FETCHED + it * MINUTE) { it.name }.tempC }
        assertEquals(18.0, temps.first(), 0.0)
        assertEquals(22.0, temps.last(), 0.0)
        temps.zipWithNext { a, b -> assertEquals(a, b, 0.05) }
    }

    @Test
    fun `keeps the measured feels like gap when the forecast has none`() {
        val at = snapshot(listOf(hour(0, 18.0), hour(1, 20.0), hour(2, 20.0))).atTime(FETCHED + HOUR) { it.name }
        assertEquals(20.0, at.tempC, 0.0)
        assertEquals(16.0, at.feelsLikeC, 0.0)
    }

    @Test
    fun `never reports gusts below the wind`() {
        val calm = WeatherExtras(windGustKph = 15.0)
        val guess = snapshot(listOf(hour(0, 18.0, wind = 45.0), hour(1, 18.0, wind = 45.0)), calm).atTime(FETCHED + 40 * MINUTE) { it.name }
        assertEquals(45.0, guess.windKph, 0.0)
        assertNull(guess.extras?.windGustKph)
        val known = snapshot(listOf(hour(0, 18.0, wind = 45.0, gust = 60.0)), calm).atTime(FETCHED + 40 * MINUTE) { it.name }
        assertEquals(60.0, known.extras?.windGustKph!!, 0.0)
    }

    @Test
    fun `keeps the provider's wording while the condition is the same`() {
        val entries = listOf(hour(0, 18.0, WeatherCondition.RAIN), hour(1, 18.0, WeatherCondition.RAIN), hour(2, 18.0))
        val snapshot = snapshot(entries)
        assertEquals("Light rain shower", snapshot.atTime(FETCHED + 45 * MINUTE) { it.name }.conditionText)
        assertEquals("CLEAR", snapshot.atTime(FETCHED + 2 * HOUR) { it.name }.conditionText)
    }

    private fun hour(
        offset: Int,
        temp: Double,
        condition: WeatherCondition = WeatherCondition.CLEAR,
        wind: Double? = null,
        gust: Double? = null,
    ) = HourlyForecast(FETCHED + offset * HOUR, temp, condition, true, 0, windKph = wind, windGustKph = gust)

    private fun snapshot(hourly: List<HourlyForecast>, extras: WeatherExtras? = null) = WeatherSnapshot(
        locationName = "Test location",
        region = "",
        tempC = 18.0,
        feelsLikeC = 14.0,
        condition = WeatherCondition.RAIN,
        conditionText = "Light rain shower",
        isDay = true,
        humidity = null,
        windKph = 10.0,
        chanceOfRain = 0,
        highC = 30.0,
        lowC = 10.0,
        hourly = hourly,
        alerts = emptyList(),
        updatedAt = FETCHED,
        providerId = "test",
        extras = extras,
    )

    private companion object {
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE
        const val FETCHED = 480_000 * HOUR
    }
}
