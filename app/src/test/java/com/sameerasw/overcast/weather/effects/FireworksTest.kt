package com.sameerasw.overcast.weather.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FireworksTest {
    private val colombo = ZoneId.of("Asia/Colombo")

    private fun level(month: Int, day: Int, hour: Int, minute: Int, dark: Boolean, zone: ZoneId = colombo): Float {
        val year = if (month == 12) 2026 else 2027
        return fireworksLevel(ZonedDateTime.of(year, month, day, hour, minute, 0, 0, colombo).toInstant().toEpochMilli(), zone, dark)
    }

    @Test fun startsAtLocalMidnight() {
        assertEquals(0f, level(12, 31, 23, 59, dark = true))
        assertEquals(1f, level(1, 1, 0, 0, dark = true))
    }

    @Test fun calmsDownAfterTheFirstHourAndStopsInDaylight() {
        assertTrue(level(1, 1, 1, 0, dark = true) in 0.1f..0.9f)
        assertEquals(0f, level(1, 1, 12, 0, dark = false))
        assertTrue(level(1, 1, 20, 0, dark = true) > 0f)
        assertEquals(0f, level(1, 2, 0, 0, dark = true))
    }

    @Test fun followsTheZoneOfThePlace() {
        assertEquals(0f, level(1, 1, 0, 0, dark = true, zone = ZoneId.of("Europe/London")))
    }
}
