package com.sameerasw.overcast.weather.notify

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WeatherNotificationsTest {
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun schedulesSameDayWhenBeforeTargetHourInLocalTimezone() {
        val tz = TimeZone.getTimeZone("Asia/Colombo")
        TimeZone.setDefault(tz)
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 18, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = WeatherNotifications.nextSummaryMillis(hour = 7, nowMillis = now)
        val expected = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 18, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(expected, next)
    }

    @Test
    fun schedulesNextDayWhenAtOrAfterTargetHourInLocalTimezone() {
        val tz = TimeZone.getTimeZone("America/New_York")
        TimeZone.setDefault(tz)
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 18, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = WeatherNotifications.nextSummaryMillis(hour = 7, nowMillis = now)
        val expected = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 19, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertEquals(expected, next)
    }

    @Test
    fun preservesLocalWallClockHourAcrossDstSpringForward() {
        val tz = TimeZone.getTimeZone("America/New_York")
        TimeZone.setDefault(tz)
        // 2026-03-07 08:00 EST -> next day 2026-03-08 07:00 EDT (23-hour day)
        val now = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MARCH, 7, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val next = WeatherNotifications.nextSummaryMillis(hour = 7, nowMillis = now)
        val nextCal = Calendar.getInstance(tz).apply { timeInMillis = next }

        assertEquals(2026, nextCal.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, nextCal.get(Calendar.MONTH))
        assertEquals(8, nextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, nextCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextCal.get(Calendar.MINUTE))
    }
}
