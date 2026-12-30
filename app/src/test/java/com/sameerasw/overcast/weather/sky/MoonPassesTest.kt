package com.sameerasw.overcast.weather.sky

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Expected times are from the US Naval Observatory, https://aa.usno.navy.mil/data/RS_OneDay
class MoonPassesTest {
    private class Place(val latitude: Double, val longitude: Double, zone: String) {
        private val zone = ZoneId.of(zone)

        fun at(time: String): Float? =
            MoonPasses.progress(LocalDateTime.parse(time).atZone(zone).toInstant().toEpochMilli(), latitude, longitude)
    }

    private val berlin = Place(52.52, 13.40, "Europe/Berlin")
    private val newYork = Place(40.71, -74.00, "America/New_York")
    private val kandy = Place(7.29, 80.63, "Asia/Colombo")
    private val sydney = Place(-33.87, 151.21, "Australia/Sydney")

    @Test
    fun moonrise() {
        assertNull(berlin.at("2026-12-24T15:59"))
        assertEquals(0f, berlin.at("2026-12-24T16:07")!!, 0.02f)
        assertNull(sydney.at("2027-06-19T16:46"))
        assertNotNull(sydney.at("2027-06-19T16:54"))
    }

    @Test
    fun moonset() {
        assertEquals(1f, berlin.at("2026-12-24T09:04")!!, 0.02f)
        assertNull(berlin.at("2026-12-24T09:12"))
        assertNotNull(newYork.at("2026-12-30T11:15"))
        assertNull(newYork.at("2026-12-30T11:23"))
        assertNotNull(kandy.at("2026-12-30T11:28"))
        assertNull(kandy.at("2026-12-30T11:36"))
    }

    @Test
    fun highestHalfWayThrough() {
        assertEquals(0.5f, newYork.at("2026-12-30T05:31")!!, 0.03f)
        assertEquals(0.5f, berlin.at("2026-12-30T05:31")!!, 0.03f)
        assertEquals(0.5f, kandy.at("2026-12-30T05:24")!!, 0.03f)
    }

    @Test
    fun placesAreNotMixedUp() {
        val first = newYork.at("2026-12-30T05:31")
        berlin.at("2026-12-30T05:31")
        assertEquals(first, newYork.at("2026-12-30T05:31"))
    }

    @Test
    fun polarMoonsAreHandled() {
        val svalbard = Place(78.22, 15.65, "Arctic/Longyearbyen")
        val week = (1..27).map { svalbard.at("2026-12-%02dT12:00".format(it)) }
        assertTrue(week.any { it == null } && week.any { it == 0.5f })
    }
}
