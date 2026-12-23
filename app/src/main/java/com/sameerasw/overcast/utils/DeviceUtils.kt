package com.sameerasw.overcast.utils

import android.os.Build
import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager

object DeviceUtils {
    
    private const val LOW_RAM_BYTES = 3_000_000_000L

    fun isPowerSaveMode(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isPowerSaveMode == true
    }

    
    fun isLowEndDevice(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        if (manager.isLowRamDevice) return true
        val info = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        return info.totalMem in 1 until LOW_RAM_BYTES
    }

    // One UI 7 is the first whose launcher blurs behind third party widgets.
    val supportsWidgetBlur: Boolean
        get() = Build.MANUFACTURER.equals("samsung", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
}
