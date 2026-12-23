package com.sameerasw.overcast.ui.features.weather

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.weather.effects.FPS_CALM
import com.sameerasw.overcast.weather.effects.FPS_MAX
import com.sameerasw.overcast.weather.effects.ambientTicks
import com.sameerasw.overcast.weather.sky.SkyWeather
import com.sameerasw.overcast.weather.sky.StarCatalog
import kotlin.math.pow
import kotlin.math.sin

private const val BRIGHT_MAGNITUDE = 1.8f
private const val FAINTEST_MAGNITUDE = 5.5f
private const val STAR_BANDS = 6
private const val STAR_TONES = 3
private const val STAR_HORIZON = 0.02f
private const val NEAR_PLANE = 0.15f
private const val WETTING_RATE = 1.4f
private const val DRYING_RATE = 0.6f
private val STAR_COLORS = listOf(Color(0xFFCBD9FF), Color(0xFFFFFFFF), Color(0xFFFFD6A8))

private val NIGHT_ZENITH = Color(0xFF000003)
private val NIGHT_HORIZON = Color(0xFF0B1430)
private val NIGHT_GROUND = Color(0xFF2B1D10)
private val DAY_ZENITH = Color(0xFF1C559C)
private val DAY_HORIZON = Color(0xFF6FA3D2)
private val DAY_GROUND = Color(0xFF4A3B28)
private val DUSK = Color(0xFFE8804A)
private val NIGHT_OVERCAST = Color(0xFF10141C)
private val DAY_OVERCAST = Color(0xFF7D8894)
private val NIGHT_CLOUD_LIT = Color(0xFF4A5468)
private val NIGHT_CLOUD_SHADE = Color(0xFF171C28)
private val DAY_CLOUD_LIT = Color(0xFFFFFFFF)
private val DAY_CLOUD_SHADE = Color(0xFF8C98A8)
private val STORM_CLOUD = Color(0xFF2A303A)

internal fun smoothStep(from: Float, to: Float, value: Float): Float {
    val x = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Colours of the sky for a sun height in degrees and how much cloud hides it. */
internal class SkyTones(sunAltitude: Float, cover: Float, gloom: Float) {
    private val day = smoothStep(-8f, 8f, sunAltitude)
    private val overcast = lerp(lerp(NIGHT_OVERCAST, DAY_OVERCAST, day), Color.Black, 0.5f * gloom)
    val zenith = lerp(lerp(NIGHT_ZENITH, DAY_ZENITH, day), overcast, 0.8f * cover)
    val horizon = lerp(lerp(NIGHT_HORIZON, DAY_HORIZON, day), overcast, 0.8f * cover)
    val ground = lerp(NIGHT_GROUND, DAY_GROUND, day)
    val dusk = DUSK
    val duskStrength = smoothStep(-14f, -2f, sunAltitude) * (1f - smoothStep(0f, 12f, sunAltitude)) * (1f - 0.8f * cover)
    val starlight = 1f - smoothStep(-14f, -4f, sunAltitude)
    val moonShade = 0.8f - 0.65f * day
    val cloudLit = lerp(lerp(lerp(NIGHT_CLOUD_LIT, DAY_CLOUD_LIT, day), DUSK, 0.45f * duskStrength), STORM_CLOUD, 0.7f * gloom * (0.4f + 0.6f * day))
    val cloudShade = lerp(lerp(NIGHT_CLOUD_SHADE, DAY_CLOUD_SHADE, day), STORM_CLOUD, 0.8f * gloom * day)
}

internal class SkyClock {
    var time by mutableFloatStateOf(0f)
    var wet by mutableFloatStateOf(0f)
    var driftEast = 0f
    var driftNorth = 0f
}

@Composable
internal fun rememberSkyClock(weather: SkyWeather, exposure: () -> Float): SkyClock {
    val clock = remember { SkyClock() }
    val current by rememberUpdatedState(weather)
    val currentExposure by rememberUpdatedState(exposure)
    val still = CompatibilityMode.stillEffects
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        ambientTicks({ if (current.rain > 0f || clock.wet > 0f) FPS_MAX else FPS_CALM }, clock.time) { now, dt, _ ->
            clock.driftEast += current.driftEast * dt
            clock.driftNorth += current.driftNorth * dt
            // The screen gets wet quickly and dries slowly.
            val target = current.rain * currentExposure()
            val rate = if (target > clock.wet) WETTING_RATE else DRYING_RATE
            val wet = clock.wet + (target - clock.wet) * (rate * dt).coerceAtMost(1f)
            clock.wet = if (target == 0f && wet < 0.01f) 0f else wet
            clock.time = now
        }
    }
    return clock
}

// Faint stars are drawn in batches that share a size and colour, bright ones singly so they can twinkle.
internal class StarField(private val catalog: StarCatalog) {
    private val bright = catalog.magnitude.count { it < BRIGHT_MAGNITUDE }
    private val batchOf = IntArray(catalog.size) { band(catalog.magnitude[it]) * STAR_TONES + tone(catalog.colorIndex[it]) }
    private val points = Array(STAR_BANDS * STAR_TONES) { batch -> FloatArray(2 * batchOf.count { it == batch }) }
    private val counts = IntArray(points.size)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    fun draw(scope: DrawScope, matrix: FloatArray, turn: FloatArray, focal: Float, fade: Float, time: Float) = with(scope) {
        if (fade <= 0.01f) return@with
        counts.fill(0)
        fun row(axis: Int, column: Int) = matrix[axis] * turn[column] + matrix[axis + 3] * turn[column + 3] + matrix[axis + 6] * turn[column + 6]
        val across = FloatArray(3) { row(0, it) }
        val upward = FloatArray(3) { row(1, it) }
        val behind = FloatArray(3) { row(2, it) }
        val margin = 8.dp.toPx()
        for (i in 0 until catalog.size) {
            val x = catalog.x[i]
            val y = catalog.y[i]
            val z = catalog.z[i]
            val altitude = turn[6] * x + turn[7] * y + turn[8] * z
            if (altitude < STAR_HORIZON) continue
            val forward = -(behind[0] * x + behind[1] * y + behind[2] * z)
            if (forward < NEAR_PLANE) continue
            val px = center.x + focal * (across[0] * x + across[1] * y + across[2] * z) / forward
            val py = center.y - focal * (upward[0] * x + upward[1] * y + upward[2] * z) / forward
            if (px < -margin || py < -margin || px > size.width + margin || py > size.height + margin) continue
            if (i < bright) {
                val twinkle = 0.85f + 0.15f * sin(time * (2f + i % 5 * 0.7f) + i * 1.7f)
                val color = STAR_COLORS[tone(catalog.colorIndex[i])]
                val radius = radius(catalog.magnitude[i]).dp.toPx()
                drawCircle(color, radius * 3f, Offset(px, py), alpha = 0.14f * fade * twinkle)
                drawCircle(color, radius, Offset(px, py), alpha = fade * twinkle)
            } else {
                val batch = batchOf[i]
                val at = counts[batch]
                points[batch][at] = px
                points[batch][at + 1] = py
                counts[batch] = at + 2
            }
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (batch in points.indices) {
            if (counts[batch] == 0) continue
            val magnitude = BRIGHT_MAGNITUDE + (batch / STAR_TONES + 0.5f) * (FAINTEST_MAGNITUDE - BRIGHT_MAGNITUDE) / STAR_BANDS
            paint.strokeWidth = 2f * radius(magnitude).dp.toPx()
            paint.color = STAR_COLORS[batch % STAR_TONES].copy(alpha = fade * (1.2f - 0.14f * magnitude).coerceIn(0f, 1f)).toArgb()
            canvas.drawPoints(points[batch], 0, counts[batch], paint)
        }
    }

    private fun radius(magnitude: Float): Float = 2.6f * 10f.pow(-0.09f * (magnitude + 1.5f))

    private fun band(magnitude: Float): Int =
        ((magnitude - BRIGHT_MAGNITUDE) / (FAINTEST_MAGNITUDE - BRIGHT_MAGNITUDE) * STAR_BANDS).toInt().coerceIn(0, STAR_BANDS - 1)

    private fun tone(colorIndex: Float): Int = when {
        colorIndex < 0.1f -> 0
        colorIndex < 0.9f -> 1
        else -> 2
    }
}

internal class FigurePainter(private val catalog: StarCatalog) {
    private var lines = FloatArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    // Reveal grows every line from its first star to its second.
    fun draw(scope: DrawScope, matrix: FloatArray, turn: FloatArray, focal: Float, segments: IntArray, color: Color, widthDp: Float, starDp: Float, reveal: Float) = with(scope) {
        if (lines.size < segments.size * 2) lines = FloatArray(segments.size * 2)
        var used = 0
        for (i in segments.indices step 2) {
            val from = place(segments[i], matrix, turn, focal) ?: continue
            val to = place(segments[i + 1], matrix, turn, focal) ?: continue
            lines[used] = from.x
            lines[used + 1] = from.y
            lines[used + 2] = from.x + (to.x - from.x) * reveal
            lines[used + 3] = from.y + (to.y - from.y) * reveal
            used += 4
        }
        if (used == 0) return@with
        val canvas = drawContext.canvas.nativeCanvas
        paint.color = color.toArgb()
        paint.strokeWidth = widthDp.dp.toPx()
        canvas.drawLines(lines, 0, used, paint)
        if (starDp > 0f) {
            paint.strokeWidth = starDp.dp.toPx()
            canvas.drawPoints(lines, 0, used, paint)
        }
    }

    private fun DrawScope.place(star: Int, matrix: FloatArray, turn: FloatArray, focal: Float): Offset? {
        val x = catalog.x[star]
        val y = catalog.y[star]
        val z = catalog.z[star]
        val up = turn[6] * x + turn[7] * y + turn[8] * z
        if (up < STAR_HORIZON) return null
        val east = turn[0] * x + turn[1] * y + turn[2] * z
        val north = turn[3] * x + turn[4] * y + turn[5] * z
        val forward = -(matrix[2] * east + matrix[5] * north + matrix[8] * up)
        if (forward < NEAR_PLANE) return null
        return Offset(
            center.x + focal * (matrix[0] * east + matrix[3] * north + matrix[6] * up) / forward,
            center.y - focal * (matrix[1] * east + matrix[4] * north + matrix[7] * up) / forward,
        )
    }
}

internal class CloudLight(val direction: FloatArray, val color: Color, val strength: Float)

@Composable
internal fun rememberCloudLayer(): CloudLayer? = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { CloudLayerApi33() }.getOrNull() else null
}

internal interface CloudLayer {
    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, tones: SkyTones, cover: Float, fog: Float, driftEast: Float, driftNorth: Float, light: CloudLight)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class CloudLayerApi33 : CloudLayer {
    private val shader = RuntimeShader(CLOUD_SOURCE)
    private val paint = Paint()

    override fun draw(
        scope: DrawScope,
        matrix: FloatArray,
        focal: Float,
        tones: SkyTones,
        cover: Float,
        fog: Float,
        driftEast: Float,
        driftNorth: Float,
        light: CloudLight,
    ) = with(scope) {
        if (cover <= 0.02f && fog <= 0.01f) return@with
        shader.setFloatUniform("resolution", size.width, size.height)
        shader.setFloatUniform("focal", focal)
        shader.setFloatUniform("east", matrix[0], matrix[1], -matrix[2])
        shader.setFloatUniform("north", matrix[3], matrix[4], -matrix[5])
        shader.setFloatUniform("up", matrix[6], matrix[7], -matrix[8])
        shader.setFloatUniform("drift", driftEast, driftNorth)
        shader.setFloatUniform("cover", cover)
        shader.setFloatUniform("fog", fog)
        shader.setFloatUniform("lit", tones.cloudLit.red, tones.cloudLit.green, tones.cloudLit.blue)
        shader.setFloatUniform("shade", tones.cloudShade.red, tones.cloudShade.green, tones.cloudShade.blue)
        shader.setFloatUniform("light", light.direction[0], light.direction[1], light.direction[2])
        shader.setFloatUniform("glow", light.color.red * light.strength, light.color.green * light.strength, light.color.blue * light.strength)
        paint.shader = shader
        drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
    }
}

// Clouds sit on a flat layer overhead, so they shrink towards the horizon as real ones do.
private const val CLOUD_SOURCE = """
uniform float2 resolution;
uniform float focal;
uniform float3 east;
uniform float3 north;
uniform float3 up;
uniform float2 drift;
uniform float cover;
uniform float fog;
uniform float3 lit;
uniform float3 shade;
uniform float3 light;
uniform float3 glow;

float hash12(float2 p) {
    float3 p3 = fract(float3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash12(i), hash12(i + float2(1.0, 0.0)), u.x),
        mix(hash12(i + float2(0.0, 1.0)), hash12(i + float2(1.0, 1.0)), u.x),
        u.y);
}

float2 turned(float2 p) {
    return float2(1.6 * p.x + 1.2 * p.y, -1.2 * p.x + 1.6 * p.y);
}

float billow(float2 p) {
    float sum = 0.5 * noise(p);
    p = turned(p);
    sum += 0.25 * noise(p);
    p = turned(p);
    sum += 0.125 * noise(p);
    return sum;
}

half4 main(float2 position) {
    float3 ray = normalize(float3((position.x - 0.5 * resolution.x) / focal, (0.5 * resolution.y - position.y) / focal, 1.0));
    float3 dir = float3(dot(east, ray), dot(north, ray), dot(up, ray));
    if (dir.z <= 0.0) {
        float low = fog * 0.75 * smoothstep(-0.7, 0.0, dir.z);
        return half4(half3(mix(shade, lit, 0.4) * low), half(low));
    }
    float2 p = dir.xy / (dir.z + 0.18) * 1.7 - drift + 40.0;
    float broad = billow(p);
    float2 finer = turned(turned(turned(p)));
    float detail = 0.0625 * noise(finer) + 0.03125 * noise(turned(finer));
    float n = (broad + detail) / 0.96875;
    float edge = mix(0.74, 0.08, cover);
    float body = smoothstep(edge, edge + 0.24, n);
    float density = mix(cover * cover, body, smoothstep(0.0, 0.14, dir.z));
    float2 lean = light.xy - dir.xy;
    float ahead = billow(p + 0.22 * lean / max(length(lean), 0.001)) / 0.875;
    float bright = clamp(0.62 + 1.8 * (n - ahead) - 0.35 * smoothstep(edge + 0.1, edge + 0.6, n), 0.0, 1.0);
    float3 color = mix(shade, lit, bright);
    float near = max(dot(dir, light), 0.0);
    color += glow * (pow(near, 30.0) + 0.25 * pow(near, 6.0)) * (1.0 - 0.6 * density);
    float alpha = 0.94 * density;
    float mist = fog * mix(0.96, 0.7, dir.z);
    color = mix(color, mix(shade, lit, 0.55), mist);
    alpha = alpha + mist * (1.0 - alpha);
    return half4(half3(clamp(color, 0.0, 1.0) * alpha), half(alpha));
}
"""
