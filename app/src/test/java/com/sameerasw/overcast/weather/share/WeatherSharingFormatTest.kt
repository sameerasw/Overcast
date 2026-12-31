package com.sameerasw.overcast.weather.share

import com.google.gson.JsonParser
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
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherSharingFormatTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val today = LocalDate.of(2026, 12, 25)
    private val now = at(today, 10)

    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun day(date: LocalDate, high: Double) = DailyForecast(at(date, 0), high, 20.0, WeatherCondition.RAIN, 60, sunriseMillis = at(date, 6), sunsetMillis = at(date, 18))

    private fun hour(hour: Int) = HourlyForecast(at(today, hour), 27.0, WeatherCondition.CLOUDY, true, 30)

    private val snapshot = WeatherSnapshot(
        locationName = "Kandy", region = "", tempC = 26.44, feelsLikeC = 28.0, condition = WeatherCondition.PARTLY_CLOUDY, conditionText = "Partly cloudy",
        isDay = true, humidity = null, windKph = 12.0, chanceOfRain = 40, highC = 29.0, lowC = 20.0,
        hourly = listOf(hour(7), hour(10), hour(11)),
        alerts = listOf(
            WeatherAlert("old", "Flood", "", AlertSeverity.SEVERE, "", null, at(today, 5)),
            WeatherAlert("live", "Flood", "", AlertSeverity.SEVERE, "", null, at(today, 20)),
        ),
        updatedAt = now, providerId = "openmeteo",
        extras = WeatherExtras(windDirectionDeg = 360.0, visibilityKm = 10.0),
        daily = listOf(day(today.minusDays(1), 27.0), day(today, 29.0), day(today.plusDays(1), 30.0)),
    )

    private val shared = SharedWeather(now, zone, { it.name }, { condition, isDay -> "${condition.key}/$isDay" }, { _, _ -> true })
    private val units = WeatherUnits(TemperatureUnit.FAHRENHEIT, WindSpeedUnit.MPH, PressureUnit.HPA, DistanceUnit.KM, PrecipitationUnit.MM)

    private fun SharedTable.value(column: String, row: Int = 0) = rows[row][columns.indexOf(column)]

    @Test
    fun `current has one row with plain values`() {
        val table = shared.current(snapshot, "Kandy", "Open-Meteo", units)
        assertEquals(1, table.rows.size)
        assertEquals("partly_cloudy", table.value("condition"))
        assertEquals(26.4, table.value("temperature_c"))
        assertEquals(1, table.value("is_day"))
        assertEquals("fahrenheit", table.value("temperature_unit"))
        assertEquals(at(today, 6), table.value("sunrise"))
        assertNull(table.value("humidity"))
    }

    @Test
    fun `no weather gives columns without rows`() {
        listOf(shared.current(null, "", "", units), shared.hourly(null), shared.daily(null), shared.alerts(null)).forEach {
            assertTrue(it.columns.isNotEmpty())
            assertTrue(it.rows.isEmpty())
        }
    }

    @Test
    fun `past hours, days and alerts are left out`() {
        assertEquals(listOf(at(today, 10), at(today, 11)), shared.hourly(snapshot).rows.map { it[0] })
        assertEquals(listOf("2026-12-25", "2026-12-26"), shared.daily(snapshot).rows.map { it[0] })
        assertEquals(listOf("live"), shared.alerts(snapshot).rows.map { it[0] })
    }

    @Test
    fun `gadgetbridge payload uses its units`() {
        val bytes = GadgetbridgeWeather.payload(GadgetbridgeWeather.place(snapshot, "Kandy", isCurrentLocation = true, now = now, zone = zone))
        val place = JsonParser.parseString(GZIPInputStream(bytes.inputStream()).reader().readText()).asJsonArray.single().asJsonObject
        assertEquals("Kandy", place["location"].asString)
        assertEquals(300, place["currentTemp"].asInt)
        assertEquals(802, place["currentConditionCode"].asInt)
        assertEquals(0, place["windDirection"].asInt)
        assertEquals(10_000.0, place["visibility"].asDouble, 0.0)
        assertEquals((now / 1000).toInt(), place["timestamp"].asInt)
        assertFalse(place.has("currentHumidity"))
        // Whole numbers have to stay whole, Gadgetbridge ignores 802.0.
        assertEquals("802", place["currentConditionCode"].toString())
    }

    @Test
    fun `gadgetbridge days start tomorrow`() {
        val place = GadgetbridgeWeather.place(snapshot, "Kandy", isCurrentLocation = false, now = now, zone = zone)
        val days = place["forecasts"].asJsonArray
        assertEquals(1, days.size())
        assertEquals(303, days[0].asJsonObject["maxTemp"].asInt)
        assertEquals(2, place["hourly"].asJsonArray.size())
    }
}
