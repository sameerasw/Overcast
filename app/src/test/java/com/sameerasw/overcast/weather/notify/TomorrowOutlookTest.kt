package com.sameerasw.overcast.weather.notify

import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class TomorrowOutlookTest {
    private val colombo = ZoneId.of("Asia/Colombo")
    private val now = Instant.parse("2026-12-24T20:00:00+05:30").toEpochMilli()
    private val hour = 60 * 60_000L

    private fun day(start: String, highC: Double, mm: Double? = null, chance: Int = 0) =
        DailyForecast(Instant.parse(start).toEpochMilli(), highC, highC - 8, WeatherCondition.CLOUDY, chance, precipitationMm = mm)

    private fun snapshot(daily: List<DailyForecast>?, hourly: List<HourlyForecast> = emptyList()) = WeatherSnapshot(
        locationName = "Kandy", region = "", tempC = 20.0, feelsLikeC = 20.0, condition = WeatherCondition.CLEAR, conditionText = "Clear",
        isDay = false, humidity = null, windKph = 0.0, chanceOfRain = null, highC = 28.0, lowC = 20.0, hourly = hourly,
        alerts = emptyList(), updatedAt = now, providerId = "test", daily = daily,
    )

    private fun local(today: DailyForecast, tomorrow: DailyForecast) = TomorrowOutlook.of(snapshot(listOf(today, tomorrow)), now, colombo)!!

    @Test fun notesAMuchColderDay() {
        val today = "2026-12-24T00:00:00+05:30"
        val tomorrow = "2026-12-25T00:00:00+05:30"
        assertEquals(6.0, local(day(today, 28.0), day(tomorrow, 22.0)).colderByC!!, 0.0)
        assertNull(local(day(today, 28.0), day(tomorrow, 25.0)).colderByC)
        assertNull(local(day(today, 20.0), day(tomorrow, 28.0)).colderByC)
    }

    @Test fun notesAMuchWetterDay() {
        val today = "2026-12-24T00:00:00+05:30"
        val tomorrow = "2026-12-25T00:00:00+05:30"
        assertTrue(local(day(today, 28.0, mm = 1.0), day(tomorrow, 28.0, mm = 9.0)).muchWetter)
        assertFalse(local(day(today, 28.0, mm = 8.0, chance = 10), day(tomorrow, 28.0, mm = 9.0, chance = 90)).muchWetter)
        assertTrue(local(day(today, 28.0, chance = 20), day(tomorrow, 28.0, chance = 80)).muchWetter)
        assertFalse(local(day(today, 28.0, chance = 60), day(tomorrow, 28.0, chance = 80)).muchWetter)
    }

    @Test fun findsTomorrowWhenDaysStartAtMidnightUtc() {
        val days = listOf(day("2026-12-24T00:00:00Z", 10.0), day("2026-12-25T00:00:00Z", 11.0), day("2026-12-26T00:00:00Z", 12.0))
        for (place in listOf("America/New_York", "Asia/Tokyo", "Europe/London")) {
            val zone = ZoneId.of(place)
            val evening = LocalDate.of(2026, 12, 24).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            assertEquals(place, 11.0, TomorrowOutlook.of(snapshot(days), evening, zone)!!.highC, 0.0)
        }
    }

    @Test fun fallsBackToTheHoursWithoutComparing() {
        val hours = List(28) { i ->
            HourlyForecast(now + i * hour, 15.0 + i % 10, if (i % 3 == 0) WeatherCondition.RAIN else WeatherCondition.CLOUDY, true, i)
        }
        val outlook = TomorrowOutlook.of(snapshot(null, hours), now, colombo)!!
        assertEquals(24, outlook.hours.size)
        assertEquals(WeatherCondition.CLOUDY, outlook.condition)
        assertNull(outlook.colderByC)
        assertNull(TomorrowOutlook.of(snapshot(null, hours.take(8)), now, colombo))
    }
}
