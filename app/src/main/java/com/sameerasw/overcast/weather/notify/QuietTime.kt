package com.sameerasw.overcast.weather.notify

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.ZoneId

internal object QuietTime {
    private const val NIGHT_START = 23
    private const val NIGHT_END = 7

    // Bedtime mode and other system modes turn on Do Not Disturb, so this covers them too.
    fun doNotDisturb(context: Context): Boolean =
        when (context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            NotificationManager.INTERRUPTION_FILTER_ALARMS,
            NotificationManager.INTERRUPTION_FILTER_NONE,
            -> true
            else -> false
        }

    fun isNight(now: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        Instant.ofEpochMilli(now).atZone(zone).hour.let { it >= NIGHT_START || it < NIGHT_END }

    fun morningAfter(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val morning = local.toLocalDate().atTime(NIGHT_END, 0).atZone(zone)
        return (if (morning.isAfter(local)) morning else local.toLocalDate().plusDays(1).atTime(NIGHT_END, 0).atZone(zone)).toInstant().toEpochMilli()
    }

    // The system only tells running apps, so held alerts also have a timed check of their own.
    fun watch(context: Context) {
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent?) {
                    if (!doNotDisturb(context) && WeatherNotifications.hasHeldAlerts(context)) WeatherNotifications.enqueueAlertCheck(context)
                }
            },
            IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}
