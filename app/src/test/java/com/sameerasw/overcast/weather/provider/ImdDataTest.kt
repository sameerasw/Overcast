package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImdDataTest {
    private val date = LocalDate.of(2026, 8, 4)
    private val india = ZoneId.of("Asia/Kolkata")

    private val forecast = """[{"Date":"2026-08-04","Station_Code":"42182","Latitude":"28.583333333","Longitude":"77.200000000",
        "Todays_Forecast_Max_Temp":"35.0","Todays_Forecast_Min_temp":"28.0","Todays_Forecast":"Thunderstorm with rain",
        "Day_2_Max_Temp":"32.0","Day_2_Min_temp":"26.0","Day_2_Forecast":"Generally cloudy sky with Light rain",
        "Day_7_Max_Temp":null,"Day_7_Min_temp":null,"Day_7_Forecast":null},
        {"Date":"2026-08-04","Station_Code":"53","Latitude":null,"Longitude":null}]"""

    private fun millis(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(india).toInstant().toEpochMilli()

    private fun snapshot(day: LocalDate = date) = WeatherSnapshot(
        locationName = "Delhi", region = "", tempC = 30.0, feelsLikeC = 34.0, condition = WeatherCondition.CLOUDY, conditionText = "Overcast",
        isDay = true, humidity = 60, windKph = 5.0, chanceOfRain = 10, highC = 31.0, lowC = 27.0, hourly = emptyList(), alerts = emptyList(),
        updatedAt = millis(day, 12), providerId = "test",
        daily = (0L..2L).map { DailyForecast(millis(day.plusDays(it), 0), 31.0, 27.0, WeatherCondition.CLEAR, 10) },
    )

    private fun observation(time: String, date: String = "2026-08-04") =
        """[{"Station Id":"42182","Date of Observation":"$date","Time of Observation":"$time","Temperature":"33.4","Humidity":"70",
            "Wind Speed":"9","Wind Direction":"0","M.S.L.P":"1001.2","Weather Code":"63","Nebulosity":"8"}]"""

    @Test
    fun stationsWithoutCoordinatesAreSkipped() {
        assertEquals(listOf("42182"), ImdData.parseStations(forecast).map { it.code })
    }

    @Test
    fun errorsSentAsASuccessAreNoticed() {
        assertNull(ImdData.errorIn(forecast))
        assertEquals("No access", ImdData.errorIn("""{"error":"No access"}"""))
        assertEquals(ImdData.INVALID_RESPONSE, ImdData.errorIn("<html>"))
    }

    @Test
    fun missingDaysAreSkipped() {
        val days = ImdData.parseDays(forecast, "42182")
        assertEquals(listOf(date, date.plusDays(1)), days.map { it.date })
        assertEquals(35.0, days[0].highC, 0.0)
        assertEquals(WeatherCondition.THUNDERSTORM, days[0].condition)
        assertTrue(ImdData.parseDays(forecast, "53").isEmpty())
    }

    @Test
    fun forecastDaysAreMatchedByDate() {
        val merged = ImdData.withDays(snapshot(date.plusDays(1)), ImdData.parseDays(forecast, "42182"))!!
        assertEquals(32.0, merged.highC, 0.0)
        assertEquals(listOf(32.0, 31.0, 31.0), merged.daily!!.map { it.highC })
        assertEquals(WeatherCondition.RAIN, merged.daily!![0].condition)
        assertNull(ImdData.withDays(snapshot(date.plusDays(9)), ImdData.parseDays(forecast, "42182")))
    }

    @Test
    fun observationsNeedARecentTime() {
        val now = date.atTime(4, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        listOf("3", "03", "0300", "03:00", "03:00:00", "03:00 UTC").forEach { assertNotNull(it, ImdData.parseObservation(observation(it), "42182", now)) }
        listOf("00", "09", "25", "").forEach { assertNull(it, ImdData.parseObservation(observation(it), "42182", now)) }
        assertNull(ImdData.parseObservation(observation("03", "2026-08-03"), "42182", now))
        assertNull(ImdData.parseObservation(observation("03"), "43003", now))
    }

    @Test
    fun observationReplacesCurrentValues() {
        val now = date.atTime(4, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val merged = ImdData.withObservation(snapshot(), ImdData.parseObservation(observation("03"), "42182", now)) { it.name }
        assertEquals(33.4, merged.tempC, 0.0)
        assertEquals(37.4, merged.feelsLikeC, 0.001)
        assertEquals(33.4, merged.highC, 0.0)
        assertEquals("RAIN", merged.conditionText)
        assertNull(merged.extras!!.windDirectionDeg)
    }

    @Test
    fun forecastWordingMapsToConditions() {
        mapOf(
            "Generally cloudy sky with one or two spells of rain or thundershowers" to WeatherCondition.RAIN,
            "Partly cloudy Sky with possibility of light rain or Thunderstorm" to WeatherCondition.RAIN,
            "Generally cloudy sky with possibility of rain or Thunderstorm or Duststorm" to WeatherCondition.RAIN,
            "Generally cloudy sky with Heavy rain" to WeatherCondition.HEAVY_RAIN,
            "Generally cloudy sky with Light Rain or Drizzle" to WeatherCondition.DRIZZLE,
            "Light Rain TS" to WeatherCondition.THUNDERSTORM,
            "Partly cloudy sky with possibility of development of thunder lightning" to WeatherCondition.THUNDERSTORM,
            "Partly cloudy sky" to WeatherCondition.PARTLY_CLOUDY,
            "Generally cloudy sky" to WeatherCondition.CLOUDY,
            "Mainly Clear sky" to WeatherCondition.CLEAR,
        ).forEach { (text, condition) -> assertEquals(text, condition, ImdData.conditionFor(text)) }
    }

    @Test
    fun indiaIsToldApartFromItsNeighbours() {
        listOf(
            28.61 to 77.21, 19.08 to 72.88, 13.08 to 80.27, 8.08 to 77.55, 34.08 to 74.80, 23.83 to 91.28, 27.33 to 88.61, 24.82 to 93.94,
            11.62 to 92.73, 10.57 to 72.64, 31.63 to 74.87, 23.24 to 69.67,
        ).forEach { (latitude, longitude) -> assertTrue("$latitude,$longitude", IndiaArea.contains(latitude, longitude)) }
        listOf(
            6.93 to 79.86, 9.66 to 80.02, 27.72 to 85.32, 23.81 to 90.41, 22.36 to 91.78, 31.55 to 74.34, 24.86 to 67.0, 27.47 to 89.64,
            4.17 to 73.5, 16.8 to 96.15, 51.5 to -0.12,
        ).forEach { (latitude, longitude) -> assertFalse("$latitude,$longitude", IndiaArea.contains(latitude, longitude)) }
    }
}
