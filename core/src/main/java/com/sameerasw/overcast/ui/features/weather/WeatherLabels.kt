package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.RainIntensity
import com.sameerasw.overcast.weather.RainSpell
import com.sameerasw.overcast.weather.aqi.AqiCategory
import com.sameerasw.overcast.weather.aqi.PollenLevel
import com.sameerasw.overcast.weather.aqi.PollenType
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.MinutelyPrecipitation
import kotlin.math.roundToInt

private const val STOPPING_SOON_MS = 60 * 60_000L

internal fun uvLevelRes(uv: Double): Int = when {
    uv < 3 -> R.string.uv_level_low
    uv < 6 -> R.string.uv_level_moderate
    uv < 8 -> R.string.uv_level_high
    uv < 11 -> R.string.uv_level_very_high
    else -> R.string.uv_level_extreme
}

internal fun uvText(context: Context, uv: Double): String = "${uv.roundToInt()} · ${context.getString(uvLevelRes(uv))}".localized()

internal fun compass(degrees: Double, context: Context? = null): String {
    val points = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = (((degrees % 360 + 360) % 360) / 45.0).roundToInt() % 8
    val resources = listOf(R.string.compass_n, R.string.compass_ne, R.string.compass_e, R.string.compass_se, R.string.compass_s, R.string.compass_sw, R.string.compass_w, R.string.compass_nw)
    return context?.getString(resources[index]) ?: points[index]
}

internal fun pollenName(type: PollenType): Int = when (type) {
    PollenType.ALDER -> R.string.pollen_alder
    PollenType.BIRCH -> R.string.pollen_birch
    PollenType.GRASS -> R.string.pollen_grass
    PollenType.MUGWORT -> R.string.pollen_mugwort
    PollenType.OLIVE -> R.string.pollen_olive
    PollenType.RAGWEED -> R.string.pollen_ragweed
}

internal fun pollenLabel(level: PollenLevel): Int = when (level) {
    PollenLevel.NONE -> R.string.pollen_concentration_none
    PollenLevel.LOW -> R.string.pollen_concentration_low
    PollenLevel.MODERATE -> R.string.pollen_concentration_moderate
    PollenLevel.HIGH -> R.string.pollen_concentration_high
    PollenLevel.VERY_HIGH -> R.string.pollen_concentration_very_high
}

internal fun aqiColor(category: AqiCategory, light: Boolean): Color = when (category) {
    AqiCategory.GOOD -> if (light) Color(0xFF137333) else Color(0xFF7ED491)
    AqiCategory.MODERATE -> if (light) Color(0xFF8A5A00) else Color(0xFFFFD166)
    AqiCategory.SENSITIVE -> if (light) Color(0xFFB34700) else Color(0xFFFF9E5E)
    AqiCategory.UNHEALTHY -> if (light) Color(0xFFB3261E) else Color(0xFFFF6B6B)
    AqiCategory.VERY_UNHEALTHY -> if (light) Color(0xFF7B1FA2) else Color(0xFFC77DFF)
    AqiCategory.HAZARDOUS -> if (light) Color(0xFF8C1D40) else Color(0xFFD9466A)
    AqiCategory.UNKNOWN -> if (light) Color(0xFF5F6368) else Color.White
}

internal fun rainTitle(spell: RainSpell, slots: List<MinutelyPrecipitation>, now: Long): Int = when {
    spell.start > 0 -> R.string.nowcast_title_starting
    spell.end != null && slots[spell.end].timeMillis - now <= STOPPING_SOON_MS -> R.string.nowcast_title_stopping
    else -> R.string.nowcast_title_raining
}

internal fun rainDescription(context: Context, spell: RainSpell, slots: List<MinutelyPrecipitation>, time: (Long) -> String): String {
    fun label(intensity: RainIntensity) = context.getString(
        when (intensity) {
            RainIntensity.LIGHT -> R.string.nowcast_light
            RainIntensity.MODERATE -> R.string.nowcast_moderate
            RainIntensity.HEAVY -> R.string.nowcast_heavy
        },
    )
    val amount = if (spell.lightest == spell.heaviest) {
        label(spell.heaviest)
    } else {
        context.getString(R.string.nowcast_intensity_range, label(spell.lightest), label(spell.heaviest).lowercase())
    }
    val from = time(slots[spell.start].timeMillis)
    val end = spell.end?.let { time(slots[it].timeMillis) }
    val past = time(slots.last().timeMillis + Nowcast.SLOT_MS)
    return when {
        spell.start > 0 && end != null -> context.getString(R.string.nowcast_from_until, amount, from, end)
        spell.start > 0 -> context.getString(R.string.nowcast_from_past, amount, from, past)
        end != null -> context.getString(R.string.nowcast_until, amount, end)
        else -> context.getString(R.string.nowcast_past, amount, past)
    }
}
