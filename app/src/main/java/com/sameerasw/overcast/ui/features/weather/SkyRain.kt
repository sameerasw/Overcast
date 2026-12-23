package com.sameerasw.overcast.ui.features.weather

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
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

private const val REACH_M = 5f
private const val COLUMN_M = 12f
private const val BELOW_EYE_M = 3f
private const val LEAN_PER_DRIFT = 18f
private const val CLOSEST_M = 0.35f
private const val RAIN_BANDS = 3
private const val LOOK_UP_START = 0.3f
private const val LOOK_UP_FULL = 0.85f

/** How directly rain hits the screen, from 0 with the phone upright to 1 facing the sky. */
internal fun lookingUp(matrix: FloatArray): Float = smoothStep(LOOK_UP_START, LOOK_UP_FULL, -matrix[8])

// Drops fall through a box around the viewer, so they run down the view ahead and spread out from the middle overhead.
internal class RainField(private val drops: Int, private val fallMps: Float, private val streakM: Float, private val widthDp: Float, private val opacity: Float) {
    private val east = FloatArray(drops)
    private val north = FloatArray(drops)
    private val phase = FloatArray(drops)
    private val lines = Array(RAIN_BANDS) { FloatArray(drops * 4) }
    private val counts = IntArray(RAIN_BANDS)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    init {
        val random = Random(41)
        repeat(drops) {
            east[it] = (random.nextFloat() * 2f - 1f) * REACH_M
            north[it] = (random.nextFloat() * 2f - 1f) * REACH_M
            phase[it] = random.nextFloat() * COLUMN_M
        }
    }

    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, weather: SkyWeather, rain: Float, color: Color, time: Float) = with(scope) {
        val count = (drops * rain).toInt()
        if (count == 0) return@with
        counts.fill(0)
        val leanEast = weather.driftEast * LEAN_PER_DRIFT
        val leanNorth = weather.driftNorth * LEAN_PER_DRIFT
        for (i in 0 until count) {
            val fallen = (phase[i] + time * fallMps) % COLUMN_M
            val height = COLUMN_M - BELOW_EYE_M - fallen
            // Drifting past eye level keeps the leaning column centred on the viewer.
            val x = east[i] - leanEast * height
            val y = north[i] - leanNorth * height
            if (abs(x) < CLOSEST_M && abs(y) < CLOSEST_M) continue
            val headDepth = depth(matrix, x, y, height)
            val tailX = x - leanEast * streakM
            val tailY = y - leanNorth * streakM
            val tailDepth = depth(matrix, tailX, tailY, height + streakM)
            if (headDepth < CLOSEST_M || tailDepth < CLOSEST_M) continue
            val band = if (headDepth < 1.5f) 0 else if (headDepth < 3.5f) 1 else 2
            val at = counts[band]
            val target = lines[band]
            target[at] = center.x + focal * (matrix[0] * x + matrix[3] * y + matrix[6] * height) / headDepth
            target[at + 1] = center.y - focal * (matrix[1] * x + matrix[4] * y + matrix[7] * height) / headDepth
            target[at + 2] = center.x + focal * (matrix[0] * tailX + matrix[3] * tailY + matrix[6] * (height + streakM)) / tailDepth
            target[at + 3] = center.y - focal * (matrix[1] * tailX + matrix[4] * tailY + matrix[7] * (height + streakM)) / tailDepth
            counts[band] = at + 4
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (band in 0 until RAIN_BANDS) {
            if (counts[band] == 0) continue
            paint.strokeWidth = (widthDp * (1f - 0.32f * band)).dp.toPx()
            paint.color = color.copy(alpha = opacity * (1f + 0.5f * band)).toArgb()
            canvas.drawLines(lines[band], 0, counts[band], paint)
        }
    }

    companion object {
        fun rain() = RainField(drops = 700, fallMps = 8f, streakM = 0.28f, widthDp = 2.2f, opacity = 0.16f)
        fun hail() = RainField(drops = 700, fallMps = 11f, streakM = 0.05f, widthDp = 6f, opacity = 0.4f)
    }

    private fun depth(matrix: FloatArray, x: Float, y: Float, z: Float): Float = -(matrix[2] * x + matrix[5] * y + matrix[8] * z)
}

/** Water collected on the screen, bending whatever is drawn beneath it. */
@Composable
internal fun Modifier.dropsOnScreen(clock: SkyClock, shine: () -> Color): Modifier {
    if (!screenDropsSupported) return this
    return DropsApi33.apply(this, clock, shine)
}

internal val screenDropsSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CompatibilityMode.noGlass && EffectQuality.glassEnabled

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object DropsApi33 {
    @Composable
    fun apply(modifier: Modifier, clock: SkyClock, shine: () -> Color): Modifier {
        val shader = remember { runCatching { RuntimeShader(DROPS_SOURCE) }.getOrNull() } ?: return modifier
        return modifier.graphicsLayer {
            val drops = clock.drops
            drops.resize(size.width / density, size.height / density)
            // Reading the time redraws the layer on every step.
            val map = if (clock.time >= 0f && drops.wet) drops.map() else null
            if (map == null) {
                renderEffect = null
                return@graphicsLayer
            }
            val light = shine()
            val water = BitmapShader(map, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
            shader.setInputBuffer("water", water)
            shader.setFloatUniform("scale", map.width / size.width, map.height / size.height)
            shader.setFloatUniform("density", density)
            shader.setFloatUniform("shine", light.red, light.green, light.blue)
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

private const val DROPS_SOURCE = """
uniform shader content;
uniform shader water;
uniform float2 scale;
uniform float density;
uniform float3 shine;

half4 main(float2 p) {
    float4 here = water.eval(p * scale);
    float above = water.eval((p - float2(0.0, 2.2 * density)) * scale).a;
    float cover = smoothstep(0.28, 0.42, here.a);
    float shadow = 0.3 * smoothstep(0.05, 0.5, above) * (1.0 - cover);
    half4 around = content.eval(p);
    float3 dry = around.rgb * (1.0 - shadow);
    if (cover <= 0.0) {
        return half4(half3(dry), around.a);
    }
    float2 local = clamp((here.rg / here.a - 0.5) * 2.5, -1.0, 1.0);
    float reach = here.b / here.a * $DROP_MAP_RADIUS * density;
    float q2 = min(dot(local, local), 1.0);
    float dome = sqrt(1.0 - q2);
    // A drop is a strong little lens: its middle magnifies and its rim shows the view upside down.
    half4 seen = content.eval(p - local * reach * (0.5 + 2.2 * q2));
    float rim = smoothstep(0.55, 1.0, q2);
    float3 color = seen.rgb * (1.1 - 0.45 * rim);
    float glint = pow(max(dot(float3(local, dome), normalize(float3(-0.45, -0.6, 0.66))), 0.0), 60.0);
    float bounce = smoothstep(0.35, 0.95, q2) * max(dot(local, float2(0.5, 0.75)), 0.0);
    color += shine * (0.8 * glint + 0.28 * bounce + 0.03) * seen.a;
    return half4(half3(mix(dry, clamp(color, 0.0, 1.0), cover)), mix(around.a, seen.a, half(cover)));
}
"""
