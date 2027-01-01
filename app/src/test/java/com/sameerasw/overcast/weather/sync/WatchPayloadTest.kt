package com.sameerasw.overcast.weather.sync

import com.sameerasw.overcast.weather.DistanceUnit
import com.sameerasw.overcast.weather.PrecipitationUnit
import com.sameerasw.overcast.weather.PressureUnit
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.WindSpeedUnit
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.PollenType
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.QuakePoints
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchPayloadTest {
    private val hour = 60 * 60_000L
    private val day = 24 * hour
    private val start = 1_000 * day
    private val now = start + 10 * hour + hour / 2

    private val units = WeatherUnits(TemperatureUnit.FAHRENHEIT, WindSpeedUnit.MPH, PressureUnit.HPA, DistanceUnit.KM, PrecipitationUnit.MM)

    private fun alert(id: String, expires: Long, quake: QuakePoints? = null) =
        WeatherAlert(id, "Flood", "", AlertSeverity.SEVERE, "", null, expires, quake = quake)

    private val snapshot = WeatherSnapshot(
        locationName = "Kandy", region = "", tempC = 26.0, feelsLikeC = 28.0, condition = WeatherCondition.RAIN, conditionText = "Rain",
        isDay = true, humidity = 80, windKph = 12.0, chanceOfRain = 40, highC = 29.0, lowC = 20.0,
        hourly = List(100) { HourlyForecast(start + it * hour, 27.0, WeatherCondition.CLOUDY, true, 30) },
        alerts = listOf(alert("old", now - hour), alert("live", now + hour)),
        updatedAt = now, providerId = "openmeteo",
        daily = List(20) { DailyForecast(start + (it - 1) * day, 29.0, 20.0, WeatherCondition.RAIN, 60) },
        latitude = 7.29, longitude = 80.63,
        earthquakes = listOf(
            alert("seen", now + hour, QuakePoints(1.0, 2.0, 7.29, 80.63)),
            alert("hidden", now + hour),
        ),
    )

    private val aqi = AqiData(42, 5.0, null, null, null, mapOf(PollenType.GRASS to 3.0))

    private fun payload() = WatchPayload.of(snapshot, "Open-Meteo", units, "meteocons", aqi, setOf("hidden"), now)

    @Test
    fun `hours start with the one under way and are capped`() {
        val hours = payload().snapshot.hourly
        assertEquals(start + 10 * hour, hours.first().timeMillis)
        assertEquals(WatchPayload.HOURS, hours.size)
    }

    @Test
    fun `past days are dropped and the rest capped`() {
        val days = payload().snapshot.daily.orEmpty()
        assertEquals(start, days.first().dayMillis)
        assertEquals(WatchPayload.DAYS, days.size)
    }

    @Test
    fun `only live and shown warnings are sent`() {
        val sent = payload().snapshot
        assertEquals(listOf("live"), sent.alerts.map { it.id })
        assertEquals(listOf("seen"), sent.earthquakes.orEmpty().map { it.id })
    }

    @Test
    fun `no coordinates are sent`() {
        val sent = payload().snapshot
        assertNull(sent.latitude)
        assertNull(sent.longitude)
        assertNull(sent.earthquakes.orEmpty().single().quake)
    }

    @Test
    fun `survives the trip`() {
        val sent = payload()
        assertEquals(sent, WatchPayload.decode(sent.encode()))
    }

    @Test
    fun `a newer schema or broken data is ignored`() {
        assertNull(WatchPayload.decode(payload().copy(schema = WatchPayload.SCHEMA + 1).encode()))
        assertNull(WatchPayload.decode(byteArrayOf(1, 2, 3)))
    }
}
