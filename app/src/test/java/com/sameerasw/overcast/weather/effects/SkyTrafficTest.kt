package com.sameerasw.overcast.weather.effects

import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.scene.NightMoment
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyTrafficTest {
    private fun traffic(hour: Float, condition: WeatherCondition = WeatherCondition.CLEAR) =
        SkyTraffic.of(NightMoment(hour, sunset = 18.5f, sunrise = 30f, night = 1), condition, session = 1, simulated = false)

    private fun busyShare(traffic: SkyTraffic) = (0 until 36_000).count { traffic.isBusy(it / 5f) } / 36_000f

    @Test fun birdsOnlyFlyAroundSunset() {
        assertFalse(traffic(15f).birds)
        assertTrue(traffic(18f).birds)
        assertFalse(traffic(21f).birds)
    }

    @Test fun badWeatherKeepsTheSkyEmpty() {
        assertFalse(traffic(18f, WeatherCondition.RAIN).birds)
        assertFalse(traffic(21f, WeatherCondition.THUNDERSTORM).planes)
        assertTrue(traffic(18f, WeatherCondition.CLOUDY).birds)
        assertFalse(traffic(18f, WeatherCondition.CLOUDY).planes)
    }

    @Test fun planesAreRare() {
        val share = busyShare(SkyTraffic(birds = false, planes = true, isDark = true))
        assertTrue(share > 0f && share < 0.2f)
        val first = (0 until 20).map { session -> (0 until 5_000).firstOrNull { SkyTraffic(birds = false, planes = true, isDark = true, session = session).isBusy(it / 5f) } }
        assertTrue(first.toSet().size > 10)
        assertFalse(SkyTraffic.None.isBusy(30f))
    }
}
