package com.sameerasw.overcast.ui.features.weather

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.weather.sky.SkyWeather
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val FLAKES = 2400
private const val FLAKE_REACH_M = 4f
private const val FLAKE_COLUMN_M = 8f
private const val FLAKE_BELOW_EYE_M = 3f
private const val FLAKE_FALL_MPS = 1.1f
private const val FLAKE_LEAN_PER_DRIFT = 40f
private const val FLAKE_SIZE_M = 0.022f
private const val FLAKE_CLOSEST_M = 0.4f
private val FLAKE_BANDS = floatArrayOf(0.8f, 1.5f, 2.6f, 4.5f)

private const val BOLT_STEPS = 16
private const val BOLT_S = 0.4f
private const val FLASH_S = 0.9f
private const val FLASH_ALPHA = 0.3f
private const val GAP_MIN_S = 4f
private const val GAP_RANGE_S = 6f
private val BOLT_LIGHT = Color(0xFFC9D4FF)

// Flakes drift through a box around the viewer, swaying as they fall.
internal class SnowField {
    private val east = FloatArray(FLAKES)
    private val north = FloatArray(FLAKES)
    private val phase = FloatArray(FLAKES)
    private val points = Array(FLAKE_BANDS.size) { FloatArray(FLAKES * 2) }
    private val counts = IntArray(FLAKE_BANDS.size)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    init {
        val random = Random(59)
        repeat(FLAKES) {
            east[it] = (random.nextFloat() * 2f - 1f) * FLAKE_REACH_M
            north[it] = (random.nextFloat() * 2f - 1f) * FLAKE_REACH_M
            phase[it] = random.nextFloat() * FLAKE_COLUMN_M
        }
    }

    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, weather: SkyWeather, snow: Float, color: Color, time: Float) = with(scope) {
        val count = (FLAKES * snow).toInt().coerceAtMost(FLAKES)
        if (count == 0) return@with
        counts.fill(0)
        val leanEast = weather.driftEast * FLAKE_LEAN_PER_DRIFT
        val leanNorth = weather.driftNorth * FLAKE_LEAN_PER_DRIFT
        for (i in 0 until count) {
            val pace = 0.75f + 0.5f * (i % 7) / 6f
            val height = FLAKE_COLUMN_M - FLAKE_BELOW_EYE_M - (phase[i] + time * FLAKE_FALL_MPS * pace) % FLAKE_COLUMN_M
            val x = east[i] - leanEast * height + 0.18f * sin(time * 1.3f + phase[i] * 5f)
            val y = north[i] - leanNorth * height + 0.18f * sin(time * 1.1f + phase[i] * 7f)
            val depth = -(matrix[2] * x + matrix[5] * y + matrix[8] * height)
            if (depth < FLAKE_CLOSEST_M) continue
            var band = 0
            while (band < FLAKE_BANDS.lastIndex && depth > FLAKE_BANDS[band] * 1.35f) band++
            val at = counts[band]
            points[band][at] = center.x + focal * (matrix[0] * x + matrix[3] * y + matrix[6] * height) / depth
            points[band][at + 1] = center.y - focal * (matrix[1] * x + matrix[4] * y + matrix[7] * height) / depth
            counts[band] = at + 2
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (band in FLAKE_BANDS.indices) {
            if (counts[band] == 0) continue
            val size = (focal * FLAKE_SIZE_M / FLAKE_BANDS[band]).coerceAtLeast(1.5.dp.toPx())
            // Near flakes are out of focus: a wide faint disc with a smaller one inside.
            val soft = if (band < 2) 0.3f + 0.2f * band else 0.8f
            paint.strokeWidth = size
            paint.color = color.copy(alpha = soft).toArgb()
            canvas.drawPoints(points[band], 0, counts[band], paint)
            if (band < 2) {
                paint.strokeWidth = size * 0.6f
                canvas.drawPoints(points[band], 0, counts[band], paint)
            }
        }
    }
}

// Strikes at random places around the horizon, each a jagged bolt with a brief double flash.
internal class LightningShow {
    private val random = Random(97)
    private var next = 2f
    private var struck = -10f
    private var bolt = emptyList<FloatArray>()
    private var branch = emptyList<FloatArray>()

    fun step(time: Float, lightning: Float) {
        if (lightning <= 0f) {
            next = maxOf(next, time + 1.5f)
            return
        }
        if (time < next) return
        struck = time
        next = time + (GAP_MIN_S + GAP_RANGE_S * random.nextFloat()) / lightning.coerceAtLeast(0.3f)
        val azimuth = random.nextDouble() * 360.0
        bolt = jagged(azimuth, 38.0 + random.nextDouble() * 22.0, 0.0, 0.0)
        val fork = bolt[BOLT_STEPS / 3]
        val forkAzimuth = Math.toDegrees(atan2(fork[0], fork[1]).toDouble())
        val forkAltitude = Math.toDegrees(asin(fork[2]).toDouble())
        branch = listOf(fork) + jagged(forkAzimuth, forkAltitude, forkAltitude * 0.4, if (random.nextBoolean()) 1.1 else -1.1).drop(1)
    }

    private fun jagged(from: Double, top: Double, bottom: Double, drift: Double): List<FloatArray> {
        var azimuth = from
        return List(BOLT_STEPS + 1) {
            azimuth += drift + (random.nextDouble() - 0.5) * 4.0
            direction(azimuth, top + (bottom - top) * it / BOLT_STEPS)
        }
    }

    fun draw(scope: DrawScope, time: Float, strength: Float, project: (FloatArray) -> Offset?) = with(scope) {
        val age = time - struck
        if (age < 0f || age > FLASH_S || strength <= 0f || bolt.isEmpty()) return@with
        val second = age - 0.16f
        val light = (exp(-age * 14f) + if (second > 0f) 0.7f * exp(-second * 7f) else 0f).coerceAtMost(1f) * strength
        drawRect(BOLT_LIGHT, alpha = FLASH_ALPHA * light)
        project(bolt[BOLT_STEPS / 3])?.let {
            val reach = size.maxDimension * 0.45f
            drawCircle(Brush.radialGradient(listOf(BOLT_LIGHT.copy(alpha = 0.55f * light), Color.Transparent), it, reach), reach, it)
        }
        if (age > BOLT_S) return@with
        val fade = (1f - age / BOLT_S) * strength
        stroke(bolt, project, 3.dp.toPx(), fade)
        stroke(branch, project, 1.6.dp.toPx(), 0.7f * fade)
    }

    private fun DrawScope.stroke(points: List<FloatArray>, project: (FloatArray) -> Offset?, width: Float, alpha: Float) {
        val path = Path()
        var started = false
        points.forEach { point ->
            val at = project(point)
            if (at == null) {
                started = false
            } else {
                if (started) path.lineTo(at.x, at.y) else path.moveTo(at.x, at.y)
                started = true
            }
        }
        drawPath(path, BOLT_LIGHT, alpha = 0.3f * alpha, style = Stroke(width * 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, Color.White, alpha = alpha, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
