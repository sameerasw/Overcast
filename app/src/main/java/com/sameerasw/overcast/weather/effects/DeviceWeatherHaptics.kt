package com.sameerasw.overcast.weather.effects

import android.content.Context
import android.os.SystemClock
import com.sameerasw.overcast.utils.HapticUtil

class DeviceWeatherHaptics(private val context: Context) : WeatherEffectHaptics {
    companion object {
        // Set while another screen owns the motor.
        @Volatile var muted = false
    }

    private var lastDropMs = 0L
    private var lastBurstMs = 0L

    // Every landing ticks, but never faster than the motor can render distinct taps.
    override fun onDrop(intensity: Float, weight: Float) {
        if (muted) return
        val now = SystemClock.uptimeMillis()
        if (now - lastDropMs < MIN_DROP_GAP_MS) return
        lastDropMs = now
        HapticUtil.performCustomHaptic(context, (0.22f + 0.22f * intensity) * (0.7f + 0.6f * weight))
    }

    override fun onHail(intensity: Float, weight: Float) {
        if (!muted) HapticUtil.performCustomHaptic(context, (0.4f + 0.2f * intensity) * (0.8f + 0.4f * weight))
    }

    override fun onStrike(intensity: Float) {
        if (!muted) HapticUtil.performThunderRumble(context, intensity)
    }

    // A new vibration cuts off the one playing, so a launch waits its turn behind a burst.
    override fun onLaunch(weight: Float) {
        if (muted || SystemClock.uptimeMillis() - lastBurstMs < BURST_MS) return
        HapticUtil.performFireworkLaunch(context, 0.6f + 0.4f * weight)
    }

    override fun onBurst(weight: Float, crackle: Boolean) {
        if (muted) return
        lastBurstMs = SystemClock.uptimeMillis()
        HapticUtil.performFireworkBurst(context, 0.6f + 0.4f * weight, crackle)
    }
}

private const val MIN_DROP_GAP_MS = 40L
private const val BURST_MS = 450L
