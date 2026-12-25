package com.sameerasw.overcast.weather.notify

import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    private val minute = 60_000L
    private val now = 1_000_000 * minute

    private fun snapshot(rainMm: List<Double>? = null, rainChance: List<Int> = emptyList()) = WeatherSnapshot(
        locationName = "Test",
        region = "",
        tempC = 20.0,
        feelsLikeC = 20.0,
        condition = WeatherCondition.CLOUDY,
        conditionText = "Cloudy",
        isDay = true,
        humidity = null,
        windKph = 0.0,
        chanceOfRain = null,
        highC = 22.0,
        lowC = 18.0,
        hourly = rainChance.mapIndexed { i, chance -> HourlyForecast(now + (i * 60 - 10) * minute, 20.0, WeatherCondition.CLOUDY, true, chance) },
        alerts = emptyList(),
        updatedAt = now,
        providerId = "test",
        extras = rainMm?.let { WeatherExtras(minutely = it.mapIndexed { i, mm -> MinutelyPrecipitation(now + (i * 15 - 5) * minute, mm) }) },
    )

    @Test
    fun rainAlreadyFallingIsNotAStart() {
        val starts = WeatherNotifications.rainStarts(snapshot(listOf(0.5, 0.5, 0.0, 0.0, 0.4, 0.6)), now)
        assertEquals(listOf(now + 55 * minute), starts)
    }

    @Test
    fun hourlyChanceIsUsedWithoutANowcast() {
        val starts = WeatherNotifications.rainStarts(snapshot(rainChance = listOf(10, 20, 80, 90)), now)
        assertEquals(listOf(now + 110 * minute), starts)
    }

    @Test
    fun nearbyRainAlertsRightAway() {
        val plan = WeatherNotifications.rainAlertPlan(listOf(now + 30 * minute), 0L, now)
        assertEquals(now + 30 * minute, plan.alertFor)
        assertNull(plan.checkAt)
    }

    @Test
    fun rainBetweenRefreshesGetsItsOwnCheck() {
        val plan = WeatherNotifications.rainAlertPlan(listOf(now + 50 * minute), 0L, now)
        assertNull(plan.alertFor)
        assertEquals(now + 5 * minute, plan.checkAt)
    }

    @Test
    fun theSameSpellIsNotAnnouncedTwice() {
        val plan = WeatherNotifications.rainAlertPlan(listOf(now + 40 * minute, now + 100 * minute), now + 30 * minute, now)
        assertNull(plan.alertFor)
        assertNull(plan.checkAt)
    }

    @Test
    fun aLaterSpellIsStillCheckedAfterAnAlert() {
        val plan = WeatherNotifications.rainAlertPlan(listOf(now + 20 * minute, now + 240 * minute), 0L, now)
        assertEquals(now + 20 * minute, plan.alertFor)
        assertEquals(now + 195 * minute, plan.checkAt)
    }

    private fun alert(id: String, event: String = "Wind", severity: AlertSeverity = AlertSeverity.SEVERE, until: Long = now + 300 * minute) =
        WeatherAlert(id, event, event, severity, "", null, until)

    @Test
    fun everyWarningIsAnnounced() {
        val alerts = listOf(alert("1"), alert("2", "Fog", AlertSeverity.MODERATE), alert("3", "Rain", AlertSeverity.EXTREME))
        val plan = WeatherNotifications.alertPlan("Kandy", alerts, emptyMap(), now)
        assertEquals(listOf("Wind", "Fog", "Rain"), plan.fresh.values.map { it.event })
    }

    @Test
    fun aNewSeverityReplacesTheOldNotification() {
        val yellow = alert("1", severity = AlertSeverity.MODERATE)
        val amber = alert("2")
        val first = WeatherNotifications.alertPlan("Kandy", listOf(yellow), emptyMap(), now)
        val second = WeatherNotifications.alertPlan("Kandy", listOf(amber), first.announced, now)
        assertEquals(setOf("Kandy|Wind|MODERATE"), second.replaced)
        assertEquals(setOf("Kandy|Wind|SEVERE"), second.announced.keys)
        val both = WeatherNotifications.alertPlan("Kandy", listOf(yellow, amber), first.announced, now)
        assertEquals(emptySet<String>(), both.replaced)
    }

    @Test
    fun aTappedNotificationFindsItsWarning() {
        val amber = alert("2")
        val current = snapshot().copy(locationName = "Kandy", alerts = listOf(alert("1", severity = AlertSeverity.MODERATE), amber))
        assertEquals(amber, WeatherNotifications.findAlert(current, "Kandy|Wind|SEVERE", now))
        assertNull(WeatherNotifications.findAlert(current, "Galle|Wind|SEVERE", now))
    }

    @Test
    fun aReissuedWarningStaysQuietUntilItGetsWorse() {
        val first = WeatherNotifications.alertPlan("Kandy", listOf(alert("1")), emptyMap(), now)
        val later = now + 240 * minute
        val reissued = alert("2", until = now + 600 * minute)
        val second = WeatherNotifications.alertPlan("Kandy", listOf(reissued), first.announced, later)
        assertEquals(emptyMap<String, WeatherAlert>(), second.fresh)
        assertEquals(listOf(now + 600 * minute), second.announced.values.toList())

        val worse = alert("3", severity = AlertSeverity.EXTREME)
        assertEquals(listOf(worse), WeatherNotifications.alertPlan("Kandy", listOf(worse), second.announced, later).fresh.values.toList())
    }

    @Test
    fun anExpiredWarningOrAnotherPlaceIsNews() {
        val announced = WeatherNotifications.alertPlan("Kandy", listOf(alert("1")), emptyMap(), now).announced
        assertEquals(1, WeatherNotifications.alertPlan("Galle", listOf(alert("1")), announced, now).fresh.size)
        val nextDay = now + 1440 * minute
        assertEquals(1, WeatherNotifications.alertPlan("Kandy", listOf(alert("2", until = nextDay + minute)), announced, nextDay).fresh.size)
    }
}
