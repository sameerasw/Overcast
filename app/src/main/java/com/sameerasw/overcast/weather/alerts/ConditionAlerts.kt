package com.sameerasw.overcast.weather.alerts

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.aqi.AqiData
import java.time.Instant
import java.time.ZoneId

// Levels are in °C, km/h, UV index, US AQI and pollen grains per m³.
enum class ConditionKind(val key: String, @param:StringRes val titleRes: Int, @param:DrawableRes val iconRes: Int, val levels: List<Int>) {
    FROST("alert_frost", R.string.alert_frost, R.drawable.rounded_ac_unit_24, listOf(3, 0, -5, -10)),
    WIND("alert_wind", R.string.alert_wind, R.drawable.rounded_air_24, listOf(40, 60, 80, 100)),
    UV("alert_uv", R.string.alert_uv, R.drawable.rounded_sunny_24, listOf(3, 6, 8)),
    AIR("alert_air", R.string.alert_air, R.drawable.rounded_blur_on_24, listOf(51, 101, 151)),
    POLLEN("alert_pollen", R.string.pollen_title, R.drawable.rounded_local_florist_24, listOf(10, 50, 200)),
}

class ConditionHour(val timeMillis: Long, val tempC: Double? = null, val gustKph: Double? = null, val uvIndex: Double? = null)

// Where the value peaks, and the span in which it is past the chosen level.
class ConditionEvent(val kind: ConditionKind, val value: Double, val peakMillis: Long, val fromMillis: Long, val untilMillis: Long)

internal object ConditionAlerts {
    private const val HOUR_MS = 60 * 60_000L
    private const val FROST_AHEAD_MS = 14 * HOUR_MS
    private const val WIND_AHEAD_MS = 12 * HOUR_MS
    private const val REPEAT_GAP_MS = 12 * HOUR_MS

    fun find(kind: ConditionKind, level: Int, hours: List<ConditionHour>, aqi: AqiData?, now: Long, zone: ZoneId): ConditionEvent? {
        val ahead = hours.filter { it.timeMillis + HOUR_MS > now }
        return when (kind) {
            ConditionKind.FROST -> frost(level, ahead.filter { it.timeMillis < now + FROST_AHEAD_MS })
            ConditionKind.WIND -> peak(kind, level, ahead.filter { it.timeMillis < now + WIND_AHEAD_MS }.map { it.timeMillis to it.gustKph })
            ConditionKind.UV -> peak(kind, level, ahead.filter { day(it.timeMillis, zone) == day(now, zone) }.map { it.timeMillis to it.uvIndex })
            ConditionKind.AIR -> aqi?.let { air ->
                peak(kind, level, listOf(now to air.aqi?.toDouble()) + air.forecast.filter { it.timeMillis > now }.map { it.timeMillis to it.aqi.toDouble() })
            }
            ConditionKind.POLLEN -> aqi?.pollen?.values?.maxOrNull()?.let { peak(kind, level, listOf(now to it)) }
        }
    }

    // One alert per kind and day. A frosty night counts as a single day, though its coldest hour may fall on either side of midnight.
    fun dayKey(event: ConditionEvent, level: Int, place: String, zone: ZoneId): String {
        val at = if (event.kind == ConditionKind.FROST) event.peakMillis - 12 * HOUR_MS else event.peakMillis
        return "$place|${event.kind.name}|$level|${day(at, zone)}"
    }

    // The peak can move across midnight from one forecast to the next, so a recent alert counts whichever day it was for.
    fun alreadySent(key: String, sent: Map<String, Long>, now: Long): Boolean {
        val subject = key.substringBeforeLast('|')
        return key in sent || sent.any { (other, at) -> other.substringBeforeLast('|') == subject && now - at < REPEAT_GAP_MS }
    }

    // Only a coming drop is news; when it is already that cold there is nothing left to cover up.
    private fun frost(level: Int, hours: List<ConditionHour>): ConditionEvent? {
        val now = hours.firstOrNull()?.tempC ?: return null
        if (now <= level) return null
        val cold = hours.drop(1).filter { it.tempC != null && it.tempC <= level }
        val coldest = cold.minByOrNull { it.tempC!! } ?: return null
        return ConditionEvent(ConditionKind.FROST, coldest.tempC!!, coldest.timeMillis, cold.first().timeMillis, cold.last().timeMillis + HOUR_MS)
    }

    private fun peak(kind: ConditionKind, level: Int, values: List<Pair<Long, Double?>>): ConditionEvent? {
        val over = values.mapNotNull { (time, value) -> value?.takeIf { it >= level }?.let { time to it } }
        val (time, value) = over.maxByOrNull { it.second } ?: return null
        return ConditionEvent(kind, value, time, over.first().first, over.last().first + HOUR_MS)
    }

    private fun day(millis: Long, zone: ZoneId): Long = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toEpochDay()
}
