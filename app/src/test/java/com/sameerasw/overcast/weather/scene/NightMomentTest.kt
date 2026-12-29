package com.sameerasw.overcast.weather.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class NightMomentTest {
    private val colombo = ZoneId.of("Asia/Colombo")

    private fun millis(day: Int, hour: Int, minute: Int) = ZonedDateTime.of(2026, 6, day, hour, minute, 0, 0, colombo).toInstant().toEpochMilli()

    private fun moment(day: Int, hour: Int, minute: Int = 0) = NightMoment.of(millis(day, hour, minute), millis(10, 18, 30), millis(10, 6, 0), colombo)

    private fun share(moment: NightMoment) = (0 until 4000).count { moment.isLit("window $it".hashCode()) } / 4000f

    @Test fun daylightHasNoLights() {
        assertEquals(0f, moment(10, 13).darkness)
        assertEquals(0f, moment(10, 9).darkness)
        assertEquals(0f, share(moment(10, 13)))
    }

    @Test fun windowsLightUpGraduallyAndPeakInTheEvening() {
        val shares = listOf(moment(10, 18, 30), moment(10, 19), moment(10, 20), moment(10, 21)).map(::share)
        assertEquals(shares.sorted(), shares)
        assertTrue(shares.first() < 0.25f)
        assertTrue(shares.last() in 0.65f..0.85f)
    }

    @Test fun onlyAFewStayOnPastBedtime() {
        assertTrue(share(moment(11, 0, 0)) < 0.25f)
        assertTrue(share(moment(11, 2)) in 0.01f..0.1f)
        assertTrue(share(moment(11, 5, 15)) > share(moment(11, 3)))
    }

    @Test fun oneNightLastsPastMidnight() {
        assertEquals(moment(10, 22).night, moment(11, 3).night)
        assertNotEquals(moment(10, 22).night, moment(11, 22).night)
    }

    @Test fun lateSunsetsStillGetLights() {
        val late = NightMoment(hour = 24.8f, sunset = 23.5f, sunrise = 27.5f, night = 1)
        assertTrue(share(late) > 0.1f)
    }

    @Test fun marksAreReadFromTheCatalogue() {
        val scene = """[{"alpha":0.5,"path":"M0,0 L1,0 L1,1 Z","lights":"M0,0 L1,0 L1,1 Z","water":"M0,2 L1,2 L1,3 Z"},{"alpha":1,"path":"M0,0 L1,0 L1,1 Z"}]"""
        val json = """{"format":1,"revision":1,"scenes":[{"id":"a","name":"a","country":"X","latitude":0,"longitude":0,"radiusKm":10,"scene":$scene,"landmark":[{"alpha":1,"path":"M0,0 L1,0 L1,1 Z"}]}]}"""
        val (marked, plain) = SceneCatalogData.parse(json)!!.scenes.single().scene
        assertTrue(marked.hasMarks)
        assertEquals("M0,0 L1,0 L1,1 Z", marked.lights)
        assertNull(marked.beacons)
        assertTrue(!plain.hasMarks)
    }

    @Test fun placesWithoutAForecastFollowTheSun() {
        val evening = NightMoment.at(6.93, 79.85, millis(10, 21, 0))!!
        assertEquals(21f, evening.hour, 0.3f)
        assertEquals(18.4f, evening.sunset, 0.5f)
        assertEquals(1f, evening.darkness, 0f)
        assertEquals(0f, NightMoment.at(6.93, 79.85, millis(10, 12, 0))!!.darkness, 0f)
        assertEquals(0f, NightMoment.at(34.05, -118.24, millis(11, 4, 0))!!.darkness, 0f)
    }

    @Test fun placesInMidnightSunHaveNoNight() {
        assertNull(NightMoment.at(78.2, 15.6, millis(21, 23, 0)))
    }
}
