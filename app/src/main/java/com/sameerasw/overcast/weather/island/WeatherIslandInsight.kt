package com.sameerasw.overcast.weather.island

import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconSet
import com.sameerasw.overcast.weather.WeatherDetailSlot
import android.content.Context
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.Nowcast
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.moonPhaseAt
import com.sameerasw.overcast.weather.sky.SkyEventKind
import com.sameerasw.overcast.weather.sky.SkyEvents
import kotlin.math.max
import kotlin.math.roundToInt

class IslandInsight(val icon: WeatherIconArt, val title: String, val detail: String, val short: String)

object WeatherIslandInsights {
    private const val HOUR_MS = 60 * 60_000L
    private const val RAIN_LOOK_AHEAD_MS = 2 * HOUR_MS
    private const val SUN_LOOK_AHEAD_MS = HOUR_MS
    private const val SKY_LOOK_AHEAD_MS = 24 * HOUR_MS
    private const val LIKELY_RAIN_PERCENT = 60
    private const val HIGH_UV = 6.0
    private const val STRONG_GUST_KPH = 50.0
    private const val FULL_MOON_LIT = 0.97

    private val NOTABLE_SKY = setOf(SkyEventKind.SOLAR_ECLIPSE, SkyEventKind.LUNAR_ECLIPSE, SkyEventKind.METEOR_SHOWER, SkyEventKind.AURORA)

    fun pick(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, units: WeatherUnits, latitude: Double?, now: Long): IslandInsight? =
        alert(context, style, snapshot)
            ?: rain(context, style, snapshot, now)
            ?: sky(context, style, snapshot, latitude, now)
            ?: sun(context, style, snapshot, now)
            ?: uv(context, style, snapshot, now)
            ?: wind(context, style, snapshot, units)
            ?: moon(context, style, snapshot, now)

    private fun alert(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot): IslandInsight? {
        val alert = snapshot.activeAlerts().maxByOrNull { it.severity.ordinal } ?: return null
        val until = AlertTiming.label(context, alert)
        return IslandInsight(WeatherIconArt.Resource(R.drawable.rounded_warning_24, style.tintable), alert.event, until ?: alert.headline, alert.event)
    }

    private fun rain(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, now: Long): IslandInsight? {
        fun insight(title: String) = IslandInsight(style.art(WeatherDetailSlot.RAIN_CHANCE), title, localizedConditionText(context, snapshot), title)
        fun minutes(until: Long) = max(5L, (until - now) / 60_000L).toInt()
        val slots = snapshot.extras?.minutely.orEmpty().filter { it.timeMillis + Nowcast.SLOT_MS > now }
        if (slots.isNotEmpty()) {
            val spell = Nowcast.spell(slots) ?: return null
            if (spell.start == 0) {
                val end = spell.end?.let { slots[it].timeMillis }
                return insight(
                    if (end != null) context.getString(R.string.nowcast_rain_stopping, minutes(end)).localized()
                    else context.getString(R.string.nowcast_title_raining),
                )
            }
            val start = slots[spell.start].timeMillis
            return if (start - now <= RAIN_LOOK_AHEAD_MS) insight(context.getString(R.string.nowcast_rain_starting, minutes(start)).localized()) else null
        }
        val wet = snapshot.upcomingHours(now).firstOrNull { it.chanceOfRain >= LIKELY_RAIN_PERCENT } ?: return null
        if (wet.timeMillis - now > RAIN_LOOK_AHEAD_MS) return null
        val time = WeatherIslandPayload.formatTime(context, max(wet.timeMillis, now))
        val title = context.getString(R.string.nowcast_title_starting)
        return IslandInsight(style.art(WeatherDetailSlot.RAIN_CHANCE), title, "$time · ${wet.chanceOfRain}%".localized(), time)
    }

    private fun sky(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, latitude: Double?, now: Long): IslandInsight? {
        val event = SkyEvents.upcoming(context, snapshot, latitude, emptyList(), now)
            .firstOrNull { it.kind in NOTABLE_SKY && it.timeMillis - now in -HOUR_MS..SKY_LOOK_AHEAD_MS } ?: return null
        val title = event.name?.let { context.getString(event.titleRes, it) } ?: context.getString(event.titleRes)
        return IslandInsight(style.art(WeatherCondition.CLEAR, false), title, WeatherIslandPayload.formatTime(context, event.timeMillis), title)
    }

    private fun sun(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, now: Long): IslandInsight? {
        val events = listOfNotNull(
            snapshot.extras?.sunriseMillis?.let { R.string.weather_detail_sunrise to it },
            snapshot.extras?.sunsetMillis?.let { R.string.weather_detail_sunset to it },
        )
        val (label, at) = events.firstOrNull { it.second - now in 0..SUN_LOOK_AHEAD_MS } ?: return null
        val time = WeatherIslandPayload.formatTime(context, at)
        return IslandInsight(style.art(WeatherDetailSlot.UV), context.getString(label), time, time)
    }

    private fun uv(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, now: Long): IslandInsight? {
        if (!snapshot.isDay) return null
        val uv = snapshot.upcomingHours(now).firstOrNull()?.uvIndex ?: snapshot.extras?.uvIndex ?: return null
        if (uv < HIGH_UV) return null
        val label = context.getString(R.string.weather_detail_uv)
        val value = uv.roundToInt().toString()
        return IslandInsight(style.art(WeatherDetailSlot.UV), label, value, "$label $value")
    }

    private fun wind(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, units: WeatherUnits): IslandInsight? {
        val gust = snapshot.extras?.windGustKph ?: return null
        if (gust < STRONG_GUST_KPH) return null
        val value = WeatherFormat.wind(gust, units.wind, context)
        return IslandInsight(style.art(WeatherDetailSlot.WIND), context.getString(R.string.weather_detail_gusts), value, value)
    }

    private fun moon(context: Context, style: WeatherIconSet, snapshot: WeatherSnapshot, now: Long): IslandInsight? {
        if (snapshot.isDay) return null
        val phase = snapshot.moonPhaseAt(now)
        val name = context.getString(MoonPhase.nameRes(phase))
        val percent = "${MoonPhase.illuminationPercent(phase)}%".localized()
        val short = if (MoonPhase.illumination(phase) >= FULL_MOON_LIT) name else percent
        return IslandInsight(style.art(WeatherCondition.CLEAR, false), name, percent, short)
    }
}
