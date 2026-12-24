package com.sameerasw.overcast.weather.alerts

import android.content.Context
import android.text.format.DateFormat
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.model.WeatherAlert
import java.util.Date

object AlertTiming {
    fun label(context: Context, alert: WeatherAlert, now: Long = System.currentTimeMillis()): String? {
        val until = alert.expiresMillis ?: return null
        val from = alert.effectiveMillis?.takeIf { it > now }
            ?: return context.getString(R.string.weather_alert_until, moment(context, until, now))
        return "${moment(context, from, now)} – ${moment(context, until, now)}"
    }

    private fun moment(context: Context, millis: Long, now: Long): String {
        val time = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
        return WeatherTime.formatter(if (WeatherTime.isToday(millis, now)) time else "EEE $time").format(Date(millis))
    }
}
