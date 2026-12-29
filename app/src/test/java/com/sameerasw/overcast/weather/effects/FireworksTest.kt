package com.sameerasw.overcast.weather.effects

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FireworksTest {
    private val colombo = ZoneId.of("Asia/Colombo")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, colombo).toInstant().toEpochMilli()

    @Test fun coversTheWholeFirstDay() {
        assertFalse(isNewYearsDay(millis(2026, 12, 31, 23, 59), colombo))
        assertTrue(isNewYearsDay(millis(2027, 1, 1, 0, 0), colombo))
        assertTrue(isNewYearsDay(millis(2027, 1, 1, 23, 59), colombo))
        assertFalse(isNewYearsDay(millis(2027, 1, 2, 0, 0), colombo))
    }

    @Test fun followsTheZoneOfThePlace() {
        assertFalse(isNewYearsDay(millis(2027, 1, 1, 0, 0), ZoneId.of("Europe/London")))
    }

    @Test fun launchesStopBeforeTheShowEnds() {
        var launches = 0
        val sink = object : WeatherEffectHaptics {
            override fun onDrop(intensity: Float, weight: Float) = Unit
            override fun onHail(intensity: Float, weight: Float) = Unit
            override fun onStrike(intensity: Float) = Unit
            override fun onLaunch(weight: Float) { launches++ }
            override fun onBurst(weight: Float, crackle: Boolean) = Unit
        }
        fun play(fromFrame: Int, toFrame: Int) = (fromFrame until toFrame).forEach { emitFireworkHaptics(sink, it / 60f, (it + 1) / 60f) }
        play(0, 60 * 60)
        assertTrue(launches > 0)
        launches = 0
        play(61 * 60, 120 * 60)
        assertTrue(launches == 0)
    }
}
