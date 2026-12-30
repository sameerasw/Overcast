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

    fun moment(context: Context, millis: Long, now: Long): String {
        val is24Hour = DateFormat.is24HourFormat(context)
        val format = if (WeatherTime.isToday(millis, now)) {
            WeatherTime.formatter(if (is24Hour) "HH:mm" else "h:mm a")
        } else {
            WeatherTime.dateFormatter(if (is24Hour) "EEEHHmm" else "EEEhmm")
        }
        return format.format(Date(millis))
    }
}
