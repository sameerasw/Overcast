package com.sameerasw.overcast.weather.effects

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.sin
import kotlin.random.Random

interface WeatherEffectHaptics {
    // weight is 0..1 per drop so the pattern doesn't feel like a metronome.
    fun onDrop(intensity: Float, weight: Float)
    fun onHail(intensity: Float, weight: Float)
    fun onStrike(intensity: Float)
    fun onLaunch(weight: Float)
    fun onBurst(weight: Float, crackle: Boolean)
}

object EffectQuality {
    // Set by whoever draws the effects: the phone's compatibility mode, and a smaller screen's lighter load.
    var isStill: () -> Boolean = { false }
    var countScale = 1f

    var level by mutableIntStateOf(2)

    val glassEnabled: Boolean get() = level >= 1
    val blurEnabled: Boolean get() = level >= 1

    internal val particleScale: Float get() = when (level) {
        0 -> 0.35f
        1 -> 0.65f
        else -> 1f
    }
}

private class ParticleField(val x: FloatArray, val phase: FloatArray, val speed: FloatArray, val size: FloatArray) {
    val capacity: Int get() = x.size
    var count: Int = x.size

    companion object {
        fun create(count: Int, seed: Int): ParticleField {
            val random = Random(seed)
            fun values() = FloatArray(count) { random.nextFloat() }
            return ParticleField(values(), values(), values(), values())
        }
    }
}

private class LayerState(var layer: WeatherEffectLayer, val field: ParticleField) {
    var level = 1f
    var targetLevel = 1f
    var timeOffset = 0f
    var intensity = layer.intensity
    var slant = (layer as? WeatherEffectLayer.Rain)?.slant ?: 0f
    val dropPath = Path()
    var brushes: Array<Brush>? = null
    var brushWidth = 0f
    var glow: Brush? = null
    var glowWidth = 0f
    var starGlows: Array<Brush?>? = null
    var rays: Brush? = null
    var raysWidth = 0f
    var starGlowDensity = 0f

    fun current(): WeatherEffectLayer = when (layer) {
        is WeatherEffectLayer.Rain -> WeatherEffectLayer.Rain(intensity, slant)
        is WeatherEffectLayer.Snow -> WeatherEffectLayer.Snow(intensity)
        is WeatherEffectLayer.Hail -> WeatherEffectLayer.Hail(intensity)
        is WeatherEffectLayer.Clouds -> WeatherEffectLayer.Clouds(intensity)
        is WeatherEffectLayer.Fog -> WeatherEffectLayer.Fog(intensity)
        is WeatherEffectLayer.SunGlow -> WeatherEffectLayer.SunGlow(intensity)
        is WeatherEffectLayer.Stars -> WeatherEffectLayer.Stars(intensity)
        is WeatherEffectLayer.Lightning -> WeatherEffectLayer.Lightning(intensity)
    }

    val falling: Boolean get() = layer is WeatherEffectLayer.Rain || layer is WeatherEffectLayer.Snow || layer is WeatherEffectLayer.Hail
}

private fun seedFor(layer: WeatherEffectLayer): Int = when (layer) {
    is WeatherEffectLayer.Rain -> 17
    is WeatherEffectLayer.Snow -> 7936
    is WeatherEffectLayer.Hail -> 15855
    is WeatherEffectLayer.Clouds -> 23774
    is WeatherEffectLayer.Fog -> 31693
    is WeatherEffectLayer.SunGlow -> 39612
    is WeatherEffectLayer.Stars -> 47531
    is WeatherEffectLayer.Lightning -> 55450
}

private fun reconcile(states: MutableList<LayerState>, spec: WeatherEffectSpec, animateIn: Boolean, now: Float) {
    states.forEach { it.targetLevel = 0f }
    spec.layers.forEach { layer ->
        val existing = states.firstOrNull { it.layer::class == layer::class }
        if (existing != null) {
            if (layer is WeatherEffectLayer.Rain) {
                val ratio = rainSpeedFactor(layer.intensity) / rainSpeedFactor(existing.layer.intensity)
                existing.timeOffset = (now + existing.timeOffset) / ratio - now
            }
            existing.layer = layer
            existing.targetLevel = 1f
        } else {
            val full = LayerState(layer, ParticleField.create(particleCount(layer.withIntensity(1f)), seedFor(layer)))
            if (animateIn) {
                full.level = 0f
            }
            states.add(full)
        }
    }
}

private fun rainSpeedFactor(intensity: Float): Float = 0.8f + 0.4f * intensity

private fun WeatherEffectLayer.withIntensity(value: Float): WeatherEffectLayer = when (this) {
    is WeatherEffectLayer.Rain -> copy(intensity = value)
    is WeatherEffectLayer.Snow -> copy(intensity = value)
    is WeatherEffectLayer.Hail -> copy(intensity = value)
    is WeatherEffectLayer.Clouds -> copy(intensity = value)
    is WeatherEffectLayer.Fog -> copy(intensity = value)
    is WeatherEffectLayer.SunGlow -> copy(intensity = value)
    is WeatherEffectLayer.Stars -> copy(intensity = value)
    is WeatherEffectLayer.Lightning -> copy(intensity = value)
}

private fun advance(states: MutableList<LayerState>, dt: Float) {
    val fade = dt / FADE_S
    val ease = (dt * INTENSITY_EASE).coerceAtMost(1f)
    val scale = EffectQuality.particleScale
    states.forEach { state ->
        state.level = if (state.level < state.targetLevel) minOf(state.level + fade, state.targetLevel) else maxOf(state.level - fade, state.targetLevel)
        if (state.targetLevel > 0f) {
            state.intensity += (state.layer.intensity - state.intensity) * ease
            val rain = state.layer as? WeatherEffectLayer.Rain
            if (rain != null) state.slant += (rain.slant - state.slant) * ease
        }
        val wanted = particleCount(state.current())
        val scaled = if (state.layer is WeatherEffectLayer.Clouds || state.layer is WeatherEffectLayer.Fog) wanted else (wanted * scale).toInt().coerceAtLeast(4)
        state.field.count = scaled.coerceIn(0, state.field.capacity)
    }
    states.removeAll { it.level <= 0f && it.targetLevel <= 0f }
}

@Composable
fun WeatherEffects(
    spec: WeatherEffectSpec,
    modifier: Modifier = Modifier,
    strength: Float = 1f,
    clearTop: Dp = 0.dp,
    haptics: WeatherEffectHaptics? = null,
    sunAnchor: DrawScope.() -> SunAnchor? = { null },
    surfaces: () -> List<RainSurface> = { emptyList() },
    scrollTick: () -> Int = { 0 },
    ink: Color = Color.White,
    lightning: MutableFloatState? = null,
) {
    if (EffectQuality.isStill()) {
        if (!spec.isEmpty) StillWeatherEffects(spec, modifier, strength, clearTop, sunAnchor)
        return
    }
    val density = LocalDensity.current
    val time = remember { mutableFloatStateOf(0f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val currentHaptics by rememberUpdatedState(haptics)
    val currentSurfaces by rememberUpdatedState(surfaces)
    val currentScrollTick by rememberUpdatedState(scrollTick)
    val snowState = remember { SnowState() }
    val states = remember { mutableListOf<LayerState>() }
    var layerTick by remember { mutableIntStateOf(0) }
    val first = remember { booleanArrayOf(true) }
    val clock = remember { floatArrayOf(0f) }
    remember(spec) {
        reconcile(states, spec, animateIn = !first[0], now = clock[0])
        first[0] = false
    }
    layerTick
    if (states.isEmpty()) return

    LaunchedEffect(Unit) {
        var previous = clock[0]
        var windowStart = 0L
        var lastFrame = 0L
        var windowFrames = 0
        var slowWindows = 0
        var lastTick = currentScrollTick()
        val fps = {
            when {
                states.any { it.falling && it.layer !is WeatherEffectLayer.Snow } -> FPS_MAX
                snowState.falling.isNotEmpty() -> FPS_MAX
                states.any { it.layer is WeatherEffectLayer.Stars } && meteorProgress(clock[0]) != null -> FPS_MAX
                states.any { it.falling } -> FPS_CALM
                else -> FPS_SKY
            }
        }
        ambientTicks(fps, previous) { now, dt, frame ->
            if (frame - lastFrame > QUALITY_GAP_NS) {
                windowStart = frame
                windowFrames = 0
            }
            lastFrame = frame
            windowFrames++
            if (frame - windowStart >= QUALITY_WINDOW_NS) {
                val averageMs = (frame - windowStart) / 1_000_000f / windowFrames
                val slowMs = maxOf(SLOW_FRAME_MS, 1000f / fps() * SLOW_FRAME_RATIO)
                slowWindows = if (averageMs > slowMs && now > QUALITY_GRACE_S) slowWindows + 1 else 0
                if (slowWindows >= SLOW_WINDOWS_TO_DOWNGRADE && EffectQuality.level > 0) {
                    EffectQuality.level--
                    slowWindows = 0
                }
                windowStart = frame
                windowFrames = 0
            }
            val before = states.size
            advance(states, dt)
            if (states.size != before) layerTick++
            lightning?.floatValue = states.firstOrNull { it.layer is WeatherEffectLayer.Lightning }?.let { lightningGlow(now) * it.intensity * it.level } ?: 0f
            time.floatValue = now
            clock[0] = now
            val h = canvasSize.height.toFloat()
            currentHaptics?.let { sink ->
                if (h > 0f && now > previous) emitHaptics(sink, states, previous, now, h, density)
            }
            val needsSurfaces = states.any { it.falling }
            val all = if (needsSurfaces) currentSurfaces() else emptyList()
            val tick = currentScrollTick()
            lastTick = tick
            if (tick != snowState.tick) {
                snowState.tick = tick
                snowState.lastMove = now
                dismissPiles(snowState, all, now, density.density)
            }
            snowState.settled = now - snowState.lastMove >= SURFACE_SETTLE_S
            snowState.falling.removeAll { now - it.t0 > FALL_S }
            val snow = states.firstOrNull { it.layer is WeatherEffectLayer.Snow && it.targetLevel > 0f }
            if (snow != null && snowState.settled && now > previous && canvasSize.width > 0) {
                settleSnow(snowState.piles, all, snow.field, previous, now, canvasSize.width.toFloat(), h, density.density)
            }
            if (snow == null && snowState.piles.isNotEmpty() && states.none { it.layer is WeatherEffectLayer.Snow }) snowState.piles.clear()
            previous = now
        }
    }

    Canvas(
        modifier
            .onSizeChanged { canvasSize = it }
            .graphicsLayer { if (clearTop > 0.dp) compositingStrategy = CompositingStrategy.Offscreen }
            .clearTopMask(clearTop),
    ) {
        val t = time.floatValue
        precipitationInk = ink
        currentScrollTick()
        val anchor = sunAnchor()
        val needsSurfaces = states.any { it.falling }
        val all = if (needsSurfaces) currentSurfaces() else emptyList()
        val settledSurfaces = if (snowState.settled) all else emptyList()
        states.forEach { state ->
            if (state.falling) return@forEach
            val layer = state.current()
            val fade = strength * state.level
            when (layer) {
                is WeatherEffectLayer.Lightning -> drawLightningBolt(t, layer.intensity, fade)
                is WeatherEffectLayer.Clouds -> drawClouds(state, t, layer.intensity, fade, fog = false)
                is WeatherEffectLayer.Fog -> drawClouds(state, t, layer.intensity, fade, fog = true)
                is WeatherEffectLayer.SunGlow -> drawSunGlow(state, t, layer.intensity, fade, anchor)
                is WeatherEffectLayer.Stars -> drawStars(state, t, layer.intensity, fade)
                else -> Unit
            }
        }
        if (needsSurfaces) {
            states.forEach { state ->
                val layer = state.current()
                val fade = strength * state.level
                when (layer) {
                    is WeatherEffectLayer.Rain -> {
                        val target = state.layer as WeatherEffectLayer.Rain
                        val ratio = (0.12f + 0.2f * layer.intensity) / (0.12f + 0.2f * target.intensity)
                        drawRain(state, target.copy(slant = layer.slant), t + state.timeOffset, fade * ratio, settledSurfaces)
                    }
                    is WeatherEffectLayer.Snow -> drawSnow(state, t, layer.intensity, fade, settledSurfaces, snowState)
                    is WeatherEffectLayer.Hail -> drawHail(state, layer.intensity, t, fade)
                    else -> Unit
                }
            }
        }
        states.forEach { state ->
            if (state.layer is WeatherEffectLayer.Lightning) drawLightning(t, state.intensity, strength * state.level)
        }
    }
}

class WeatherEffectsRenderer {
    private val states = mutableListOf<LayerState>()
    private val snowState = SnowState()
    private var spec: WeatherEffectSpec? = null
    private var ink = Color.White
    private var clock = 0f

    fun update(next: WeatherEffectSpec, ink: Color = Color.White) {
        if (ink != this.ink) {
            // The layers keep brushes in the old ink.
            this.ink = ink
            states.clear()
            spec = null
        }
        if (next == spec) return
        reconcile(states, next, animateIn = spec != null, now = clock)
        spec = next
    }

    fun draw(scope: DrawScope, t: Float, dt: Float, strength: Float, anchor: SunAnchor? = null) {
        clock = t
        precipitationInk = ink
        advance(states, dt)
        with(scope) {
            states.forEach { state ->
                if (state.falling) return@forEach
                val layer = state.current()
                val fade = strength * state.level
                when (layer) {
                    is WeatherEffectLayer.Lightning -> drawLightningBolt(t, layer.intensity, fade)
                    is WeatherEffectLayer.Clouds -> drawClouds(state, t, layer.intensity, fade, fog = false)
                    is WeatherEffectLayer.Fog -> drawClouds(state, t, layer.intensity, fade, fog = true)
                    is WeatherEffectLayer.SunGlow -> drawSunGlow(state, t, layer.intensity, fade, anchor)
                    is WeatherEffectLayer.Stars -> drawStars(state, t, layer.intensity, fade)
                    else -> Unit
                }
            }
            states.forEach { state ->
                val layer = state.current()
                val fade = strength * state.level
                when (layer) {
                    is WeatherEffectLayer.Rain -> {
                        val target = state.layer as WeatherEffectLayer.Rain
                        val ratio = (0.12f + 0.2f * layer.intensity) / (0.12f + 0.2f * target.intensity)
                        drawRain(state, target.copy(slant = layer.slant), t + state.timeOffset, fade * ratio, emptyList())
                    }
                    is WeatherEffectLayer.Snow -> drawSnow(state, t, layer.intensity, fade, emptyList(), snowState)
                    is WeatherEffectLayer.Hail -> drawHail(state, layer.intensity, t, fade)
                    else -> Unit
                }
            }
            states.forEach { state ->
                if (state.layer is WeatherEffectLayer.Lightning) drawLightning(t, state.intensity, strength * state.level)
            }
        }
    }
}

private fun Modifier.clearTopMask(clearTop: Dp): Modifier = drawWithContent {
    drawContent()
    val top = clearTop.toPx().coerceAtMost(size.height)
    if (top <= 0f) return@drawWithContent
    drawRect(
        brush = Brush.verticalGradient(
            0f to Color.Transparent,
            1f to Color.Black,
            startY = top,
            endY = (top + CLEAR_FADE.toPx()).coerceAtMost(size.height),
        ),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun StillWeatherEffects(
    spec: WeatherEffectSpec,
    modifier: Modifier,
    strength: Float,
    clearTop: Dp,
    sunAnchor: DrawScope.() -> SunAnchor? = { null },
) {
    Canvas(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clearTopMask(clearTop),
    ) {
        drawWeatherEffectsStill(spec, strength, areaScale = 1f, anchor = sunAnchor())
    }
}

internal fun DrawScope.drawWeatherEffectsStill(spec: WeatherEffectSpec, strength: Float, areaScale: Float, anchor: SunAnchor? = null, ink: Color = Color.White) {
    precipitationInk = ink
    val snowState = SnowState()
    spec.layers.forEachIndexed { index, layer ->
        val count = when (layer) {
            is WeatherEffectLayer.Rain, is WeatherEffectLayer.Snow, is WeatherEffectLayer.Hail, is WeatherEffectLayer.Stars ->
                (particleCount(layer) * areaScale).toInt().coerceAtLeast(4)
            else -> particleCount(layer)
        }
        val state = LayerState(layer, ParticleField.create(count, seed = index * 7919 + 17))
        when (layer) {
            is WeatherEffectLayer.Rain -> drawRain(state, layer, STILL_TIME_S, strength, emptyList())
            is WeatherEffectLayer.Snow -> drawSnow(state, STILL_TIME_S, layer.intensity, strength, emptyList(), snowState)
            is WeatherEffectLayer.Hail -> drawHail(state, layer.intensity, STILL_TIME_S, strength)
            is WeatherEffectLayer.Clouds -> drawClouds(state, STILL_TIME_S, layer.intensity, strength, fog = false)
            is WeatherEffectLayer.Fog -> drawClouds(state, STILL_TIME_S, layer.intensity, strength, fog = true)
            is WeatherEffectLayer.SunGlow -> drawSunGlow(state, STILL_TIME_S, layer.intensity, strength, anchor)
            is WeatherEffectLayer.Stars -> drawStars(state, STILL_TIME_S, layer.intensity, strength)
            // A full-strength flash would wash the whole widget out, so the frozen frame is the flash at a gentle strength.
            is WeatherEffectLayer.Lightning -> drawLightning(lightningStrike(0) + 0.05f, layer.intensity, strength * 0.35f)
        }
    }
}

private const val STILL_TIME_S = 4.2f
private const val FADE_S = 1.4f
private const val INTENSITY_EASE = 2.5f
private const val QUALITY_WINDOW_NS = 1_500_000_000L
private const val SLOW_FRAME_MS = 21f
private const val SLOW_FRAME_RATIO = 1.35f
private const val QUALITY_GAP_NS = 500_000_000L
private const val QUALITY_GRACE_S = 4f
private const val SLOW_WINDOWS_TO_DOWNGRADE = 3

private fun fullParticleCount(layer: WeatherEffectLayer): Int = when (layer) {
    is WeatherEffectLayer.Rain -> (6 + 55 * layer.intensity.pow(1.3f)).toInt()
    is WeatherEffectLayer.Snow -> (20 + 60 * layer.intensity).toInt()
    is WeatherEffectLayer.Hail -> (20 + 50 * layer.intensity).toInt()
    is WeatherEffectLayer.Stars -> (50 + 90 * layer.intensity).toInt()
    is WeatherEffectLayer.Clouds, is WeatherEffectLayer.Fog -> 5
    is WeatherEffectLayer.SunGlow, is WeatherEffectLayer.Lightning -> 0
}

private fun particleCount(layer: WeatherEffectLayer): Int = when (layer) {
    // Clouds and fog are a handful of large shapes, so thinning them would leave gaps.
    is WeatherEffectLayer.Clouds, is WeatherEffectLayer.Fog -> fullParticleCount(layer)
    else -> (fullParticleCount(layer) * EffectQuality.countScale).toInt()
}

// Shared geometry: the draw pass and the haptic pass must agree on exactly when a drop lands.
private class Fall(val cyclesPerSecond: Float, val span: Float, val impact: Float)

private fun rainLength(field: ParticleField, i: Int, intensity: Float, density: Density): Float =
    with(density) { (8.dp.toPx() + 10.dp.toPx() * intensity) * (0.6f + 0.4f * field.size[i]) }

private fun rainFall(field: ParticleField, i: Int, intensity: Float, h: Float, density: Density): Fall {
    val length = rainLength(field, i, intensity, density)
    val span = h + length
    val cycles = RAIN_SPEED * (1.4f + 0.9f * field.speed[i]) * (0.8f + 0.4f * intensity) * h / span
    return Fall(cycles, span, h / span)
}

private fun hailRadius(field: ParticleField, i: Int, density: Density): Float =
    with(density) { 1.6.dp.toPx() * (0.8f + 0.5f * field.size[i]) }

private fun hailFall(field: ParticleField, i: Int, h: Float, density: Density): Fall {
    val radius = hailRadius(field, i, density)
    val span = h + radius * 2
    return Fall(1.8f + field.speed[i], span, h / span)
}

private fun progress(field: ParticleField, i: Int, fall: Fall, t: Float): Float = (field.phase[i] + t * fall.cyclesPerSecond) % 1f

// Every pass of a drop gets its own column and its own roll for landing on a surface, splashing or ticking, so nothing repeats.
private fun cycleOf(field: ParticleField, i: Int, fall: Fall, t: Float): Int = floor(field.phase[i] + t * fall.cyclesPerSecond).toInt()

private fun cycleX(i: Int, cycle: Int): Float = hash(i * 7919 + cycle * 104729 + 3)

private fun roll(i: Int, cycle: Int, salt: Int): Float = hash(i * 31 + cycle * 977 + salt)

private fun crossed(previous: Float, current: Float, threshold: Float): Boolean =
    if (current >= previous) threshold in previous..current && threshold != previous
    else previous < threshold || current >= threshold

private fun lightningStrike(cycle: Int): Float = cycle * LIGHTNING_CYCLE_S + 1f + hash(cycle) * (LIGHTNING_CYCLE_S - 2f)

private fun emitHaptics(
    sink: WeatherEffectHaptics,
    layers: List<LayerState>,
    previous: Float,
    now: Float,
    h: Float,
    density: Density,
) {
    layers.forEach { state ->
        if (state.targetLevel <= 0f) return@forEach
        val offset = state.timeOffset
        when (val layer = state.layer) {
            is WeatherEffectLayer.Rain -> for (i in 0 until state.field.count) {
                val fall = rainFall(state.field, i, layer.intensity, h, density)
                val before = progress(state.field, i, fall, previous + offset)
                val after = progress(state.field, i, fall, now + offset)
                if (crossed(before, after, fall.impact)) {
                    val cycle = cycleOf(state.field, i, fall, now + offset) - if (after >= fall.impact) 0 else 1
                    if (roll(i, cycle, HERO_SALT) < RAIN_HAPTIC_SHARE) sink.onDrop(layer.intensity, state.field.size[i])
                }
            }
            is WeatherEffectLayer.Hail -> for (i in 0 until state.field.count) {
                val fall = hailFall(state.field, i, h, density)
                val before = progress(state.field, i, fall, previous)
                val after = progress(state.field, i, fall, now)
                if (crossed(before, after, fall.impact)) {
                    val cycle = cycleOf(state.field, i, fall, now) - if (after >= fall.impact) 0 else 1
                    if (roll(i, cycle, HERO_SALT) < HAIL_HAPTIC_SHARE) sink.onHail(layer.intensity, state.field.size[i])
                }
            }
            is WeatherEffectLayer.Lightning -> {
                val first = floor(previous / LIGHTNING_CYCLE_S).toInt()
                val last = floor(now / LIGHTNING_CYCLE_S).toInt()
                for (cycle in first..last) {
                    val strike = lightningStrike(cycle)
                    if (strike > previous && strike <= now) sink.onStrike(layer.intensity)
                }
            }
            else -> Unit
        }
    }
}

private var precipitationInk = Color.White

// Snow stays white on a light sky, where it has to be more solid to show.
private val SNOW_INK = Color.White
private const val LIGHT_SKY_SNOW_BOOST = 1.6f
private fun snowAlpha(alpha: Float): Float = (if (precipitationInk == Color.White) alpha else alpha * LIGHT_SKY_SNOW_BOOST).coerceAtMost(1f)

val LIGHT_EFFECT_INK = Color(0xFF4A6785)

fun WeatherEffectSpec.withoutStars(): WeatherEffectSpec = WeatherEffectSpec(layers.filterNot { it is WeatherEffectLayer.Stars })

class RainSurface(val key: String, val rect: Rect, val cornerRadius: Float, val anchorLeft: Float = rect.left, val anchorWidth: Float = rect.width) {
    fun topAt(x: Float): Float {
        if (x < rect.left || x > rect.right) return Float.MAX_VALUE
        val r = min(cornerRadius, min(rect.width, rect.height) / 2f)
        val dx = if (x < rect.left + r) rect.left + r - x else if (x > rect.right - r) x - (rect.right - r) else 0f
        return if (dx <= 0f) rect.top else rect.top + r - sqrt(maxOf(r * r - dx * dx, 0f))
    }
}

private class Landing(val ledge: Float, val x: Float)

private fun landingFor(
    surfaces: List<RainSurface>,
    i: Int,
    cycle: Int,
    length: Float,
    slant: Float,
    w: Float,
    h: Float,
): Landing? {
    if (surfaces.isEmpty() || roll(i, cycle, SURFACE_SALT) >= SURFACE_DROP_SHARE) return null
    val depth = surfaceDepth(i, cycle)
    val fx = cycleX(i, cycle)
    fun headX(at: Float) = wrap(fx * w + slant * (at - length), w) + slant * length
    var probe = h / 2f
    var ledge = Float.MAX_VALUE
    repeat(3) {
        ledge = ledgeFor(surfaces, headX(probe), depth)
        if (ledge == Float.MAX_VALUE) return null
        probe = ledge
    }
    val x = headX(ledge)
    ledge = ledgeFor(surfaces, x, depth)
    return if (ledge == Float.MAX_VALUE) null else Landing(ledge, x)
}

private fun DrawScope.drawRain(
    state: LayerState,
    layer: WeatherEffectLayer.Rain,
    t: Float,
    strength: Float,
    surfaces: List<RainSurface>,
) {
    val field = state.field
    val w = size.width
    val h = size.height
    val dropPath = state.dropPath
    drawGroundHaze(state, RAIN_HAZE_ALPHA * layer.intensity * strength)
    drawFarRain(field, layer.intensity, layer.slant, t, strength)
    for (i in 0 until field.count) {
        val length = rainLength(field, i, layer.intensity, this)
        val fall = rainFall(field, i, layer.intensity, h, this)
        val p = progress(field, i, fall, t)
        val cycle = cycleOf(field, i, fall, t)
        val y = p * fall.span - length
        val x = wrap(cycleX(i, cycle) * w + layer.slant * y, w)
        var endY = y + length
        var endX = x + layer.slant * length
        val landing = landingFor(surfaces, i, cycle, length, layer.slant, w, h)
        var visible = true
        if (landing != null) {
            if (landing.ledge <= y) visible = false
            if (landing.ledge < endY) {
                endY = landing.ledge
                endX = x + layer.slant * (landing.ledge - y)
            }
        }
        val alpha = (0.12f + 0.2f * layer.intensity) * (0.6f + 0.4f * field.size[i]) * strength
        if (visible) {
            val radius = 1.5.dp.toPx() * (0.75f + 0.5f * field.size[i])
            drawDrop(dropPath, x, y, endX, endY, radius, alpha * 1.6f)
        }
        // The splash belongs to whichever pass last hit something: this one, or the one that just wrapped around.
        for (c in cycle downTo cycle - 1) {
            val hit = if (c == cycle) landing else landingFor(surfaces, i, c, length, layer.slant, w, h)
            val impact = hit?.let { it.ledge / fall.span } ?: fall.impact
            val since = ((cycle - c) + p - impact) / fall.cyclesPerSecond
            if (since < 0f || since > SPLASH_S) continue
            if (hit != null) {
                drawSplash(since, hit.x, hit.ledge, (0.3f + 0.3f * layer.intensity) * strength)
            } else if (roll(i, c, SPLASH_SALT) < SPLASH_SHARE) {
                val bx = wrap(cycleX(i, c) * w + layer.slant * (h - length), w) + layer.slant * length
                drawSplash(since, bx, h - 2.dp.toPx(), (0.2f + 0.25f * layer.intensity) * strength)
            }
        }
    }
}

// A teardrop: round head at the leading end, tapering to a faded point behind it.
internal fun DrawScope.drawDrop(path: Path, tailX: Float, tailY: Float, headX: Float, headY: Float, radius: Float, alpha: Float) {
    val dx = headX - tailX
    val dy = headY - tailY
    val length = sqrt(dx * dx + dy * dy)
    if (length < 0.5f) return
    val ux = dx / length
    val uy = dy / length
    if (length <= radius * 2f) {
        drawCircle(precipitationInk.copy(alpha = alpha), min(radius, length / 2f), Offset(headX - ux * length / 2f, headY - uy * length / 2f))
        return
    }
    val nx = -uy
    val ny = ux
    val cx = headX - ux * radius
    val cy = headY - uy * radius
    val mx = (tailX + cx) / 2f
    val my = (tailY + cy) / 2f
    val k = radius * 1.33f
    path.rewind()
    path.moveTo(tailX, tailY)
    path.quadraticTo(mx + nx * radius * 0.3f, my + ny * radius * 0.3f, cx + nx * radius, cy + ny * radius)
    path.cubicTo(
        cx + nx * radius + ux * k, cy + ny * radius + uy * k,
        cx - nx * radius + ux * k, cy - ny * radius + uy * k,
        cx - nx * radius, cy - ny * radius,
    )
    path.quadraticTo(mx - nx * radius * 0.3f, my - ny * radius * 0.3f, tailX, tailY)
    path.close()
    drawPath(path, precipitationInk.copy(alpha = alpha * 0.7f))
}

private fun surfaceDepth(i: Int, cycle: Int): Int {
    val v = roll(i, cycle, DEPTH_SALT)
    return if (v < 0.6f) 0 else if (v < 0.88f) 1 else 2
}

// Top of the (depth + 1)th surface covering this column, counted from the top down.
private fun ledgeFor(surfaces: List<RainSurface>, x: Float, depth: Int): Float {
    var floor = -Float.MAX_VALUE
    var found = Float.MAX_VALUE
    for (n in 0..depth) {
        found = Float.MAX_VALUE
        for (r in surfaces) {
            val top = r.topAt(x)
            if (top > floor && top < found) found = top
        }
        if (found == Float.MAX_VALUE) return Float.MAX_VALUE
        floor = found
    }
    return found
}

private fun DrawScope.drawHail(state: LayerState, intensity: Float, t: Float, strength: Float) {
    val field = state.field
    val w = size.width
    val h = size.height
    for (i in 0 until field.count) {
        val radius = hailRadius(field, i, this)
        val fall = hailFall(field, i, h, this)
        val p = progress(field, i, fall, t)
        val cycle = cycleOf(field, i, fall, t)
        val y = p * fall.span - radius
        drawCircle(precipitationInk.copy(alpha = (0.3f + 0.3f * intensity) * strength), radius, Offset(cycleX(i, cycle) * w, y))
        for (c in cycle downTo cycle - 1) {
            val since = ((cycle - c) + p - fall.impact) / fall.cyclesPerSecond
            if (since < 0f || since > SPLASH_S || roll(i, c, SPLASH_SALT) >= HAIL_SPLASH_SHARE) continue
            drawSplash(since, cycleX(i, c) * w, h - 2.dp.toPx(), (0.3f + 0.3f * intensity) * strength)
        }
    }
}

private fun sinceImpact(progress: Float, fall: Fall, impact: Float = fall.impact): Float {
    val cycles = if (progress >= impact) progress - impact else progress + 1f - impact
    return cycles / fall.cyclesPerSecond
}

// Seen from the side: a few droplets thrown up off the surface that fall back down.
private fun DrawScope.drawSplash(sinceImpact: Float, x: Float, y: Float, alpha: Float) {
    if (sinceImpact > SPLASH_S) return
    val f = sinceImpact / SPLASH_S
    val fade = 1f - f
    val gravity = 420.dp.toPx()
    for (k in 0..2) {
        val sideways = (k - 1) * 26.dp.toPx() + (k - 1) * sinceImpact * 10.dp.toPx()
        val up = (46 + 14 * k).dp.toPx()
        val px = x + sideways * sinceImpact
        val py = y - up * sinceImpact + 0.5f * gravity * sinceImpact * sinceImpact
        if (py > y) continue
        drawCircle(precipitationInk.copy(alpha = alpha * 0.9f * fade), 0.9.dp.toPx(), Offset(px, py))
    }
}

private const val SURFACE_SETTLE_S = 0.5f
private const val FALL_S = 1.1f
private const val FALL_GRAVITY_DP = 1500f
private const val PILE_BUCKET_DP = 2f
private const val PILE_MAX_DP = 9f
private const val PILE_DEPOSIT_DP = 0.5f
private const val PILE_REPOSE = 0.7f

private class Falling(val t0: Float, val x: Float, val y0: Float, val r: Float, val vx: Float)

private class SnowState {
    val piles = HashMap<String, FloatArray>()
    val falling = ArrayList<Falling>()
    var tick = 0
    var lastMove = 0f
    var settled = false
}

private fun dismissPiles(state: SnowState, surfaces: List<RainSurface>, now: Float, density: Float) {
    if (state.piles.isEmpty()) return
    val bucket = PILE_BUCKET_DP * density
    for (surface in surfaces) {
        val pile = state.piles[surface.key] ?: continue
        for (b in pile.indices) {
            val height = pile[b]
            if (height < 0.15f * density || Random.nextFloat() < 0.4f) continue
            val x = (surface.anchorLeft + (b + 0.5f) * bucket).coerceIn(surface.rect.left, surface.rect.right)
            val r = (0.7f * density + height * 0.5f) * (0.8f + 0.4f * Random.nextFloat())
            state.falling.add(Falling(now + Random.nextFloat() * 0.18f, x, surface.topAt(x) - height * 0.5f, r, (Random.nextFloat() - 0.5f) * 36f * density))
        }
    }
    state.piles.clear()
}

private class Flake(val x: Float, val y: Float, val radius: Float, val cycle: Int)

private fun flakeAt(field: ParticleField, i: Int, t: Float, w: Float, h: Float, density: Float): Flake {
    val radius = (1.4f + 1.8f * field.size[i]) * density
    val span = h + radius * 2
    val rate = 0.08f + 0.1f * field.speed[i]
    val raw = field.phase[i] + t * rate
    val y = (raw % 1f) * span - radius
    val x = wrap(field.x[i] * w + sin(t * 0.8f + field.phase[i] * TWO_PI) * 10f * density, w)
    return Flake(x, y, radius, floor(raw).toInt())
}

private fun settleSnow(
    piles: HashMap<String, FloatArray>,
    surfaces: List<RainSurface>,
    field: ParticleField,
    from: Float,
    to: Float,
    w: Float,
    h: Float,
    density: Float,
) {
    if (surfaces.isEmpty()) return
    val bucket = PILE_BUCKET_DP * density
    val maxDiff = PILE_REPOSE * bucket
    val max = PILE_MAX_DP * density
    for (i in 0 until field.count) {
        val before = flakeAt(field, i, from, w, h, density)
        val after = flakeAt(field, i, to, w, h, density)
        if (before.cycle != after.cycle) continue
        val ledge = ledgeFor(surfaces, after.x, surfaceDepth(i, after.cycle))
        if (ledge == Float.MAX_VALUE) continue
        if (before.y + before.radius >= ledge || after.y + after.radius < ledge) continue
        val surface = surfaces.firstOrNull { abs(it.topAt(after.x) - ledge) < 0.75f } ?: continue
        val n = (surface.anchorWidth / bucket).toInt() + 2
        var pile = piles[surface.key]
        if (pile == null || pile.size != n) {
            pile = pile?.copyOf(n) ?: FloatArray(n)
            piles[surface.key] = pile
        }
        val at = ((after.x - surface.anchorLeft) / bucket).toInt().coerceIn(0, n - 1)
        pile[at] += PILE_DEPOSIT_DP * density * (0.5f + field.size[i]) * (1f - pile[at] / max).coerceAtLeast(0f)
        repeat(5) {
            for (j in 0 until n - 1) {
                val d = pile[j] - pile[j + 1]
                if (d > maxDiff) {
                    val move = (d - maxDiff) / 2f
                    pile[j] -= move
                    pile[j + 1] += move
                } else if (-d > maxDiff) {
                    val move = (-d - maxDiff) / 2f
                    pile[j] += move
                    pile[j + 1] -= move
                }
            }
        }
    }
}

private fun DrawScope.drawPile(surface: RainSurface, pile: FloatArray, alpha: Float) {
    val density = this.density
    val bucket = PILE_BUCKET_DP.dp.toPx()
    val rect = surface.rect
    val first = ((rect.left - surface.anchorLeft) / bucket).toInt().coerceIn(0, pile.size - 1)
    val last = ((rect.right - surface.anchorLeft) / bucket).toInt().coerceIn(0, pile.size - 1)
    val eps = 0.12f * density
    var b = first
    while (b <= last) {
        if (pile[b] <= eps) {
            b++
            continue
        }
        var end = b
        while (end + 1 <= last && pile[end + 1] > eps) end++
        val path = Path()
        val xs = ArrayList<Float>()
        for (k in (b - 1)..(end + 1)) {
            val x = (surface.anchorLeft + (k + 0.5f) * bucket).coerceIn(rect.left, rect.right)
            val height = if (k < b || k > end) 0f else pile[k]
            xs.add(x)
            val y = surface.topAt(x) - height
            if (k == b - 1) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (k in xs.indices.reversed()) path.lineTo(xs[k], surface.topAt(xs[k]))
        path.close()
        drawPath(path, SNOW_INK.copy(alpha = alpha))
        b = end + 1
    }
}

private fun DrawScope.drawSnow(
    layer: LayerState,
    t: Float,
    intensity: Float,
    strength: Float,
    surfaces: List<RainSurface>,
    state: SnowState,
) {
    val field = layer.field
    val density = this.density
    drawGroundHaze(layer, SNOW_HAZE_ALPHA * intensity * strength, SNOW_INK)
    for (i in 0 until field.count) {
        val flake = flakeAt(field, i, t, size.width, size.height, density)
        if (surfaces.isNotEmpty()) {
            val ledge = ledgeFor(surfaces, flake.x, surfaceDepth(i, flake.cycle))
            if (ledge != Float.MAX_VALUE && flake.y + flake.radius > ledge) continue
        }
        drawCircle(SNOW_INK.copy(alpha = snowAlpha((0.25f + 0.35f * intensity) * strength)), flake.radius, Offset(flake.x, flake.y))
    }
    for (surface in surfaces) {
        val pile = state.piles[surface.key] ?: continue
        drawPile(surface, pile, 0.95f * strength.coerceAtMost(1f))
    }
    for (chunk in state.falling) {
        val dt = t - chunk.t0
        if (dt < 0f) continue
        val life = 1f - dt / FALL_S
        val cx = chunk.x + chunk.vx * dt
        val cy = chunk.y0 + 0.5f * FALL_GRAVITY_DP * density * dt * dt
        drawCircle(SNOW_INK.copy(alpha = 0.9f * life * strength.coerceAtMost(1f)), chunk.r, Offset(cx, cy))
    }
    drawSnowBokeh(layer, t, intensity, strength)
}

// A few big out-of-focus flakes drifting close to the lens.
private fun DrawScope.drawSnowBokeh(state: LayerState, t: Float, intensity: Float, strength: Float) {
    val base = BOKEH_RADIUS_DP.dp.toPx()
    if (state.glow == null || state.glowWidth != base) {
        state.glow = Brush.radialGradient(listOf(SNOW_INK, SNOW_INK.copy(alpha = 0.55f), Color.Transparent), center = Offset.Zero, radius = base)
        state.glowWidth = base
    }
    val brush = state.glow!!
    val w = size.width
    val h = size.height
    val count = ((2 + 6 * intensity) * EffectQuality.particleScale).toInt()
    for (i in 0 until count) {
        val k = 0.6f + 0.8f * hash(i * 131 + 7)
        val span = h + base * k * 2f
        val raw = hash(i * 151 + 3) + t * (0.1f + 0.08f * hash(i * 173 + 9))
        val y = (raw % 1f) * span - base * k
        val sway = sin(t * (0.4f + 0.3f * hash(i * 191 + 1)) + i * 2.1f) * 24.dp.toPx()
        val x = wrap(hash(i * 211 + 5) * w + sway, w)
        val alpha = BOKEH_ALPHA * (0.6f + 0.4f * hash(i * 223 + 2)) * strength
        translate(x, y) {
            scale(k, k, Offset.Zero) { drawCircle(brush, base, Offset.Zero, alpha = snowAlpha(alpha)) }
        }
    }
}

private fun DrawScope.drawGroundHaze(state: LayerState, alpha: Float, ink: Color = precipitationInk) {
    if (alpha <= 0.002f) return
    val h = size.height
    if (state.rays == null || state.raysWidth != h) {
        state.rays = Brush.verticalGradient(0f to Color.Transparent, 1f to ink, startY = h * HAZE_START, endY = h)
        state.raysWidth = h
    }
    drawRect(state.rays!!, topLeft = Offset(0f, h * HAZE_START), alpha = alpha.coerceAtMost(1f))
}

// Fine, slow streaks far behind the main drops, so heavier rain has some depth.
private fun DrawScope.drawFarRain(field: ParticleField, intensity: Float, slant: Float, t: Float, strength: Float) {
    val w = size.width
    val h = size.height
    val count = (field.count * FAR_RAIN_SHARE).toInt()
    if (count == 0) return
    val length = (5.dp.toPx() + 6.dp.toPx() * intensity)
    val stroke = 0.8.dp.toPx()
    val color = precipitationInk.copy(alpha = ((0.05f + 0.09f * intensity) * strength).coerceAtMost(1f))
    for (i in 0 until count) {
        val rate = RAIN_SPEED * 0.75f * (1f + 0.6f * hash(i * 307 + 1))
        val raw = hash(i * 311 + 4) + t * rate
        val cycle = floor(raw).toInt()
        val y = (raw % 1f) * (h + length) - length
        val x = wrap(hash(i * 313 + cycle * 17) * w + slant * 0.6f * y, w)
        drawLine(color, Offset(x, y), Offset(x + slant * 0.6f * length, y + length), stroke)
    }
}

private fun DrawScope.drawClouds(state: LayerState, t: Float, intensity: Float, strength: Float, fog: Boolean) {
    val field = state.field
    val w = size.width
    val h = size.height
    val alpha = (if (fog) 0.14f else 0.1f) * intensity * strength
    if (alpha <= 0f) return
    if (state.brushes == null || state.brushWidth != w) {
        state.brushes = Array(field.capacity) { i ->
            val radius = (if (fog) 0.55f else 0.35f + 0.25f * field.size[i]) * w
            Brush.radialGradient(listOf(Color.White, Color.Transparent), center = Offset.Zero, radius = radius)
        }
        state.brushWidth = w
    }
    val brushes = state.brushes!!
    if (fog) drawGroundHaze(state, FOG_HAZE_ALPHA * intensity * strength)
    for (i in 0 until field.count) {
        val drift = (field.x[i] + t * (0.008f + 0.012f * field.speed[i])) % 1f
        val cx = (drift * 1.6f - 0.3f) * w
        val cy = if (fog) (0.15f + 0.8f * field.phase[i]) * h else (0.02f + 0.35f * field.phase[i]) * h
        val radius = (if (fog) 0.55f else 0.35f + 0.25f * field.size[i]) * w
        translate(cx, cy) {
            if (fog) {
                scale(FOG_STRETCH_X, FOG_STRETCH_Y, Offset.Zero) { drawCircle(brushes[i], radius, Offset.Zero, alpha = alpha) }
            } else {
                drawCircle(brushes[i], radius, Offset.Zero, alpha = alpha)
            }
        }
    }
}

class SunAnchor(val offset: Offset, val strength: Float)

private fun DrawScope.drawSunGlow(state: LayerState, t: Float, intensity: Float, strength: Float, anchor: SunAnchor? = null) {
    val radius = size.width * (if (anchor != null) 0.6f else 0.9f)
    if (state.glow == null || state.glowWidth != radius) {
        state.glow = Brush.radialGradient(listOf(SUN_COLOR, Color.Transparent), center = Offset.Zero, radius = radius)
        state.glowWidth = radius
    }
    val pulse = 0.85f + 0.15f * sin(t * 0.6f)
    val origin = anchor?.offset ?: Offset(size.width * 0.85f, 0f)
    val fade = intensity * strength * (anchor?.strength ?: 1f)
    translate(origin.x, origin.y) {
        drawCircle(state.glow!!, radius, Offset.Zero, alpha = 0.22f * fade * pulse)
        drawSunRays(state, t, fade, anchored = anchor != null)
    }
}

private fun DrawScope.drawSunRays(state: LayerState, t: Float, fade: Float, anchored: Boolean) {
    val length = size.width * 1.2f
    if (state.rays == null || state.raysWidth != size.width) {
        state.rays = Brush.radialGradient(listOf(SUN_COLOR, SUN_COLOR.copy(alpha = 0.4f), Color.Transparent), center = Offset.Zero, radius = length)
        state.raysWidth = size.width
    }
    val path = state.dropPath
    val first = if (anchored) 20f else 95f
    val sweep = if (anchored) 140f else 80f
    for (i in 0 until SUN_RAYS) {
        val base = first + i * (sweep / (SUN_RAYS - 1))
        val angle = Math.toRadians((base + 4f * sin(t * 0.07f + i * 1.3f)).toDouble())
        val spread = Math.toRadians((1.6f + 1.4f * hash(i * 61 + 5)).toDouble())
        val alpha = 0.07f * fade * (0.55f + 0.45f * sin(t * 0.35f + i * 1.9f))
        if (alpha <= 0.002f) continue
        path.rewind()
        path.moveTo(0f, 0f)
        path.lineTo((cos(angle - spread) * length).toFloat(), (sin(angle - spread) * length).toFloat())
        path.lineTo((cos(angle + spread) * length).toFloat(), (sin(angle + spread) * length).toFloat())
        path.close()
        drawPath(path, state.rays!!, alpha = alpha)
    }
}

private fun DrawScope.drawStars(state: LayerState, t: Float, intensity: Float, strength: Float) {
    val field = state.field
    val fade = intensity * strength
    val w = size.width
    val h = size.height * 0.6f
    if (state.starGlows == null || state.starGlowDensity != density) {
        state.starGlows = arrayOfNulls(field.capacity)
        state.starGlowDensity = density
    }
    val glows = state.starGlows!!
    drawMilkyWay(state, fade)
    for (i in 0 until field.count) {
        val s = field.size[i]
        val magnitude = s * s * s
        val twinkle = 0.5f + 0.5f * sin(t * (1f + field.speed[i]) + field.phase[i] * TWO_PI)
        val baseAlpha = ((0.25f + 0.55f * magnitude) * (0.3f + 0.7f * twinkle) * fade).coerceAtMost(1f)
        val radius = 0.5.dp.toPx() + 0.9.dp.toPx() * magnitude
        val tone = hash(i * 977 + 11)
        val color = when {
            tone < 0.12f -> WARM_STAR
            tone < 0.3f -> COOL_STAR
            else -> Color.White
        }
        val center = Offset(field.x[i] * w, field.phase[i] * h)
        val alpha = baseAlpha * horizonFade(center.y)
        if (alpha <= 0.01f) continue
        if (magnitude > 0.6f) {
            val glow = radius * 3f
            val brush = glows[i] ?: Brush.radialGradient(listOf(color, Color.Transparent), center = Offset.Zero, radius = glow).also { glows[i] = it }
            translate(center.x, center.y) {
                drawCircle(brush, glow, Offset.Zero, alpha = alpha * 0.18f)
            }
        }
        drawCircle(color.copy(alpha = alpha), radius, center)
    }
    drawShootingStar(t, fade, w, h)
}

private fun DrawScope.drawMilkyWay(state: LayerState, fade: Float) {
    val radius = size.width * 0.9f
    if (state.glow == null || state.glowWidth != size.width) {
        state.glow = Brush.radialGradient(listOf(COOL_STAR, COOL_STAR.copy(alpha = 0.35f), Color.Transparent), center = Offset.Zero, radius = radius)
        state.glowWidth = size.width
    }
    val center = Offset(size.width * 0.5f, size.height * 0.18f)
    val alpha = MILKY_WAY_ALPHA * fade * horizonFade(center.y)
    if (alpha <= 0.002f) return
    translate(center.x, center.y) {
        rotate(-28f, Offset.Zero) {
            scale(1.4f, 0.16f, Offset.Zero) { drawCircle(state.glow!!, radius, Offset.Zero, alpha = alpha) }
            scale(0.9f, 0.07f, Offset.Zero) { drawCircle(state.glow!!, radius, Offset.Zero, alpha = alpha * 0.8f) }
        }
    }
}

private fun DrawScope.horizonFade(y: Float): Float =
    1f - ((y / size.height - HORIZON_FADE_START) / (HORIZON_FADE_END - HORIZON_FADE_START)).coerceIn(0f, 1f)

private fun meteorProgress(t: Float): Float? {
    val cycle = floor(t / METEOR_CYCLE_S).toInt()
    if (hash(cycle * 31 + 7) >= METEOR_CHANCE) return null
    val startAt = cycle * METEOR_CYCLE_S + hash(cycle * 17 + 3) * (METEOR_CYCLE_S - METEOR_S)
    val local = (t - startAt) / METEOR_S
    return local.takeIf { it in 0f..1f }
}

private fun DrawScope.drawShootingStar(t: Float, fade: Float, w: Float, h: Float) {
    val local = meteorProgress(t) ?: return
    val cycle = floor(t / METEOR_CYCLE_S).toInt()
    val direction = if (hash(cycle * 23 + 9) < 0.5f) -1f else 1f
    val angle = Math.toRadians(20.0 + 20.0 * hash(cycle * 29 + 4)).toFloat()
    val dx = cos(angle) * direction
    val dy = sin(angle)
    val start = Offset((0.2f + 0.6f * hash(cycle * 13 + 1)) * w, (0.05f + 0.35f * hash(cycle * 19 + 5)) * h)
    val travel = w * 0.45f
    val eased = 1f - (1f - local) * (1f - local)
    val head = Offset(start.x + dx * travel * eased, start.y + dy * travel * eased)
    val life = sin(local * PI.toFloat())
    val trail = w * 0.12f * life
    val tail = Offset(head.x - dx * trail, head.y - dy * trail)
    val alpha = (0.6f * life * fade * horizonFade(head.y)).coerceAtMost(1f)
    if (alpha <= 0.01f) return
    drawLine(
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0f), Color.White.copy(alpha = alpha)), start = tail, end = head),
        tail,
        head,
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

// How bright the sky is at a moment of the lightning's own clock, from 0 to 1.
internal fun lightningGlow(t: Float): Float {
    val cycle = floor(t / LIGHTNING_CYCLE_S).toInt()
    val local = t - lightningStrike(cycle)
    if (local !in 0f..0.45f) return 0f
    // Two quick pulses, the second softer, like a real strike.
    val first = (1f - abs(local - 0.05f) / 0.07f).coerceAtLeast(0f)
    val second = (1f - abs(local - 0.25f) / 0.1f).coerceAtLeast(0f) * 0.6f
    return maxOf(first, second)
}

private fun DrawScope.drawLightning(t: Float, intensity: Float, strength: Float) {
    val flash = lightningGlow(t)
    if (flash <= 0f) return
    drawRect(Color.White.copy(alpha = 0.28f * flash * intensity * strength))
}

private fun DrawScope.drawLightningBolt(t: Float, intensity: Float, strength: Float) {
    val cycle = floor(t / LIGHTNING_CYCLE_S).toInt()
    if (hash(cycle * 53 + 13) > BOLT_CHANCE) return
    val local = t - lightningStrike(cycle)
    if (local !in 0f..0.45f) return
    val first = (1f - abs(local - 0.05f) / 0.07f).coerceAtLeast(0f)
    val second = (1f - abs(local - 0.25f) / 0.1f).coerceAtLeast(0f) * 0.6f
    val alpha = (maxOf(first, second) * intensity * strength).coerceAtMost(1f)
    if (alpha <= 0.01f) return
    val jitter = 14.dp.toPx()
    val startX = (0.15f + 0.7f * hash(cycle * 41 + 2)) * size.width
    val bottom = (0.35f + 0.3f * hash(cycle * 43 + 5)) * size.height
    val stepY = bottom / BOLT_STEPS
    val path = Path()
    var x = startX
    var y = 0f
    path.moveTo(x, y)
    for (step in 1..BOLT_STEPS) {
        x += (hash(cycle * 97 + step * 7) - 0.5f) * 2f * jitter
        y += stepY * (0.7f + 0.6f * hash(cycle * 89 + step * 11))
        path.lineTo(x, y)
        if (step in 3..BOLT_STEPS - 3 && hash(cycle * 71 + step * 3) < 0.35f) {
            val side = if (hash(cycle * 67 + step) < 0.5f) -1f else 1f
            var bx = x
            var by = y
            for (k in 1..4) {
                bx += side * jitter * (0.5f + hash(cycle * 59 + step * 13 + k))
                by += stepY * (0.5f + 0.5f * hash(cycle * 47 + step * 17 + k))
                path.lineTo(bx, by)
            }
            path.moveTo(x, y)
        }
    }
    drawCircle(
        Brush.radialGradient(listOf(BOLT_GLOW.copy(alpha = 0.35f * alpha), Color.Transparent), center = Offset(startX, 0f), radius = size.width * 0.6f),
        size.width * 0.6f,
        Offset(startX, 0f),
    )
    drawPath(path, BOLT_GLOW.copy(alpha = 0.25f * alpha), style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, precipitationInk.copy(alpha = 0.9f * alpha), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun wrap(value: Float, max: Float): Float = ((value % max) + max) % max

internal fun hash(n: Int): Float {
    var x = n * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0x7fffffff) / Int.MAX_VALUE.toFloat()
}

private const val TWO_PI = (2 * PI).toFloat()
private const val LIGHTNING_CYCLE_S = 6f
private const val SPLASH_S = 0.28f
private const val SURFACE_DROP_SHARE = 0.035f
private const val SPLASH_SHARE = 0.22f
private const val HAIL_SPLASH_SHARE = 0.12f
private const val RAIN_SPEED = 0.6f
private const val RAIN_HAPTIC_SHARE = 0.1f
private const val HAIL_HAPTIC_SHARE = 0.1f
private const val HERO_SALT = 101
private const val SPLASH_SALT = 211
private const val SURFACE_SALT = 307
private const val DEPTH_SALT = 401
private val SUN_COLOR = Color(0xFFFFD27A)
private val WARM_STAR = Color(0xFFFFF1DE)
private val COOL_STAR = Color(0xFFE3ECFF)
private const val METEOR_CYCLE_S = 18f
private const val HORIZON_FADE_START = 0.28f
private const val HORIZON_FADE_END = 0.46f
private const val METEOR_S = 0.9f
private const val METEOR_CHANCE = 0.4f
private val CLEAR_FADE = 32.dp
private const val FOG_STRETCH_X = 2.2f
private const val HAZE_START = 0.6f
private const val RAIN_HAZE_ALPHA = 0.07f
private const val SNOW_HAZE_ALPHA = 0.06f
private const val FOG_HAZE_ALPHA = 0.12f
private const val FAR_RAIN_SHARE = 0.6f
private const val BOKEH_RADIUS_DP = 9f
private const val BOKEH_ALPHA = 0.16f
private const val FOG_STRETCH_Y = 0.5f
private const val SUN_RAYS = 7
private const val MILKY_WAY_ALPHA = 0.09f
private const val BOLT_CHANCE = 0.65f
private const val BOLT_STEPS = 12
private val BOLT_GLOW = Color(0xFFB9C8FF)
