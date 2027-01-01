package com.sameerasw.overcast.weather

import android.content.Context
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import kotlin.math.max

enum class RainIntensity { LIGHT, MODERATE, HEAVY }

class RainSpell(val start: Int, val end: Int?, val lightest: RainIntensity, val heaviest: RainIntensity)

object Nowcast {
    const val RAIN_THRESHOLD_MM = 0.1
    const val SCALE_FLOOR_MM = 2.0
    const val SLOT_MS = 15 * 60_000L
    const val SHORT_RANGE_SLOTS = 8
    private const val LIGHT_MAX_MM = 0.625
    private const val MODERATE_MAX_MM = 1.9
    private const val HEAVY_SPAN_MM = 2.0

    fun intensity(mm: Double): RainIntensity = when {
        mm <= LIGHT_MAX_MM -> RainIntensity.LIGHT
        mm <= MODERATE_MAX_MM -> RainIntensity.MODERATE
        else -> RainIntensity.HEAVY
    }

    fun level(mm: Double): Float {
        if (mm < RAIN_THRESHOLD_MM) return 0f
        val band = when (intensity(mm)) {
            RainIntensity.LIGHT -> mm / LIGHT_MAX_MM
            RainIntensity.MODERATE -> 1 + (mm - LIGHT_MAX_MM) / (MODERATE_MAX_MM - LIGHT_MAX_MM)
            RainIntensity.HEAVY -> 2 + ((mm - MODERATE_MAX_MM) / HEAVY_SPAN_MM).coerceAtMost(1.0)
        }
        return (band / 3).toFloat()
    }

    fun spell(slots: List<MinutelyPrecipitation>): RainSpell? {
        val start = slots.indexOfFirst { it.mm >= RAIN_THRESHOLD_MM }
        if (start < 0) return null
        val end = (start until slots.size).firstOrNull { slots[it].mm < RAIN_THRESHOLD_MM }
        val wet = slots.subList(start, end ?: slots.size).map { intensity(it.mm) }
        return RainSpell(start, end, wet.min(), wet.max())
    }

    fun message(context: Context, slots: List<MinutelyPrecipitation>, now: Long): String? {
        if (slots.isEmpty()) return null
        fun minutesUntil(slot: MinutelyPrecipitation) = max(0L, (slot.timeMillis - now) / 60_000L).toInt()
        val rainingNow = slots.first().mm >= RAIN_THRESHOLD_MM
        return if (rainingNow) {
            val stop = slots.firstOrNull { it.mm < RAIN_THRESHOLD_MM }
            if (stop == null) context.getString(R.string.nowcast_rain_continuing) else context.getString(R.string.nowcast_rain_stopping, max(5, minutesUntil(stop))).localized()
        } else {
            slots.firstOrNull { it.mm >= RAIN_THRESHOLD_MM }?.let { context.getString(R.string.nowcast_rain_starting, max(5, minutesUntil(it))).localized() }
        }
    }
}
