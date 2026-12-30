package com.sameerasw.overcast.weather.scene

import com.sameerasw.overcast.weather.SolarTimes
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.effects.hash
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.pow

private const val USED_SHARE = 0.8f
private const val OWL_SHARE = 0.06f
private const val EARLY_SHARE = 0.12f
private const val FIRST_BEDTIME = 21.8f
private const val DEFAULT_SUNSET = 18.5f
private const val DEFAULT_SUNRISE = 30.25f
private const val SUN_AT_HORIZON = -0.833

// Hours run from noon to noon, so 01:00 is 25. Each night has its own number, which changes the windows that light up.
internal data class NightMoment(val hour: Float, val sunset: Float, val sunrise: Float, val night: Int) {
    val darkness: Float
        get() = ((hour - sunset + 0.7f) / 0.9f).coerceIn(0f, 1f) * ((sunrise + 0.4f - hour) / 0.9f).coerceIn(0f, 1f)

    fun isLit(seed: Int): Boolean {
        if (darkness <= 0f) return false
        fun roll(n: Int) = hash(seed * 31 + n * 7919 + night * 104_729)
        if (roll(0) > USED_SHARE) return false
        val on = sunset - 0.3f + 2.5f * roll(1).pow(1.3f)
        val off = if (roll(2) < OWL_SHARE) {
            sunrise - 0.7f * roll(3)
        } else {
            maxOf(FIRST_BEDTIME + 1.5f * (roll(3) + roll(4)), on + 0.7f)
        }
        if (hour >= on && hour < off) return true
        return roll(5) < EARLY_SHARE && hour >= sunrise - 1.5f + roll(6) && hour < sunrise - 0.1f * roll(3)
    }

    companion object {
        fun of(snapshot: WeatherSnapshot, time: Long): NightMoment? {
            val zone = WeatherTime.zoneOf(snapshot)
            val sunset = snapshot.extras?.sunsetMillis
            val sunrise = snapshot.extras?.sunriseMillis
            if ((sunset == null || sunrise == null) && snapshot.isDay) return null
            return of(time, sunset, sunrise, zone)
        }

        // For places without a forecast. Their clock follows the sun, which is close enough for bedtime.
        fun at(latitude: Double, longitude: Double, time: Long): NightMoment? {
            val zone = ZoneOffset.ofTotalSeconds((longitude / 15 * 3600).toInt())
            val sunset = SolarTimes.timeAtElevation(time, latitude, longitude, SUN_AT_HORIZON, morning = false) ?: return null
            val sunrise = SolarTimes.timeAtElevation(time, latitude, longitude, SUN_AT_HORIZON, morning = true) ?: return null
            return of(time, sunset, sunrise, zone)
        }

        fun of(time: Long, sunset: Long?, sunrise: Long?, zone: ZoneId): NightMoment {
            val now = Instant.ofEpochMilli(time).atZone(zone)
            return NightMoment(
                hour = now.hours().fromNoon(),
                sunset = sunset?.let { Instant.ofEpochMilli(it).atZone(zone).hours().fromNoon() } ?: DEFAULT_SUNSET,
                sunrise = sunrise?.let { Instant.ofEpochMilli(it).atZone(zone).hours() + 24f } ?: DEFAULT_SUNRISE,
                night = now.minusHours(12).toLocalDate().toEpochDay().toInt(),
            )
        }

        private fun ZonedDateTime.hours(): Float = hour + minute / 60f + second / 3600f

        private fun Float.fromNoon(): Float = if (this < 12f) this + 24f else this
    }
}
