package com.sameerasw.overcast.ui.features.weather

import com.sameerasw.overcast.weather.WeatherTime
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.util.Calendar

private const val CARD_SKY_TINT = 0.35f
private const val CARD_ACCENT_TINT = 0.1f
private const val CARD_LIFT = 0.07f

private val LIGHT_BASE = Color(0xFFF7F9FC)
private val LIGHT_SHADE = Color(0xFFE6EBF3)
private val LIGHT_ON_BASE = Color(0xFF14181F)

internal fun tintedSurface(base: Color, sky: Color, accent: Color, lift: Float, light: Boolean = false): Color {
    val neutral = if (light) {
        lerp(LIGHT_SHADE, Color.White, (lift * 8f).coerceIn(0f, 1f))
    } else {
        Color.White.copy(alpha = lift).compositeOver(lerp(base, sky, CARD_SKY_TINT))
    }
    return accent.copy(alpha = CARD_ACCENT_TINT).compositeOver(neutral)
}

class WeatherPalette(
    val glow: Color,
    val glowSecondary: Color,
    val accent: Color,
    val isLight: Boolean = false,
    val base: Color = if (isLight) LIGHT_BASE else Color.Black,
    val card: Color = tintedSurface(base, glowSecondary, accent, CARD_LIFT, isLight),
    val onBase: Color = if (isLight) LIGHT_ON_BASE else Color.White,
    val onBaseMuted: Color = onBase.copy(alpha = 0.66f),
) {
    fun surface(lift: Float): Color = tintedSurface(base, glowSecondary, accent, lift, isLight)

    fun raised(): WeatherPalette =
        WeatherPalette(glow, glowSecondary, accent, isLight, base, Color.White.copy(alpha = if (isLight) 0.6f else 0.09f).compositeOver(card), onBase, onBaseMuted)

    private enum class Phase(val sky: Color, val skyLow: Color, val accent: Color) {
        NIGHT(Color(0xFF0B1230), Color(0xFF070B1C), Color(0xFFB8C4FF)),
        DAWN(Color(0xFF4A3470), Color(0xFF8A4B5E), Color(0xFFFFB38A)),
        DAY(Color(0xFF14609F), Color(0xFF0C3C66), Color(0xFFFFD166)),
        DUSK(Color(0xFF5B2B66), Color(0xFF9A4A3C), Color(0xFFFF9E80)),
    }

    private class Tint(val color: Color, val accent: Color, val amount: Float)

    companion object {
        val Neutral = WeatherPalette(Color(0xFF1E1E1E), Color(0xFF121212), Color.White)

        private const val TWILIGHT_MS = 50 * 60_000L

        fun from(snapshot: WeatherSnapshot?, now: Long, override: String? = null, light: Boolean = false): WeatherPalette {
            if (snapshot == null) return if (light) lit(Neutral.glow, Neutral.glowSecondary, Color(0xFF5F6B7A)) else Neutral
            val phase = when (override) {
                "dawn" -> Phase.DAWN
                "day" -> Phase.DAY
                "dusk" -> Phase.DUSK
                "evening", "night" -> Phase.NIGHT
                else -> phaseFor(snapshot, now)
            }
            return of(phase, snapshot.condition, light)
        }

        fun from(condition: WeatherCondition, isDay: Boolean, light: Boolean = false): WeatherPalette =
            of(if (isDay) Phase.DAY else Phase.NIGHT, condition, light)

        private fun of(phase: Phase, condition: WeatherCondition, light: Boolean): WeatherPalette {
            val tint = tintFor(condition)
            val glow = lerp(phase.sky, tint.color, tint.amount)
            val secondary = lerp(phase.skyLow, lerp(tint.color, Color.Black, 0.45f), tint.amount)
            val accent = lerp(phase.accent, tint.accent, tint.amount * 0.7f)
            return if (light) lit(glow, secondary, accent) else WeatherPalette(glow, secondary, accent)
        }

        private fun lit(glow: Color, secondary: Color, accent: Color): WeatherPalette =
            WeatherPalette(lerp(glow, Color.White, 0.55f), lerp(secondary, Color.White, 0.75f), lerp(accent, Color.Black, 0.5f), isLight = true)

        private fun phaseFor(snapshot: WeatherSnapshot, now: Long): Phase {
            val rise = snapshot.extras?.sunriseMillis
            val set = snapshot.extras?.sunsetMillis
            if (rise != null && set != null) {
                val day = 24 * 60 * 60_000L
                val shift = Math.floorDiv(now - rise, day) * day
                val r = rise + shift
                val s = set + shift
                return when {
                    now in (r - TWILIGHT_MS)..(r + TWILIGHT_MS) -> Phase.DAWN
                    now in (s - TWILIGHT_MS)..(s + TWILIGHT_MS) -> Phase.DUSK
                    now in r..s -> Phase.DAY
                    else -> Phase.NIGHT
                }
            }
            val hour = WeatherTime.calendar(now, WeatherTime.zoneOf(snapshot)).get(Calendar.HOUR_OF_DAY)
            return when {
                !snapshot.isDay -> Phase.NIGHT
                hour in 5..7 -> Phase.DAWN
                hour in 17..19 -> Phase.DUSK
                else -> Phase.DAY
            }
        }

        private fun tintFor(condition: WeatherCondition): Tint = when (condition) {
            WeatherCondition.CLEAR -> Tint(Color(0xFF14609F), Color(0xFFFFD166), 0f)
            WeatherCondition.PARTLY_CLOUDY -> Tint(Color(0xFF3B5A75), Color(0xFFFFE0A0), 0.25f)
            WeatherCondition.CLOUDY -> Tint(Color(0xFF3A434D), Color(0xFFB0BEC5), 0.6f)
            WeatherCondition.FOG -> Tint(Color(0xFF424A50), Color(0xFFCFD8DC), 0.7f)
            WeatherCondition.DRIZZLE -> Tint(Color(0xFF22384A), Color(0xFF7CC4FF), 0.55f)
            WeatherCondition.RAIN -> Tint(Color(0xFF1C3145), Color(0xFF6EC1FF), 0.65f)
            WeatherCondition.HEAVY_RAIN -> Tint(Color(0xFF142234), Color(0xFF4FA3E3), 0.75f)
            WeatherCondition.SLEET -> Tint(Color(0xFF2B3A4A), Color(0xFFBBD9F2), 0.65f)
            WeatherCondition.SNOW -> Tint(Color(0xFF3A4C60), Color(0xFFDCEBFF), 0.6f)
            WeatherCondition.HAIL -> Tint(Color(0xFF26343F), Color(0xFFB7D4EA), 0.7f)
            WeatherCondition.THUNDERSTORM -> Tint(Color(0xFF281E45), Color(0xFFFFE066), 0.8f)
            WeatherCondition.UNKNOWN -> Tint(Color(0xFF2A2A2A), Color.White, 0.5f)
        }
    }
}

@Composable
fun animatedPalette(target: WeatherPalette): WeatherPalette {
    val glow by animateColorAsState(target.glow, tween(900), label = "weatherGlow")
    val secondary by animateColorAsState(target.glowSecondary, tween(900), label = "weatherGlowSecondary")
    val accent by animateColorAsState(target.accent, tween(900), label = "weatherAccent")
    return WeatherPalette(glow, secondary, accent, target.isLight)
}
