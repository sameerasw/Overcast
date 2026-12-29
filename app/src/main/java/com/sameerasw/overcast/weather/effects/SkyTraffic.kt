package com.sameerasw.overcast.weather.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import kotlin.math.floor
import kotlin.math.sin

private const val BIRDS_BEFORE_SUNSET = 1f
private const val BIRDS_AFTER_SUNSET = 0.3f
private const val MARGIN = 0.15f
private const val BLINK_S = 1.2f
private const val TWO_PI = 6.2831855f
private const val FLOCK_SALT = 5_101
private const val PLANE_SALT = 9_203

private val BIRD_CONDITIONS = setOf(WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY, WeatherCondition.CLOUDY)
private val PLANE_CONDITIONS = setOf(WeatherCondition.CLEAR, WeatherCondition.PARTLY_CLOUDY)
private val PLANE_RED = Color(0xFFFF5A4F)

private class Timetable(val first: Float, val period: Float, val flight: Float, val chance: Float, val salt: Int)

private val FLOCKS = Timetable(first = 5f, period = 50f, flight = 26f, chance = 0.85f, salt = FLOCK_SALT)
private val PLANES = Timetable(first = 25f, period = 200f, flight = 38f, chance = 0.45f, salt = PLANE_SALT)
private val TEST_FLOCKS = Timetable(first = 1f, period = 32f, flight = 26f, chance = 1f, salt = FLOCK_SALT)
private val TEST_PLANES = Timetable(first = 4f, period = 45f, flight = 38f, chance = 1f, salt = PLANE_SALT)

private class Flight(val seed: Int, val progress: Float)

// Which kinds of traffic the sky has right now. The session changes when each flight comes and how it looks.
internal data class SkyTraffic(val birds: Boolean, val planes: Boolean, val isDark: Boolean, val session: Int = 0, val simulated: Boolean = false) {
    companion object {
        val None = SkyTraffic(birds = false, planes = false, isDark = false)

        fun of(moment: NightMoment?, condition: WeatherCondition, session: Int, simulated: Boolean): SkyTraffic {
            val isDark = (moment?.darkness ?: 0f) > 0.5f
            if (simulated) return SkyTraffic(birds = true, planes = true, isDark = isDark, session = session, simulated = true)
            val isDusk = moment != null && moment.hour in moment.sunset - BIRDS_BEFORE_SUNSET..moment.sunset + BIRDS_AFTER_SUNSET
            return SkyTraffic(birds = isDusk && condition in BIRD_CONDITIONS, planes = condition in PLANE_CONDITIONS, isDark = isDark, session = session)
        }
    }
}

private fun Timetable.flightAt(t: Float, session: Int): Flight? {
    val elapsed = t - first
    if (elapsed < 0f) return null
    val cycle = floor(elapsed / period).toInt()
    val seed = salt + cycle * 131 + session * 7_907
    if (hash(seed) > chance) return null
    val age = elapsed - cycle * period - hash(seed + 1) * (period - flight)
    return if (age in 0f..flight) Flight(seed, age / flight) else null
}

private fun SkyTraffic.flock(t: Float) = if (birds) (if (simulated) TEST_FLOCKS else FLOCKS).flightAt(t, session) else null

private fun SkyTraffic.plane(t: Float) = if (planes) (if (simulated) TEST_PLANES else PLANES).flightAt(t, session) else null

internal fun SkyTraffic.isBusy(t: Float): Boolean = flock(t) != null || plane(t) != null

// The scene stands at the bottom of the area, as wide as it is.
internal fun DrawScope.drawSkyTraffic(traffic: SkyTraffic, t: Float, ink: Color, area: Size = size, fade: Float = 1f) {
    if (fade <= 0f) return
    traffic.plane(t)?.let { drawPlane(it, t, traffic.isDark, area, fade) }
    traffic.flock(t)?.let { drawFlock(it, t, ink, area, fade) }
}

private fun Flight.heading(): Float = if (hash(seed + 2) < 0.5f) 1f else -1f

private fun Flight.x(width: Float): Float {
    val across = -MARGIN + (1f + 2 * MARGIN) * progress
    return width * if (heading() > 0f) across else 1f - across
}

private fun DrawScope.drawFlock(flight: Flight, t: Float, ink: Color, area: Size, fade: Float) {
    val seed = flight.seed
    val sceneHeight = area.width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH
    val skyline = area.height - sceneHeight
    val scale = (0.8f + 0.4f * hash(seed + 3)).dp.toPx()
    val leadX = flight.x(area.width)
    val leadY = skyline - sceneHeight * (0.05f + 0.5f * hash(seed + 4)) + 4f * scale * sin(t * 0.6f)
    val heading = flight.heading()
    val birds = 4 + (hash(seed + 5) * 6).toInt()
    val wings = Path()
    for (i in 0 until birds) {
        val roll = hash(seed + 20 + i)
        val rank = (i + 1) / 2
        val side = if (i % 2 == 0) 1f else -1f
        val x = leadX - heading * (rank * 9f + 3f * roll) * scale
        val y = leadY + (side * rank * 4.5f + 2.5f * (roll - 0.5f) + 1.2f * sin(t * 1.3f + roll * TWO_PI)) * scale
        val span = (3.4f + 1f * roll) * scale
        val effort = ((sin(t * 0.7f + roll * TWO_PI) + 0.5f) * 1.2f).coerceIn(0.12f, 1f)
        val flap = effort * sin(t * (8f + 2f * roll) + roll * TWO_PI)
        val tip = y - span * (0.18f + 0.5f * flap)
        val elbow = y - span * (0.38f + 0.3f * flap)
        wings.moveTo(x - span, tip)
        wings.quadraticTo(x - span * 0.45f, elbow, x, y)
        wings.quadraticTo(x + span * 0.45f, elbow, x + span, tip)
    }
    drawPath(wings, ink.copy(alpha = 0.8f * fade), style = Stroke(width = 1.1f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawPlane(flight: Flight, t: Float, isDark: Boolean, area: Size, fade: Float) {
    val seed = flight.seed
    val heading = flight.heading()
    val at = Offset(flight.x(area.width), area.height * (0.1f + 0.18f * hash(seed + 4) - 0.05f * flight.progress))
    if (!isDark) {
        val tail = at - Offset(heading * 70.dp.toPx(), -area.height * 0.006f)
        drawLine(
            Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.4f * fade)), start = tail, end = at),
            tail,
            at,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(Color.White.copy(alpha = 0.85f * fade), at, at + Offset(heading * 5.dp.toPx(), 0f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
        return
    }
    val blink = t % BLINK_S
    drawCircle(Color.White.copy(alpha = 0.55f * fade), 0.8.dp.toPx(), at + Offset(heading * 2.5.dp.toPx(), 0f))
    if (blink < 0.16f) drawFlash(PLANE_RED, at, fade)
    if (blink in 0.6f..0.66f || blink in 0.74f..0.8f) drawFlash(Color.White, at - Offset(heading * 2.5.dp.toPx(), 0f), fade)
}

private fun DrawScope.drawFlash(color: Color, at: Offset, fade: Float) {
    drawCircle(color.copy(alpha = 0.22f * fade), 3.2.dp.toPx(), at)
    drawCircle(color.copy(alpha = 0.95f * fade), 1.1.dp.toPx(), at)
}
