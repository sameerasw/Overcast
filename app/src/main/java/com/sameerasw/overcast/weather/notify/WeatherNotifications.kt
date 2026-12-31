package com.sameerasw.overcast.weather.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.activities.MainActivity
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.alerts.ConditionAlerts
import com.sameerasw.overcast.weather.alerts.ConditionEvent
import com.sameerasw.overcast.weather.alerts.ConditionHour
import com.sameerasw.overcast.weather.alerts.ConditionKind
import com.sameerasw.overcast.weather.alerts.ConditionText
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.aqi.AqiProviders
import com.sameerasw.overcast.weather.aqi.AqiRepository
import com.sameerasw.overcast.weather.aqi.PollenType
import com.sameerasw.overcast.weather.extra.ExtraRepository
import com.sameerasw.overcast.weather.effects.WeatherSimulation
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.sky.AuroraForecast
import com.sameerasw.overcast.weather.sky.SkyEventKind
import com.sameerasw.overcast.weather.sky.SkyEvents
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt

object WeatherNotifications {
    private const val CHANNEL_SUMMARY = "daily_summary"
    private const val CHANNEL_EVENING = "evening_summary"
    private const val CHANNEL_RAIN = "rain_soon"
    private const val CHANNEL_SKY = "sky_events"
    private const val CHANNEL_SEVERE = "severe_weather"
    private const val CHANNEL_SEVERE_HAPTIC = "severe_weather_haptic"
    private const val CHANNEL_EXTREME_HAPTIC = "extreme_weather_haptic"
    private const val CHANNEL_OTHER = "other_weather"
    private const val CHANNEL_CONDITIONS = "conditions"
    private const val ID_SKY_BASE = 3200
    private const val SKY_PREFS = "sky_alerts"
    private const val KEY_SKY_SENT = "sent"
    private const val HOUR_MS = 60 * 60_000L
    private const val ID_SUMMARY = 3101
    private const val ID_RAIN = 3102
    private const val ID_SEVERE = 3103
    private const val ID_CONDITION = 3104
    private const val ID_EVENING = 3105
    private const val ID_EARTHQUAKE = 3106
    private const val EARTHQUAKE_PREFS = "earthquake_alerts"
    private const val EARTHQUAKE_FRESH_MS = 6 * 60 * 60_000L
    private const val EVENING_RUN_WORK = "evening_summary_run"
    private const val EVENING_PICTURE_FROM_HOUR = 6
    private const val SEVERE_PREFS = "severe_alerts"
    private const val TEST_TAG = "test|"
    internal const val EXTRA_ALERT = "com.sameerasw.overcast.extra.ALERT"
    private const val CONDITION_PREFS = "condition_alerts"
    private const val HELD_PREFS = "held_alerts"
    private const val KEY_HELD = "held"
    private const val CONDITION_MEMORY_MS = 3 * 24 * HOUR_MS
    private const val HELD_CHECK_REQUEST_CODE = 3104
    private const val HELD_CHECK_MS = HOUR_MS
    private const val DAY_MS = 24 * HOUR_MS
    private const val SUMMARY_WORK = "morning_summary"
    private const val SUMMARY_RUN_WORK = "morning_summary_run"
    private const val SUMMARY_ALARM_REQUEST_CODE = 3101
    internal const val ACTION_MORNING_SUMMARY = "com.sameerasw.overcast.action.MORNING_SUMMARY"
    internal const val ACTION_EVENING_SUMMARY = "com.sameerasw.overcast.action.EVENING_SUMMARY"
    private const val RAIN_THRESHOLD_MM = 0.1
    private const val RAIN_CHANCE = 60
    private const val RAIN_LOOK_AHEAD_MS = 45 * 60_000L
    // A new spell has to start this long after the last alerted one before it counts as new rain.
    private const val RAIN_COOLDOWN_MS = 3 * 60 * 60_000L
    private const val ALERT_CHECK_WORK = "alert_check"
    private const val RAIN_CHECK_REQUEST_CODE = 3102
    private const val RAIN_CHECK_WINDOW_MS = 15 * 60_000L

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, context.getString(R.string.notify_channel_summary), NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_EVENING, context.getString(R.string.notify_evening_summary), NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_RAIN, context.getString(R.string.notify_channel_rain), NotificationManager.IMPORTANCE_HIGH),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SKY, context.getString(R.string.notify_channel_sky), NotificationManager.IMPORTANCE_DEFAULT),
        )
        ensureSevereChannels(context, manager)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_OTHER, context.getString(R.string.notify_other_alert), NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_CONDITIONS, context.getString(R.string.notify_condition_alerts), NotificationManager.IMPORTANCE_LOW),
        )
    }

    // A channel's vibration is fixed once it exists, so the custom ones need channels of their own.
    private fun ensureSevereChannels(context: Context, manager: NotificationManager) {
        val severe = context.getString(R.string.notify_severe_alert)
        if (SettingsRepository(context).isAlertHapticsEnabled()) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_SEVERE_HAPTIC, severe, NotificationManager.IMPORTANCE_HIGH).also(AlertHaptic.SEVERE::applyTo),
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_EXTREME_HAPTIC, context.getString(R.string.notify_extreme_alert), NotificationManager.IMPORTANCE_HIGH)
                    .also(AlertHaptic.EXTREME::applyTo),
            )
            retireChannels(manager, CHANNEL_SEVERE)
        } else {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_SEVERE, severe, NotificationManager.IMPORTANCE_HIGH))
            retireChannels(manager, CHANNEL_SEVERE_HAPTIC, CHANNEL_EXTREME_HAPTIC)
        }
    }

    // Deleting a channel also removes its notifications, so one with a warning still showing is left for later.
    private fun retireChannels(manager: NotificationManager, vararg ids: String) {
        val showing = manager.activeNotifications.map { it.notification.channelId }.toSet()
        ids.filter { it !in showing && manager.getNotificationChannel(it) != null }.forEach(manager::deleteNotificationChannel)
    }

    private fun alertChannel(context: Context, alert: WeatherAlert): String = when {
        !alert.isUrgent -> CHANNEL_OTHER
        !SettingsRepository(context).isAlertHapticsEnabled() -> CHANNEL_SEVERE
        AlertHaptic.of(alert) == AlertHaptic.EXTREME -> CHANNEL_EXTREME_HAPTIC
        else -> CHANNEL_SEVERE_HAPTIC
    }

    private fun post(
        context: Context,
        channel: String,
        id: Int,
        title: String,
        text: String,
        picture: Bitmap? = null,
        tag: String? = null,
        place: String? = null,
        expiresMillis: Long? = null,
        iconRes: Int = R.drawable.rounded_cloud_24,
        badge: Bitmap? = null,
        accent: Int? = null,
        alertTag: String? = null,
    ): Boolean {
        if (!canPost(context)) return false
        ensureChannels(context)
        val open = PendingIntent.getActivity(
            context,
            alertTag?.hashCode() ?: id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { alertTag?.let { putExtra(EXTRA_ALERT, it) } },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(iconRes)
            .setLargeIcon(badge)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(
                if (picture != null) {
                    NotificationCompat.BigPictureStyle().bigPicture(picture).bigLargeIcon(null as Bitmap?).setSummaryText(text)
                } else {
                    NotificationCompat.BigTextStyle().bigText(text)
                },
            )
            .setContentIntent(open)
            .setAutoCancel(true)
            .setSubText(place)
            .apply { accent?.let { setColor(it) } }
            .apply { expiresMillis?.let { setTimeoutAfter((it - System.currentTimeMillis()).coerceAtLeast(1L)) } }
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(tag, id, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun scheduleSummaries(context: Context) {
        val app = context.applicationContext
        val settings = SettingsRepository(app)
        // Cancel any legacy periodic work so daily alerts are driven by local wall-clock alarms.
        WorkManager.getInstance(app).cancelUniqueWork(SUMMARY_WORK)
        scheduleSummary(app, settings.getMorningSummaryHour().takeIf { settings.isMorningSummaryEnabled() }, ACTION_MORNING_SUMMARY, SUMMARY_RUN_WORK)
        scheduleSummary(app, settings.getEveningSummaryHour().takeIf { settings.isEveningSummaryEnabled() }, ACTION_EVENING_SUMMARY, EVENING_RUN_WORK)
    }

    private fun scheduleSummary(app: Context, hour: Int?, action: String, runWork: String) {
        val alarmManager = app.getSystemService(AlarmManager::class.java)
        val pendingIntent = summaryPendingIntent(app, action)
        if (hour == null) {
            alarmManager?.cancel(pendingIntent)
            WorkManager.getInstance(app).cancelUniqueWork(runWork)
            return
        }
        val triggerAtMillis = nextSummaryMillis(hour)
        if (alarmManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
            }
        }
    }

    internal fun nextSummaryMillis(hour: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val next = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
        }
        return next.timeInMillis
    }

    internal fun enqueueMorningSummary(context: Context) = enqueueSummary(context, OneTimeWorkRequestBuilder<MorningSummaryWorker>().build(), SUMMARY_RUN_WORK)

    internal fun enqueueEveningSummary(context: Context) = enqueueSummary(context, OneTimeWorkRequestBuilder<EveningSummaryWorker>().build(), EVENING_RUN_WORK)

    private fun enqueueSummary(context: Context, request: OneTimeWorkRequest, runWork: String) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(runWork, ExistingWorkPolicy.REPLACE, request)
    }

    private fun summaryPendingIntent(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            SUMMARY_ALARM_REQUEST_CODE,
            Intent(context, SummaryReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    fun postEveningSummary(context: Context, snapshot: WeatherSnapshot): Boolean {
        val units = WeatherUnits.from(SettingsRepository(context))
        val zone = WeatherTime.zoneOf(snapshot)
        val outlook = TomorrowOutlook.of(snapshot, System.currentTimeMillis(), zone) ?: return false
        val condition = WeatherFormat.conditionLabel(context, outlook.condition)
        val rainFrom = outlook.hours.firstOrNull { it.chanceOfRain >= RAIN_CHANCE }
        val parts = listOfNotNull(
            outlook.colderByC?.let {
                val amount = if (units.temperature == TemperatureUnit.FAHRENHEIT) it * 9 / 5 else it
                context.getString(R.string.notify_evening_colder, "${amount.roundToInt()}°".localized())
            },
            if (outlook.muchWetter) context.getString(R.string.notify_evening_wetter) else null,
            "${WeatherFormat.temperature(outlook.highC, units.temperature)} / ${WeatherFormat.temperature(outlook.lowC, units.temperature)}",
            condition,
            rainFrom?.let { context.getString(R.string.notify_rain_from, clockTime(it.timeMillis)) },
        )
        val morning = outlook.date.atTime(EVENING_PICTURE_FROM_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
        val tomorrow = snapshot.copy(highC = outlook.highC, lowC = outlook.lowC, condition = outlook.condition, conditionText = condition, isDay = true)
        return post(
            context,
            CHANNEL_EVENING,
            ID_EVENING,
            context.getString(R.string.notify_evening_title, DemoMode.name(snapshot.locationName)),
            parts.joinToString(" · "),
            runCatching { DayPreviewRenderer.render(context, tomorrow, morning) }.getOrNull(),
            iconRes = R.drawable.rounded_bedtime_24,
        )
    }

    private fun clockTime(millis: Long): String =
        DateFormat.getTimeInstance(DateFormat.SHORT).apply { timeZone = WeatherTime.timeZone }.format(Date(millis))

    fun postSummary(context: Context, snapshot: WeatherSnapshot): Boolean {
        val units = WeatherUnits.from(SettingsRepository(context))
        val now = System.currentTimeMillis()
        val rainFrom = snapshot.upcomingHours(now).firstOrNull { it.chanceOfRain >= RAIN_CHANCE && isToday(it.timeMillis, now) }
        val parts = buildList {
            add("${WeatherFormat.temperature(snapshot.todayHighC(now), units.temperature)} / ${WeatherFormat.temperature(snapshot.todayLowC(now), units.temperature)}")
            add(localizedConditionText(context, snapshot))
            rainFrom?.let { add(context.getString(R.string.notify_rain_from, clockTime(it.timeMillis))) }
        }
        val picture = runCatching { DayPreviewRenderer.render(context, snapshot, now) }.getOrNull()
        return post(
            context,
            CHANNEL_SUMMARY,
            ID_SUMMARY,
            context.getString(R.string.notify_summary_title, DemoMode.name(snapshot.locationName)),
            parts.joinToString(" · "),
            picture,
        )
    }

    // Severe warnings are never held: Do Not Disturb silences them by itself, and the user can let that channel through.
    suspend fun checkAll(context: Context, snapshot: WeatherSnapshot) {
        checkOfficialAlerts(context, snapshot)
        checkEarthquakes(context, snapshot)
        val held = listOf(checkRainSoon(context, snapshot), checkConditions(context, snapshot), checkSkyEvents(context, snapshot)).any { it }
        context.getSharedPreferences(HELD_PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_HELD, held).apply()
        scheduleHeldCheck(context, held)
    }

    fun hasHeldAlerts(context: Context): Boolean = context.getSharedPreferences(HELD_PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HELD, false)

    // RTC rather than RTC_WAKEUP: a held alert can wait until the phone is next in use.
    private fun scheduleHeldCheck(context: Context, held: Boolean) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val check = checkIntent(context, HELD_CHECK_REQUEST_CODE)
        val now = System.currentTimeMillis()
        when {
            !held -> alarmManager.cancel(check)
            QuietTime.isNight(now) -> alarmManager.setWindow(AlarmManager.RTC, QuietTime.morningAfter(now), RAIN_CHECK_WINDOW_MS, check)
            else -> alarmManager.setWindow(AlarmManager.RTC, now + HELD_CHECK_MS, RAIN_CHECK_WINDOW_MS, check)
        }
    }

    // Returns true when an alert was due but held for later.
    private fun checkRainSoon(context: Context, snapshot: WeatherSnapshot): Boolean {
        val settings = SettingsRepository(context)
        if (!settings.isRainAlertEnabled()) {
            scheduleRainCheck(context, null)
            return false
        }
        val now = System.currentTimeMillis()
        val plan = rainAlertPlan(rainStarts(snapshot, now), settings.getLastRainAlertMillis(), now)
        val held = plan.alertFor != null && QuietTime.doNotDisturb(context)
        plan.alertFor?.takeIf { !held }?.let { startsAt ->
            settings.setLastRainAlertMillis(startsAt)
            val minutes = ((startsAt - now) / 60_000L).toInt().coerceAtLeast(5)
            post(context, CHANNEL_RAIN, ID_RAIN, context.getString(R.string.notify_rain_title), context.getString(R.string.nowcast_rain_starting, minutes).localized())
        }
        scheduleRainCheck(context, plan.checkAt)
        return held
    }

    private suspend fun checkConditions(context: Context, snapshot: WeatherSnapshot): Boolean {
        val settings = SettingsRepository(context)
        val levels = ConditionKind.entries.mapNotNull { kind -> settings.getConditionLevel(kind)?.let { kind to it } }.toMap()
        if (levels.isEmpty() || !canPost(context)) return false
        val now = System.currentTimeMillis()
        val zone = WeatherTime.zoneOf(snapshot)
        val hours = conditionHours(context, snapshot, levels.keys, now)
        val aqi = if (ConditionKind.AIR in levels || ConditionKind.POLLEN in levels) airQuality(context, settings) else null
        val warned = if (settings.isSevereAlertEnabled()) snapshot.activeAlerts(now).filter { it.isUrgent }.map { it.kind }.toSet() else emptySet()
        val prefs = context.getSharedPreferences(CONDITION_PREFS, Context.MODE_PRIVATE)
        val sent = prefs.all.mapNotNull { (key, at) -> (at as? Long)?.let { key to it } }.toMap().filterValues { now - it < CONDITION_MEMORY_MS }.toMutableMap()
        val quiet = QuietTime.isNight(now) || QuietTime.doNotDisturb(context)
        var held = false
        levels.forEach { (kind, level) ->
            val event = ConditionAlerts.find(kind, level, hours, aqi, now, zone) ?: return@forEach
            val key = ConditionAlerts.dayKey(event, level, snapshot.locationName, zone)
            if (ConditionAlerts.alreadySent(key, sent, now) || coveredBy(kind) in warned) return@forEach
            if (quiet) {
                held = true
            } else if (postCondition(context, event, aqi?.pollen.orEmpty(), snapshot.locationName, now)) {
                sent[key] = now
            }
        }
        val editor = prefs.edit().clear()
        sent.forEach { (key, at) -> editor.putLong(key, at) }
        editor.apply()
        return held
    }

    private suspend fun conditionHours(context: Context, snapshot: WeatherSnapshot, kinds: Set<ConditionKind>, now: Long): List<ConditionHour> {
        val hours = snapshot.upcomingHours(now).map { ConditionHour(it.timeMillis, it.tempC, it.windGustKph ?: it.windKph, it.uvIndex) }
        val lacking = ConditionKind.WIND in kinds && hours.none { it.gustKph != null } || ConditionKind.UV in kinds && hours.none { it.uvIndex != null }
        val location = WeatherRepository.lastFetchLocation()
        if (!lacking || location == null || !SettingsRepository(context).isFillGapsEnabled()) return hours
        val extra = quietly { ExtraRepository.windAndUv(location) }.orEmpty()
        return hours + extra.map { hour ->
            ConditionHour(
                hour.timeMillis,
                gustKph = hour.gustKph.takeIf { hours.none { known -> known.gustKph != null } },
                uvIndex = hour.uvIndex.takeIf { hours.none { known -> known.uvIndex != null } },
            )
        }
    }

    private suspend fun airQuality(context: Context, settings: SettingsRepository): AqiData? =
        if (settings.getAqiProvider() == AqiProviders.OFF_ID) null else quietly { AqiRepository.current(context) }

    private suspend fun <T> quietly(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    // An official severe warning for the same thing makes the user's own alert redundant.
    private fun coveredBy(kind: ConditionKind): AlertKind? = when (kind) {
        ConditionKind.FROST -> AlertKind.COLD
        ConditionKind.WIND -> AlertKind.WIND
        else -> null
    }

    private fun postCondition(context: Context, event: ConditionEvent, pollen: Map<PollenType, Double>, place: String?, now: Long, tag: String = event.kind.name): Boolean = post(
        context,
        CHANNEL_CONDITIONS,
        ID_CONDITION,
        context.getString(event.kind.titleRes),
        ConditionText.event(context, event, pollen, WeatherUnits.from(SettingsRepository(context)), now),
        tag = tag,
        place = place?.let(DemoMode::name),
        expiresMillis = maxOf(event.untilMillis, now + HOUR_MS),
        iconRes = event.kind.iconRes,
    )

    fun postTestCondition(context: Context, kind: ConditionKind): Boolean {
        val now = System.currentTimeMillis()
        val value = kind.levels[1].toDouble()
        val event = ConditionEvent(kind, value, now + 6 * HOUR_MS, now + 4 * HOUR_MS, now + 8 * HOUR_MS)
        return postCondition(context, event, mapOf(PollenType.GRASS to value), WeatherRepository.state.value.snapshot?.locationName, now, "test|${kind.name}")
    }

    internal class RainAlertPlan(val alertFor: Long?, val checkAt: Long?)

    internal fun rainAlertPlan(starts: List<Long>, lastAlertFor: Long, now: Long): RainAlertPlan {
        val due = starts.firstOrNull { it - lastAlertFor >= RAIN_COOLDOWN_MS && it - now <= RAIN_LOOK_AHEAD_MS }
        val last = due ?: lastAlertFor
        val next = starts.firstOrNull { it - last >= RAIN_COOLDOWN_MS && it - now > RAIN_LOOK_AHEAD_MS }
        return RainAlertPlan(due, next?.let { it - RAIN_LOOK_AHEAD_MS })
    }

    // Prefers the 15-minute nowcast and falls back to the hourly rain chance.
    internal fun rainStarts(snapshot: WeatherSnapshot, now: Long): List<Long> {
        val slots = snapshot.extras?.minutely.orEmpty()
            .filter { it.timeMillis + Nowcast.SLOT_MS > now }
            .map { it.timeMillis to (it.mm >= RAIN_THRESHOLD_MM) }
            .ifEmpty { snapshot.upcomingHours(now).map { it.timeMillis to (it.chanceOfRain >= RAIN_CHANCE) } }
        return slots.filterIndexed { index, (time, wet) -> wet && time >= now && (index == 0 || !slots[index - 1].second) }.map { it.first }
    }

    private fun scheduleRainCheck(context: Context, atMillis: Long?) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val check = checkIntent(context, RAIN_CHECK_REQUEST_CODE)
        if (atMillis == null) {
            alarmManager.cancel(check)
        } else {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, atMillis, RAIN_CHECK_WINDOW_MS, check)
        }
    }

    private fun checkIntent(context: Context, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, RainCheckReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun enqueueAlertCheck(context: Context) {
        val request = OneTimeWorkRequestBuilder<AlertCheckWorker>().build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniqueWork(ALERT_CHECK_WORK, ExistingWorkPolicy.REPLACE, request)
    }

    private fun checkOfficialAlerts(context: Context, snapshot: WeatherSnapshot) {
        val settings = SettingsRepository(context)
        val prefs = context.getSharedPreferences(SEVERE_PREFS, Context.MODE_PRIVATE)
        val severe = settings.isSevereAlertEnabled()
        val other = settings.isOtherAlertEnabled()
        if (!severe && !other) {
            prefs.edit().clear().apply()
            return
        }
        if (!canPost(context)) return
        val now = System.currentTimeMillis()
        val alerts = (WeatherSimulation.alertsFor(settings.getSimulatedAlertId(), now, context) ?: snapshot.activeAlerts(now))
            .filter { if (it.isUrgent) severe else other }
        val announced = prefs.all.mapNotNull { (key, until) -> (until as? Long)?.let { key to it } }.toMap()
        val plan = alertPlan(snapshot.locationName, alerts, announced, now)
        plan.replaced.forEach { NotificationManagerCompat.from(context).cancel(it, ID_SEVERE) }
        plan.fresh.forEach { (key, alert) -> postAlert(context, key, alert, snapshot.locationName) }
        val editor = prefs.edit().clear()
        plan.announced.forEach { (key, until) -> editor.putLong(key, until) }
        editor.apply()
    }

    fun cancelEarthquake(context: Context, id: String) = NotificationManagerCompat.from(context).cancel(id, ID_EARTHQUAKE)

    private fun checkEarthquakes(context: Context, snapshot: WeatherSnapshot) {
        if (!SettingsRepository(context).isEarthquakeNotificationEnabled() || !canPost(context)) return
        val now = System.currentTimeMillis()
        val prefs = context.getSharedPreferences(EARTHQUAKE_PREFS, Context.MODE_PRIVATE)
        val announced = prefs.all.mapNotNull { (key, until) -> (until as? Long)?.takeIf { it > now }?.let { key to it } }.toMap()
        val hidden = SettingsRepository(context).hiddenAlertIds(now)
        // A quake already announced by an official warning doesn't get a second notification.
        val settings = SettingsRepository(context)
        val covered = snapshot.mergedAlerts(hidden, now)
            .filter { if (it.isUrgent) settings.isSevereAlertEnabled() else settings.isOtherAlertEnabled() }
            .flatMap { it.linked.orEmpty() }
            .filter { it.occurredMillis != null }
            .map { it.id }
            .toSet()
        covered.forEach { cancelEarthquake(context, it) }
        val fresh = snapshot.recentEarthquakes(now).filter { alert ->
            alert.id !in announced && alert.id !in hidden && alert.id !in covered && alert.occurredMillis?.let { now - it <= EARTHQUAKE_FRESH_MS } == true
        }
        val posted = fresh.filter { postAlert(context, it.id, it, snapshot.locationName, ID_EARTHQUAKE) }
        val editor = prefs.edit().clear()
        announced.forEach { (key, until) -> editor.putLong(key, until) }
        posted.forEach { editor.putLong(it.id, it.expiresMillis ?: (now + DAY_MS)) }
        editor.apply()
    }

    private fun postAlert(context: Context, tag: String, alert: WeatherAlert, place: String?, id: Int = ID_SEVERE): Boolean = post(
        context,
        alertChannel(context, alert),
        id,
        alert.event,
        listOfNotNull(AlertTiming.label(context, alert), alert.headline.takeIf { it != alert.event } ?: alert.source).joinToString(" · "),
        picture = runCatching { AlertImageRenderer.banner(context, alert) }.getOrNull(),
        tag = tag,
        place = place?.let(DemoMode::name),
        expiresMillis = alert.expiresMillis,
        iconRes = alert.kind.iconRes,
        badge = runCatching { AlertImageRenderer.badge(context, alert) }.getOrNull(),
        accent = alert.level.color,
        alertTag = tag,
    )

    fun postTestAlert(context: Context, kind: AlertKind): Boolean = postAlert(
        context,
        TEST_TAG + kind.name,
        WeatherSimulation.alertOf(kind, System.currentTimeMillis(), context),
        WeatherRepository.state.value.snapshot?.locationName,
    )

    // Returns how many ongoing warnings and earthquakes were posted, or null if notifications are blocked.
    fun postCurrentAlerts(context: Context): Int? {
        if (!canPost(context)) return null
        val snapshot = WeatherRepository.state.value.snapshot ?: return 0
        val place = snapshot.locationName
        val current = snapshot.mergedAlerts()
        current.forEach {
            if (it.occurredMillis == null) postAlert(context, alertTag(place, it), it, place) else postAlert(context, it.id, it, place, ID_EARTHQUAKE)
        }
        return current.size
    }

    // The alert a tapped notification was about, if it's still running.
    internal fun findAlert(snapshot: WeatherSnapshot, tag: String, now: Long = System.currentTimeMillis(), context: Context? = null): WeatherAlert? {
        if (tag.startsWith(TEST_TAG)) {
            return AlertKind.entries.firstOrNull { it.name == tag.removePrefix(TEST_TAG) }?.let { WeatherSimulation.alertOf(it, now, context) }
        }
        return snapshot.activeAlerts(now).filter { alertTag(snapshot.locationName, it) == tag }.minByOrNull { it.effectiveMillis ?: 0L }
    }

    private fun alertTag(place: String, alert: WeatherAlert): String = "$place|${alert.event}|${alert.severity.name}"

    internal class AlertPlan(val fresh: Map<String, WeatherAlert>, val announced: Map<String, Long>, val replaced: Set<String>)

    // Offices reissue a running warning every few hours under a new id, so alerts are told apart by place, event and severity.
    internal fun alertPlan(place: String, alerts: List<WeatherAlert>, announced: Map<String, Long>, now: Long): AlertPlan {
        val current = alerts.groupBy { alertTag(place, it) }
        val events = current.keys.map { it.substringBeforeLast('|') }.toSet()
        // The same warning at a new severity takes the place of the earlier one.
        val (replaced, remembered) = announced.filterValues { it > now }.entries
            .partition { (key, _) -> key !in current && key.substringBeforeLast('|') in events }
            .let { (old, kept) -> old.map { it.key }.toSet() to kept.associate { it.key to it.value } }
        return AlertPlan(
            fresh = current.filterKeys { it !in remembered }.mapValues { (_, same) -> same.minBy { it.effectiveMillis ?: 0L } },
            announced = remembered + current.mapValues { (_, same) -> same.maxOf { it.expiresMillis ?: (now + DAY_MS) } },
            replaced = replaced,
        )
    }

    private suspend fun checkSkyEvents(context: Context, snapshot: WeatherSnapshot): Boolean {
        val settings = SettingsRepository(context)
        if (!settings.isSkyAlertEnabled() || !canPost(context)) return false
        val now = System.currentTimeMillis()
        val latitude = WeatherRepository.lastFetchLocation()?.latitude
        val kp = if (latitude != null && abs(latitude) >= 44.0) runCatching { AuroraForecast.kpForecast() }.getOrDefault(emptyList()) else emptyList()
        val prefs = context.getSharedPreferences(SKY_PREFS, Context.MODE_PRIVATE)
        val sent = prefs.getStringSet(KEY_SKY_SENT, emptySet()).orEmpty().filter { key ->
            key.substringAfterLast(':').toLongOrNull()?.let { it * HOUR_MS > now - 30L * 24 * HOUR_MS } == true
        }.toMutableSet()
        val night = QuietTime.isNight(now)
        val doNotDisturb = QuietTime.doNotDisturb(context)
        var held = false
        SkyEvents.upcoming(context, snapshot, latitude, kp, now).forEach { event ->
            val until = event.timeMillis - now
            val due = when (event.kind) {
                SkyEventKind.METEOR_SHOWER -> until in 0..8 * HOUR_MS
                SkyEventKind.AURORA -> until in -3 * HOUR_MS..12 * HOUR_MS
                SkyEventKind.FIRST_SNOW, SkyEventKind.SOLAR_ECLIPSE, SkyEventKind.LUNAR_ECLIPSE -> until in 0..24 * HOUR_MS
                SkyEventKind.SOLSTICE, SkyEventKind.EQUINOX -> until in -6 * HOUR_MS..12 * HOUR_MS
                SkyEventKind.NEW_MOON -> false
            }
            val key = "${event.kind.name}:${event.timeMillis / HOUR_MS}"
            if (!due || key in sent) return@forEach
            if (doNotDisturb || (night && event.kind != SkyEventKind.AURORA)) {
                held = true
                return@forEach
            }
            val title = event.name?.let { context.getString(event.titleRes, it) } ?: context.getString(event.titleRes)
            val time = clockTime(event.timeMillis)
            val text = when (event.kind) {
                SkyEventKind.METEOR_SHOWER -> {
                    val cloud = snapshot.hourly.minByOrNull { abs(it.timeMillis - event.timeMillis) }?.cloudCover
                    listOfNotNull(
                        context.getString(R.string.notify_sky_peaks, time),
                        cloud?.let { context.getString(if (it < 40) R.string.notify_sky_clear else R.string.notify_sky_cloudy) },
                        event.detailRes?.let { context.getString(it) },
                    ).joinToString(" · ")
                }
                SkyEventKind.AURORA -> context.getString(R.string.notify_sky_aurora, event.detail.orEmpty())
                SkyEventKind.FIRST_SNOW -> context.getString(R.string.notify_sky_snow, time)
                SkyEventKind.SOLAR_ECLIPSE, SkyEventKind.LUNAR_ECLIPSE ->
                    listOfNotNull(time, event.detail ?: event.detailRes?.let { context.getString(it) }).joinToString(" · ")
                else -> context.getString(R.string.notify_sky_today)
            }
            if (post(context, CHANNEL_SKY, ID_SKY_BASE + event.kind.ordinal, title, text)) sent += key
        }
        prefs.edit().putStringSet(KEY_SKY_SENT, sent).apply()
        return held
    }

    private fun isToday(millis: Long, now: Long): Boolean {
        return WeatherTime.isToday(millis, now)
    }
}

class SummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            WeatherNotifications.ACTION_MORNING_SUMMARY -> {
                if (!SettingsRepository(context).isMorningSummaryEnabled()) return
                if (WeatherNotifications.canPost(context)) WeatherNotifications.enqueueMorningSummary(context)
                WeatherNotifications.scheduleSummaries(context)
            }
            WeatherNotifications.ACTION_EVENING_SUMMARY -> {
                if (!SettingsRepository(context).isEveningSummaryEnabled()) return
                if (WeatherNotifications.canPost(context)) WeatherNotifications.enqueueEveningSummary(context)
                WeatherNotifications.scheduleSummaries(context)
            }
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> WeatherNotifications.scheduleSummaries(context)
        }
    }
}

class RainCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) = WeatherNotifications.enqueueAlertCheck(context)
}

class AlertCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WeatherRepository.refresh(applicationContext)
        WeatherRepository.state.value.snapshot?.let { WeatherNotifications.checkAll(applicationContext, it) }
        return Result.success()
    }
}

class MorningSummaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WeatherRepository.refresh(applicationContext, force = true)
        val snapshot = WeatherRepository.state.value.snapshot ?: return Result.retry()
        val current = snapshot.atTime(System.currentTimeMillis()) { WeatherFormat.conditionLabel(applicationContext, it) }
        WeatherNotifications.postSummary(applicationContext, current)
        return Result.success()
    }
}

class EveningSummaryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WeatherRepository.refresh(applicationContext, force = true)
        val snapshot = WeatherRepository.state.value.snapshot ?: return Result.retry()
        WeatherNotifications.postEveningSummary(applicationContext, snapshot)
        return Result.success()
    }
}
