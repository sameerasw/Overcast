package com.sameerasw.overcast.weather.alerts

import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.AqiHour
import com.sameerasw.overcast.weather.aqi.PollenType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ConditionAlertsTest {
    private val zone = ZoneId.of("Asia/Colombo")
    private val hour = 60 * 60_000L

    private fun at(text: String) = Instant.parse("${text}:00+05:30").toEpochMilli()

    private fun temps(from: String, vararg values: Double) = values.mapIndexed { i, temp -> ConditionHour(at(from) + i * hour, tempC = temp) }

    private fun find(kind: ConditionKind, level: Int, hours: List<ConditionHour>, now: Long, aqi: AqiData? = null) =
        ConditionAlerts.find(kind, level, hours, aqi, now, zone)

    @Test fun frostIsAnnouncedBeforeItArrives() {
        val now = at("2026-12-24T20:00")
        val event = find(ConditionKind.FROST, 0, temps("2026-12-24T20:00", 4.0, 2.0, 0.0, -2.0, -1.0, 1.0), now)!!
        assertEquals(-2.0, event.value, 0.0)
        assertEquals(at("2026-12-24T23:00"), event.peakMillis)
        assertEquals(at("2026-12-24T22:00"), event.fromMillis)
        assertEquals(at("2026-12-25T01:00"), event.untilMillis)
    }

    @Test fun lastingFrostIsNotNews() {
        assertNull(find(ConditionKind.FROST, 0, temps("2026-12-24T20:00", -3.0, -5.0), at("2026-12-24T20:00")))
    }

    @Test fun aFrostyNightIsOneDayEitherSideOfMidnight() {
        fun key(peak: String) = ConditionAlerts.dayKey(ConditionEvent(ConditionKind.FROST, -1.0, at(peak), at(peak), at(peak)), 0, "Kandy", zone)
        assertEquals(key("2026-12-24T23:00"), key("2026-12-25T05:00"))
        assertTrue(key("2026-12-25T05:00") != key("2026-12-26T05:00"))
    }

    @Test fun uvStopsAtTheEndOfToday() {
        val now = at("2026-12-24T15:00")
        val hours = listOf("2026-12-24T14:00" to 9.0, "2026-12-24T15:00" to 7.0, "2026-12-24T16:00" to 4.0, "2026-12-25T12:00" to 11.0)
            .map { (time, uv) -> ConditionHour(at(time), uvIndex = uv) }
        val event = find(ConditionKind.UV, 6, hours, now)!!
        assertEquals(7.0, event.value, 0.0)
        assertEquals(at("2026-12-24T16:00"), event.untilMillis)
        assertNull(find(ConditionKind.UV, 8, hours, now))
    }

    @Test fun windLooksHalfADayAhead() {
        val now = at("2026-12-24T08:00")
        val hours = listOf(ConditionHour(now + 5 * hour, gustKph = 65.0), ConditionHour(now + 13 * hour, gustKph = 90.0), ConditionHour(now + 2 * hour))
        assertEquals(65.0, find(ConditionKind.WIND, 60, hours, now)!!.value, 0.0)
        assertNull(find(ConditionKind.WIND, 80, hours, now))
    }

    @Test fun airUsesTheForecastAndPollenTheWorstKind() {
        val now = at("2026-12-24T08:00")
        val aqi = AqiData(
            aqi = 90, pm25 = null, pm10 = null, ozone = null, no2 = null,
            pollen = mapOf(PollenType.GRASS to 60.0, PollenType.BIRCH to 5.0), forecast = listOf(AqiHour(now + 3 * hour, 160)),
        )
        val air = find(ConditionKind.AIR, 101, emptyList(), now, aqi)!!
        assertEquals(160.0, air.value, 0.0)
        assertEquals(now + 3 * hour, air.peakMillis)
        assertEquals(60.0, find(ConditionKind.POLLEN, 50, emptyList(), now, aqi)!!.value, 0.0)
        assertNull(find(ConditionKind.POLLEN, 200, emptyList(), now, aqi))
        assertNull(find(ConditionKind.AIR, 101, emptyList(), now))
    }

    @Test fun aPeakMovingPastMidnightIsNotAnnouncedAgain() {
        val sent = mapOf("Kandy|WIND|60|20811" to 0L)
        assertTrue(ConditionAlerts.alreadySent("Kandy|WIND|60|20812", sent, 3 * hour))
        assertFalse(ConditionAlerts.alreadySent("Kandy|WIND|60|20812", sent, 20 * hour))
        assertFalse(ConditionAlerts.alreadySent("Kandy|WIND|80|20811", sent, hour))
        assertTrue(ConditionAlerts.alreadySent("Kandy|WIND|60|20811", sent, 20 * hour))
    }
}
