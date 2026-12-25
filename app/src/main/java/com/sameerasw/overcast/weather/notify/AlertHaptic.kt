package com.sameerasw.overcast.weather.notify

import android.app.NotificationChannel
import android.os.Build
import android.os.VibrationEffect
import com.sameerasw.overcast.weather.model.AlertLevel
import com.sameerasw.overcast.weather.model.WeatherAlert

// Timings alternate between off and on, starting with off.
internal enum class AlertHaptic(private val timings: LongArray, private val amplitudes: IntArray) {
    SEVERE(
        longArrayOf(0, 250, 120, 250, 120, 500),
        intArrayOf(0, 180, 0, 180, 0, 255),
    ),
    EXTREME(
        longArrayOf(0, 150, 80, 150, 80, 150, 80, 700, 250, 150, 80, 150, 80, 150, 80, 900),
        intArrayOf(0, 160, 0, 200, 0, 230, 0, 255, 0, 160, 0, 200, 0, 230, 0, 255),
    ),
    ;

    fun effect(): VibrationEffect = VibrationEffect.createWaveform(timings, amplitudes, -1)

    fun applyTo(channel: NotificationChannel) {
        channel.enableVibration(true)
        channel.vibrationPattern = timings
        // Channels can only carry strengths from Android 15.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) channel.vibrationEffect = effect()
    }

    companion object {
        fun of(alert: WeatherAlert): AlertHaptic = if (alert.level == AlertLevel.RED) EXTREME else SEVERE
    }
}
