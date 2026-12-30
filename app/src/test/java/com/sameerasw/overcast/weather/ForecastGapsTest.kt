package com.sameerasw.overcast.weather

import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForecastGapsTest {
    private val hour = 60 * 60_000L
    private val now = 500_000 * hour

    private fun snapshot(extras: WeatherExtras?, uv: Double?, humidity: Int? = null, daily: List<DailyForecast>? = null) = WeatherSnapshot(
        locationName = "Kandy",
        region = "",
        tempC = 25.0,
        feelsLikeC = 26.0,
        condition = WeatherCondition.CLOUDY,
        conditionText = "Cloudy",
        isDay = true,
        humidity = humidity,
        windKph = 20.0,
        chanceOfRain = null,
        highC = 29.0,
        lowC = 22.0,
        hourly = List(3) { HourlyForecast(now + it * hour, 25.0, WeatherCondition.CLOUDY, true, 10, uvIndex = uv?.plus(it)) },
        alerts = emptyList(),
        updatedAt = now,
        providerId = "test",
        extras = extras,
        daily = daily,
    )

    private val other = snapshot(
        WeatherExtras(uvIndex = 11.0, visibilityKm = 9.0, windGustKph = 12.0, minutely = listOf(MinutelyPrecipitation(now, 2.0))),
        uv = 5.0,
        humidity = 80,
        daily = listOf(DailyForecast(now, 30.0, 21.0, WeatherCondition.RAIN, 90, uvIndex = 11.0)),
    )

    @Test fun missingValuesComeFromTheOtherSource() {
        val filled = ForecastGaps.merge(snapshot(null, uv = null), other)
        assertEquals(listOf(5.0, 6.0, 7.0), filled.hourly.map { it.uvIndex })
        assertEquals(5.0, filled.extras?.uvIndex)
        assertEquals(9.0, filled.extras?.visibilityKm)
        assertEquals(80, filled.humidity)
        assertEquals(other.daily, filled.daily)
    }

    @Test fun nothingTheSourceSentIsReplaced() {
        val filled = ForecastGaps.merge(snapshot(WeatherExtras(uvIndex = 2.0, visibilityKm = 4.0), uv = null, humidity = 60), other)
        assertEquals(2.0, filled.hourly.first().uvIndex)
        assertEquals(6.0, filled.hourly[1].uvIndex)
        assertEquals(4.0, filled.extras?.visibilityKm)
        assertEquals(60, filled.humidity)
    }

    @Test fun rainAndGustsBelowTheWindAreLeftOut() {
        val filled = ForecastGaps.merge(snapshot(null, uv = null), other)
        assertNull(filled.extras?.minutely)
        assertNull(filled.extras?.windGustKph)
    }

    private val complete = other.copy(
        extras = WeatherExtras(
            pressureHpa = 1010.0,
            visibilityKm = 8.0,
            dewPointC = 20.0,
            cloudCover = 70,
            uvIndex = 4.0,
            windDirectionDeg = 90.0,
            sunriseMillis = now,
            sunsetMillis = now + hour,
        ),
    )

    @Test fun laterSourcesFillWhatTheFirstLeavesOut() = runBlocking {
        val filled = ForecastGaps.fillFrom(snapshot(null, uv = null), { snapshot(WeatherExtras(visibilityKm = 3.0), uv = null) }, listOf({ complete }))
        assertEquals(3.0, filled.extras?.visibilityKm)
        assertEquals(1010.0, filled.extras?.pressureHpa)
        assertEquals(5.0, filled.hourly.first().uvIndex)
    }

    @Test fun aFailingSourceIsSkipped() = runBlocking {
        val filled = ForecastGaps.fillFrom(snapshot(null, uv = null), { error("down") }, listOf({ error("down") }, { complete }))
        assertEquals(1010.0, filled.extras?.pressureHpa)
    }

    @Test fun noMoreSourcesAreAskedOnceNothingIsMissing() = runBlocking {
        var asked = 0
        ForecastGaps.fillFrom(snapshot(null, uv = null), { complete }, listOf({ asked++; complete }))
        assertEquals(0, asked)
    }

    @Test
    fun altitudeIsFilledInButNeverReplaced() {
        val high = snapshot(WeatherExtras(elevationM = 518.0), uv = null)
        assertEquals(518.0, ForecastGaps.merge(snapshot(null, uv = null), high).extras!!.elevationM!!, 0.0)
        assertEquals(-427.0, ForecastGaps.merge(snapshot(WeatherExtras(elevationM = -427.0), uv = null), high).extras!!.elevationM!!, 0.0)
    }
}
