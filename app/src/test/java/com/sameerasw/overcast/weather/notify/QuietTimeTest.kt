package com.sameerasw.overcast.weather.notify

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class QuietTimeTest {
    private val zone = ZoneId.of("Asia/Colombo")

    private fun at(text: String) = Instant.parse("${text}:00+05:30").toEpochMilli()

    @Test fun nightRunsFromElevenToSeven() {
        val expected = mapOf("22:59" to false, "23:00" to true, "03:00" to true, "06:59" to true, "07:00" to false)
        expected.forEach { (time, night) -> assertEquals(time, night, QuietTime.isNight(at("2026-12-24T$time"), zone)) }
    }

    @Test fun heldAlertsWaitForTheNextMorning() {
        assertEquals(at("2026-12-25T07:00"), QuietTime.morningAfter(at("2026-12-24T23:30"), zone))
        assertEquals(at("2026-12-25T07:00"), QuietTime.morningAfter(at("2026-12-25T02:00"), zone))
    }
}
