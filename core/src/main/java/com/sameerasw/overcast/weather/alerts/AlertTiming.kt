package com.sameerasw.overcast.weather.alerts

import android.content.Context
import android.text.format.DateFormat
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.model.WeatherAlert
import java.util.Date

object AlertTiming {
    fun label(context: Context, alert: WeatherAlert, now: Long = System.currentTimeMillis()): String? {
        alert.occurredMillis?.let { return moment(context, it, now) }
        val until = alert.expiresMillis ?: return null
        val from = alert.effectiveMillis?.takeIf { it > now }
            ?: return context.getString(R.string.weather_alert_until, moment(context, until, now))
        return "${moment(context, from, now)} – ${moment(context, until, now)}"
    }

    fun moment(context: Context, millis: Long, now: Long): String {
        val format = if (WeatherTime.isToday(millis, now)) {
            WeatherTime.formatter(WeatherTime.timePattern(context))
        } else {
            WeatherTime.dateFormatter(if (DateFormat.is24HourFormat(context)) "EEEHHmm" else "EEEhmm")
        }
        return format.format(Date(millis))
    }
}
