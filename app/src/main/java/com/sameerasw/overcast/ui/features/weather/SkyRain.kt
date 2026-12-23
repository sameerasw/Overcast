package com.sameerasw.overcast.ui.features.weather

import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.weather.effects.EffectQuality
import com.sameerasw.overcast.weather.sky.SkyWeather
import kotlin.math.abs
import kotlin.random.Random

private const val DROPS = 700
private const val REACH_M = 5f
private const val COLUMN_M = 12f
private const val BELOW_EYE_M = 3f
private const val FALL_MPS = 8f
private const val STREAK_M = 0.28f
private const val LEAN_PER_DRIFT = 18f
private const val CLOSEST_M = 0.35f
private const val RAIN_BANDS = 3
private const val LOOK_UP_START = 0.3f
private const val LOOK_UP_FULL = 0.85f

/** How directly rain hits the screen, from 0 with the phone upright to 1 facing the sky. */
internal fun lookingUp(matrix: FloatArray): Float = smoothStep(LOOK_UP_START, LOOK_UP_FULL, -matrix[8])

// Drops fall through a box around the viewer, so they run down the view ahead and spread out from the middle overhead.
internal class RainField {
    private val east = FloatArray(DROPS)
    private val north = FloatArray(DROPS)
    private val phase = FloatArray(DROPS)
    private val lines = Array(RAIN_BANDS) { FloatArray(DROPS * 4) }
    private val counts = IntArray(RAIN_BANDS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    init {
        val random = Random(41)
        repeat(DROPS) {
            east[it] = (random.nextFloat() * 2f - 1f) * REACH_M
            north[it] = (random.nextFloat() * 2f - 1f) * REACH_M
            phase[it] = random.nextFloat() * COLUMN_M
        }
    }

    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, weather: SkyWeather, rain: Float, color: Color, time: Float) = with(scope) {
        val count = (DROPS * rain).toInt()
        if (count == 0) return@with
        counts.fill(0)
        val leanEast = weather.driftEast * LEAN_PER_DRIFT
        val leanNorth = weather.driftNorth * LEAN_PER_DRIFT
        for (i in 0 until count) {
            val fallen = (phase[i] + time * FALL_MPS) % COLUMN_M
            val height = COLUMN_M - BELOW_EYE_M - fallen
            // Drifting past eye level keeps the leaning column centred on the viewer.
            val x = east[i] - leanEast * height
            val y = north[i] - leanNorth * height
            if (abs(x) < CLOSEST_M && abs(y) < CLOSEST_M) continue
            val headDepth = depth(matrix, x, y, height)
            val tailX = x - leanEast * STREAK_M
            val tailY = y - leanNorth * STREAK_M
            val tailDepth = depth(matrix, tailX, tailY, height + STREAK_M)
            if (headDepth < CLOSEST_M || tailDepth < CLOSEST_M) continue
            val band = if (headDepth < 1.5f) 0 else if (headDepth < 3.5f) 1 else 2
            val at = counts[band]
            val target = lines[band]
            target[at] = center.x + focal * (matrix[0] * x + matrix[3] * y + matrix[6] * height) / headDepth
            target[at + 1] = center.y - focal * (matrix[1] * x + matrix[4] * y + matrix[7] * height) / headDepth
            target[at + 2] = center.x + focal * (matrix[0] * tailX + matrix[3] * tailY + matrix[6] * (height + STREAK_M)) / tailDepth
            target[at + 3] = center.y - focal * (matrix[1] * tailX + matrix[4] * tailY + matrix[7] * (height + STREAK_M)) / tailDepth
            counts[band] = at + 4
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (band in 0 until RAIN_BANDS) {
            if (counts[band] == 0) continue
            paint.strokeWidth = (2.2f - 0.7f * band).dp.toPx()
            paint.color = color.copy(alpha = 0.16f + 0.08f * band).toArgb()
            canvas.drawLines(lines[band], 0, counts[band], paint)
        }
    }

    private fun depth(matrix: FloatArray, x: Float, y: Float, z: Float): Float = -(matrix[2] * x + matrix[5] * y + matrix[8] * z)
}

/** Drops landing on the screen, bending whatever is drawn beneath them. */
@Composable
internal fun Modifier.dropsOnScreen(clock: SkyClock, matrix: () -> FloatArray?, shine: () -> Color): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || CompatibilityMode.noGlass || !EffectQuality.glassEnabled) return this
    return DropsApi33.apply(this, clock, matrix, shine)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object DropsApi33 {
    @Composable
    fun apply(modifier: Modifier, clock: SkyClock, matrix: () -> FloatArray?, shine: () -> Color): Modifier {
        val shader = remember { runCatching { RuntimeShader(DROPS_SOURCE) }.getOrNull() } ?: return modifier
        return modifier.graphicsLayer {
            val wet = clock.wet
            val m = matrix()
            if (wet <= 0f || m == null) {
                renderEffect = null
                return@graphicsLayer
            }
            val light = shine()
            shader.setFloatUniform("time", clock.time)
            shader.setFloatUniform("wet", wet)
            shader.setFloatUniform("density", density)
            shader.setFloatUniform("pull", -m[6], m[7])
            shader.setFloatUniform("shine", light.red, light.green, light.blue)
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

// Three sizes of drop, each on a grid whose cells take turns being hit. A drop lands, wobbles, creeps downhill and dries up.
private const val DROPS_SOURCE = """
uniform shader content;
uniform float time;
uniform float wet;
uniform float density;
uniform float2 pull;
uniform float3 shine;

float hash13(float3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

void addDrops(float2 p, float cell, float period, float salt, inout float best, inout float2 local, inout float reach, inout float2 ripple, inout float shadow) {
    float2 grid = p / cell;
    float2 base = floor(grid);
    float2 side = float2(fract(grid.x) < 0.5 ? -1.0 : 1.0, fract(grid.y) < 0.5 ? -1.0 : 1.0);
    for (int i = 0; i < 4; i++) {
        float2 id = base + float2((i == 1 || i == 3) ? side.x : 0.0, i >= 2 ? side.y : 0.0);
        float beat = time / period + hash13(float3(id, salt));
        float turn = mod(floor(beat), 97.0);
        float age = fract(beat);
        float chance = hash13(float3(id, salt + turn + 11.0));
        float present = smoothstep(chance, chance + 0.12, wet * 0.9);
        if (present <= 0.0) continue;
        float size = hash13(float3(id, salt + turn + 23.0));
        float2 spot = float2(hash13(float3(id, salt + turn + 37.0)), hash13(float3(id, salt + turn + 53.0)));
        float landed = smoothstep(0.0, 0.03, age);
        float bounce = 1.0 + 0.35 * exp(-age * 38.0) * cos(age * 130.0);
        float r = cell * (0.1 + 0.15 * size * size) * landed * bounce * present * (1.0 - smoothstep(0.6, 1.0, age));
        float2 centre = (id + 0.25 + 0.5 * spot) * cell + pull * cell * 0.45 * age * age * (0.4 + size);
        float2 d = p - centre;
        float len = length(d);

        float wave = age / 0.09;
        if (wave < 1.0) {
            float edge = cell * (0.12 + 0.4 * wave);
            float band = (len - edge) / (cell * 0.05);
            ripple += d / max(len, 0.001) * exp(-band * band) * (1.0 - wave) * present * cell * 0.06;
        }
        if (r < 0.5) continue;
        float angle = atan(d.y, d.x);
        float shape = r * (1.0 + 0.07 * sin(angle * 2.0 + size * 40.0) + 0.05 * sin(angle * 3.0 + spot.x * 40.0));
        float q = len / shape;
        if (q < 1.0 && 1.0 - q > best) {
            best = 1.0 - q;
            local = d / shape;
            reach = shape;
        }
        float under = length(d - float2(0.0, 0.12) * r) / shape;
        shadow = max(shadow, (1.0 - smoothstep(0.85, 1.3, under)) * present);
    }
}

half4 main(float2 p) {
    float best = 0.0;
    float2 local = float2(0.0);
    float reach = 1.0;
    float2 ripple = float2(0.0);
    float shadow = 0.0;
    addDrops(p, 150.0 * density, 5.5, 1.0, best, local, reach, ripple, shadow);
    addDrops(p + 47.0 * density, 84.0 * density, 4.0, 131.0, best, local, reach, ripple, shadow);
    addDrops(p + 19.0 * density, 34.0 * density, 6.5, 263.0, best, local, reach, ripple, shadow);

    float stir = length(ripple) / (3.0 * density);
    if (best <= 0.0) {
        half4 dry = content.eval(p + ripple);
        dry.rgb = dry.rgb * (1.0 - 0.3 * shadow) + shine * min(stir, 1.0) * 0.08 * dry.a;
        return dry;
    }
    float q2 = dot(local, local);
    float dome = sqrt(max(1.0 - q2, 0.0));
    // A drop is a strong little lens: its middle magnifies and its rim shows the view upside down.
    float2 bend = -local * reach * (0.5 + 2.2 * q2);
    half4 seen = content.eval(p + bend);
    float rim = smoothstep(0.55, 1.0, q2);
    float3 color = seen.rgb * (1.12 - 0.5 * rim);
    float3 normal = float3(local, dome);
    float glint = pow(max(dot(normal, normalize(float3(-0.45, -0.6, 0.66))), 0.0), 60.0);
    float bounceLight = smoothstep(0.35, 0.95, q2) * max(dot(local, float2(0.5, 0.75)), 0.0);
    color += shine * (0.9 * glint + 0.32 * bounceLight + 0.04);
    float cover = smoothstep(0.0, min(1.5 / reach, 0.5), best);
    half4 around = content.eval(p);
    return half4(mix(around.rgb * (1.0 - 0.3 * shadow), clamp(color, 0.0, 1.0) * seen.a, cover), mix(around.a, seen.a, cover));
}
"""
