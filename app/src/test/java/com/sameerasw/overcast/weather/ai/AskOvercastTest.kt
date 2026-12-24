package com.sameerasw.overcast.weather.ai

import com.sameerasw.overcast.weather.DistanceUnit
import com.sameerasw.overcast.weather.PrecipitationUnit
import com.sameerasw.overcast.weather.PressureUnit
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.WindSpeedUnit
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class AskOvercastTest {
    private val now = Instant.parse("2026-12-24T13:35:00Z").toEpochMilli()
    private val hour = 60 * 60_000L
    private val firstHour = Instant.parse("2026-12-24T13:30:00Z").toEpochMilli()
    private val colombo = ZoneId.of("Asia/Colombo")
    private val metric = WeatherUnits(TemperatureUnit.CELSIUS, WindSpeedUnit.KPH, PressureUnit.HPA, DistanceUnit.KM, PrecipitationUnit.MM)
    private val imperial = WeatherUnits(TemperatureUnit.FAHRENHEIT, WindSpeedUnit.MPH, PressureUnit.INHG, DistanceUnit.MILES, PrecipitationUnit.INCHES)

    private fun snapshot(hours: Int = 24, days: Int = 7, alerts: List<WeatherAlert> = emptyList()) = WeatherSnapshot(
        locationName = "Secret Village",
        region = "Hidden Region",
        tempC = 28.0,
        feelsLikeC = 31.0,
        condition = WeatherCondition.PARTLY_CLOUDY,
        conditionText = "Partly cloudy",
        isDay = false,
        humidity = 80,
        windKph = 10.0,
        chanceOfRain = 20,
        highC = 30.0,
        lowC = 24.0,
        hourly = List(hours) {
            HourlyForecast(firstHour + it * hour, 28.0, WeatherCondition.HEAVY_RAIN, false, 80, precipitationMm = 25.4, windKph = 16.0, windGustKph = 32.0, humidity = 88, feelsLikeC = 31.0)
        },
        alerts = alerts,
        updatedAt = now,
        providerId = "test",
        daily = List(days) { DailyForecast(Instant.parse("2026-12-23T18:30:00Z").toEpochMilli() + it * 24 * hour, 30.0, 24.0, WeatherCondition.RAIN, 70) },
    )

    @Test fun timesBelongToThePlace() {
        val text = AskOvercast.forecastText(snapshot(), metric, now, colombo)
        assertTrue(text.startsWith("Local time now: Thu 24 Dec 19:05"))
        assertTrue(text.contains("Thu 24 Dec 19:00: heavy rain, 28°C"))
        assertTrue(text.contains("The hourly forecast ends at Fri 25 Dec 19:00."))
        assertTrue(text.contains("Thu 24 Dec: rain, high 30°C, low 24°C"))
    }

    @Test fun unitsFollowTheSettings() {
        val row = AskOvercast.forecastText(snapshot(), imperial, now, colombo).lines().first { it.startsWith("Thu 24 Dec 19:00") }
        assertEquals("Thu 24 Dec 19:00: heavy rain, 82°F, feels like 88°F, rain chance 80%, 1.00 in, wind 10 mph, gusts 20 mph, humidity 88%", row)
    }

    @Test fun timesFollowTheClockSetting() {
        val text = AskOvercast.forecastText(snapshot(), metric, now, colombo, is24Hour = false)
        assertTrue(text.startsWith("Local time now: Thu 24 Dec 7:05 PM"))
        assertTrue(text.contains("Thu 24 Dec 7:00 PM: heavy rain"))
        assertFalse(text.contains("19:"))
        assertTrue(AskOvercast.rules(Locale.ENGLISH, is24Hour = false).contains("12-hour"))
        assertTrue(AskOvercast.rules(Locale.ENGLISH, is24Hour = true).contains("24-hour"))
    }

    @Test fun placeNamesStayOut() {
        val alert = WeatherAlert("1", "Flood Warning", "Flood Warning for Secret Village", AlertSeverity.entries.first(), "Secret Village", null, now + hour)
        val text = AskOvercast.forecastText(snapshot(alerts = listOf(alert)), metric, now, colombo)
        assertTrue(text.contains("Active alert: Flood Warning"))
        assertFalse(text.contains("Secret"))
        assertFalse(text.contains("Hidden"))
    }

    @Test fun missingForecastsLeaveTheirSectionsOut() {
        val text = AskOvercast.forecastText(snapshot(hours = 0, days = 0), metric, now, colombo)
        assertFalse(text.contains("Hourly"))
        assertFalse(text.contains("Daily"))
        assertFalse(text.contains("null"))
    }

    @Test fun compactTextFitsAnOnDeviceModel() {
        val text = AskOvercast.forecastText(snapshot(hours = 72), metric, now, colombo, compact = true)
        assertTrue(text.length < 6000)
        assertEquals(24, text.lines().count { it.contains(": heavy rain,") })
    }

    @Test fun conversationsKeepTheirOrder() {
        assertEquals("rules\n\nHi", AiClient.singlePrompt("rules", listOf(AiTurn("Hi", fromUser = true))))
        val turns = listOf(AiTurn("Rain?", fromUser = true), AiTurn("No.", fromUser = false), AiTurn("Tomorrow?", fromUser = true))
        assertEquals("rules\n\nUser: Rain?\nAssistant: No.\nUser: Tomorrow?\nAssistant:", AiClient.singlePrompt("rules", turns))
    }
}
