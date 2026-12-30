package com.sameerasw.overcast.weather.effects

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.WaterFlare
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val FIREWORKS_STILL_S = 2.6f

private const val SHELL_SLOTS = 6
private const val MAX_SPARKS = 76
private const val TWINKLES = 3
private const val LAUNCHES_S = 60f
private const val PERIOD_S = 4.8f
private const val RISE_S = 1.1f
private const val BURST_S = 2.4f

// Long enough for the last shells to fade out.
internal const val FIREWORKS_SHOW_S = LAUNCHES_S + RISE_S + BURST_S

private const val VOLLEY_DELAY_S = 0.3f
private const val VOLLEY_GAP_S = 0.55f
private const val VOLLEY_JITTER_S = 0.3f
private const val VOLLEY_SEED = 1_000
internal const val FIREWORK_VOLLEYS = 100
internal const val FIREWORK_VOLLEY_S = VOLLEY_DELAY_S + 2 * VOLLEY_GAP_S + VOLLEY_JITTER_S + RISE_S + BURST_S

private const val LAUNCH_FELT_S = 0.15f
private const val MAX_HAPTIC_STEP_S = 0.25f
private const val SHELL_GAP_S = 0.8f
private const val DRAG = 2.6f
private const val LAUNCH_POOL = 0.12f
private const val BURST_POOL = 0.27f
private const val TWO_PI = (2 * PI).toFloat()

private val WILLOW_GOLD = Color(0xFFFFCB6B)
private val SHELL_COLORS = listOf(
    Color(0xFFFF6B6B),
    Color(0xFFFFC857),
    Color(0xFF6BE3A4),
    Color(0xFF5CC8FF),
    Color(0xFFB58CFF),
    Color(0xFFFF8AD1),
)

internal fun isNewYearsDay(time: Long, zone: ZoneId): Boolean = Instant.ofEpochMilli(time).atZone(zone).dayOfYear == 1

private enum class ShellStyle { PEONY, RING, TWO_TONE, WILLOW }

private class Shell(seed: Int, lane: Int = 0, lanes: Int = 1) {
    val seed = seed * 4099
    val style = ShellStyle.entries[(hash(this.seed + 1) * ShellStyle.entries.size).toInt().coerceAtMost(ShellStyle.entries.lastIndex)]
    val color = if (style == ShellStyle.WILLOW) WILLOW_GOLD else SHELL_COLORS[(hash(this.seed + 2) * SHELL_COLORS.size).toInt().coerceAtMost(SHELL_COLORS.lastIndex)]
    val inner = SHELL_COLORS[(hash(this.seed + 3) * SHELL_COLORS.size).toInt().coerceAtMost(SHELL_COLORS.lastIndex)]
    private val x = 0.1f + 0.8f * (lane + hash(this.seed + 4)) / lanes
    private val y = 0.16f + 0.32f * hash(this.seed + 5)
    val weight = hash(this.seed + 6)
    private val spread = 0.2f + 0.13f * weight

    fun center(area: Size) = Offset(area.width * x, area.height * y)

    fun launchX(area: Size) = area.width * (x + 0.08f * (hash(seed + 8) - 0.5f))

    fun radius(area: Size) = area.minDimension * spread
}

// Either the whole show, or one volley of two or three shells spread across the sky.
private inline fun forEachShell(t: Float, volley: Int?, action: (Shell, Float) -> Unit) {
    val volleySeed = VOLLEY_SEED + (volley ?: 0) * 3
    val volleySize = if (hash(volleySeed * 31 + 11) < 0.5f) 2 else 3
    for (slot in 0 until if (volley == null) SHELL_SLOTS else volleySize) {
        if (volley != null) {
            val seed = volleySeed + slot
            val age = t - VOLLEY_DELAY_S - slot * VOLLEY_GAP_S - hash(seed * 31 + 7) * VOLLEY_JITTER_S
            if (age in 0f..RISE_S + BURST_S) action(Shell(seed, (slot + volley) % volleySize, volleySize), age)
            continue
        }
        val elapsed = t - slot * SHELL_GAP_S
        if (elapsed < 0f) continue
        val cycle = floor(elapsed / PERIOD_S).toInt()
        val seed = slot * 131 + cycle * 17
        val delay = hash(seed * 31 + 7) * (PERIOD_S - RISE_S - BURST_S)
        val age = elapsed - cycle * PERIOD_S - delay
        if (age in 0f..RISE_S + BURST_S && t - age <= LAUNCHES_S) action(Shell(seed), age)
    }
}

internal fun emitFireworkHaptics(sink: WeatherEffectHaptics, previous: Float, now: Float) {
    val dt = now - previous
    if (dt > MAX_HAPTIC_STEP_S) return
    forEachShell(now, volley = null) { shell, age ->
        if (age - dt < LAUNCH_FELT_S && age >= LAUNCH_FELT_S) sink.onLaunch(shell.weight)
        if (age - dt < RISE_S && age >= RISE_S) sink.onBurst(shell.weight, shell.style == ShellStyle.WILLOW)
    }
}

internal fun DrawScope.drawFireworks(t: Float, area: Size = size, fade: Float = 1f, volley: Int? = null) {
    if (fade <= 0f) return
    forEachShell(t, volley) { shell, age ->
        if (age < RISE_S) drawLaunch(shell, age / RISE_S, area, fade) else drawBurst(shell, age - RISE_S, area, fade)
    }
}

// Lights up what's already drawn around each launch and under each burst. The origin is where the fireworks' area starts in this scope.
internal fun DrawScope.drawFireworkGlow(t: Float, area: Size, origin: Offset = Offset.Zero, volley: Int? = null) {
    val sceneHeight = area.width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH
    val skyline = area.height - sceneHeight
    forEachShell(t, volley) { shell, age ->
        val center = shell.center(area)
        if (age < RISE_S) {
            val strength = (age / 0.1f).coerceAtMost(1f) * (1f - age / RISE_S)
            drawPool(WILLOW_GOLD, 0.6f * strength, origin + Offset(shell.launchX(area), skyline + sceneHeight * 0.55f), area.width * LAUNCH_POOL)
        } else {
            val closeness = (center.y / skyline).coerceIn(0.4f, 1f)
            drawPool(shell.color, 0.85f * flash(age - RISE_S) * closeness, origin + Offset(center.x, skyline + sceneHeight * 0.3f), area.width * BURST_POOL)
        }
    }
}

private fun DrawScope.drawPool(color: Color, strength: Float, center: Offset, radius: Float) {
    if (strength < 0.01f) return
    val brush = Brush.radialGradient(
        0f to color.copy(alpha = strength),
        0.5f to color.copy(alpha = strength * 0.4f),
        1f to Color.Transparent,
        center = center,
        radius = radius,
    )
    drawCircle(brush, radius, center, blendMode = BlendMode.SrcAtop)
}

internal fun fireworkFlares(t: Float, area: Size, volley: Int? = null): List<WaterFlare> = buildList {
    forEachShell(t, volley) { shell, age ->
        if (age < RISE_S) {
            add(WaterFlare(shell.launchX(area), WILLOW_GOLD.toArgb(), 0.3f * (age / 0.1f).coerceAtMost(1f) * (1f - age / RISE_S)))
        } else {
            val sinceBurst = age - RISE_S
            add(WaterFlare(shell.center(area).x, shell.color.toArgb(), maxOf(flash(sinceBurst), 0.4f * (1f - sinceBurst / BURST_S))))
        }
    }
}

private fun flash(age: Float): Float = if (age <= 0f) 0f else (age / 0.1f).coerceAtMost(1f) * exp(-2.2f * age)

private fun DrawScope.drawLaunch(shell: Shell, progress: Float, area: Size, fade: Float) {
    val target = shell.center(area)
    val from = Offset(shell.launchX(area), area.height)
    fun at(p: Float): Offset {
        val eased = 1f - (1f - p.coerceIn(0f, 1f)).pow(2)
        return from + (target - from) * eased
    }
    val head = at(progress)
    val tail = at(progress - 0.12f)
    val alpha = fade * (1f - progress * progress) * 0.8f
    if (head == tail || alpha <= 0f) return
    drawLine(
        Brush.linearGradient(listOf(Color.Transparent, WILLOW_GOLD.copy(alpha = alpha)), start = tail, end = head),
        tail,
        head,
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawBurst(shell: Shell, age: Float, area: Size, fade: Float) {
    val center = shell.center(area)
    val radius = shell.radius(area)
    val glow = flash(age) * fade
    if (glow > 0.01f) {
        drawCircle(
            Brush.radialGradient(listOf(shell.color.copy(alpha = 0.35f * glow), Color.Transparent), center, radius * 1.5f),
            radius * 1.5f,
            center,
        )
    }

    val willow = shell.style == ShellStyle.WILLOW
    val isRing = shell.style == ShellStyle.RING
    val life = (1f - age / BURST_S).coerceIn(0f, 1f)
    val brightness = fade * life.pow(if (willow) 0.7f else 1f)
    if (brightness <= 0.01f) return
    val gravity = radius * if (willow) 0.2f else 0.09f
    val trail = if (willow) 0.6f else 0.3f
    val whiteness = exp(-5f * age)
    val stroke = (1f + 1.2f * life).dp.toPx()
    val count = ((if (isRing) 44 else MAX_SPARKS) * EffectQuality.particleScale).toInt()
    val squash = if (isRing) 0.35f + 0.65f * hash(shell.seed + 9) else 1f
    val lean = (hash(shell.seed + 10) - 0.5f) * 1.2f
    val leanX = cos(lean)
    val leanY = sin(lean)
    val far = (age - trail).coerceAtLeast(0f)
    val near = (age - trail * 0.3f).coerceAtLeast(0f)
    val reach = radius * (1f - exp(-DRAG * age))
    val nearReach = radius * (1f - exp(-DRAG * near))
    val farReach = radius * (1f - exp(-DRAG * far))
    val drop = center.y + gravity * age * age
    val nearDrop = center.y + gravity * near * near
    val farDrop = center.y + gravity * far * far

    for (i in 0 until count) {
        val roll = hash(shell.seed + 100 + i)
        val isInner = shell.style == ShellStyle.TWO_TONE && i % 3 == 0
        val angle = (i + 0.6f * roll) / count * TWO_PI
        val speed = when {
            isRing -> 0.96f + 0.08f * roll
            isInner -> 0.4f + 0.1f * roll
            else -> 0.12f + 0.88f * sqrt(hash(shell.seed + 300 + i))
        }
        val across = cos(angle) * speed
        val down = sin(angle) * speed * squash
        val dx = across * leanX - down * leanY
        val dy = across * leanY + down * leanX
        val x = center.x + dx * reach
        val y = drop + dy * reach
        Sparks.trails[if (isInner) 1 else 0].add(center.x + dx * farReach, farDrop + dy * farReach, x, y)
        Sparks.heads[if (isInner) TWINKLES else i % TWINKLES].add(center.x + dx * nearReach, nearDrop + dy * nearReach, x, y)
    }

    val canvas = drawContext.canvas.nativeCanvas
    val paint = Sparks.paint
    fun inkOf(inner: Boolean) = lerp(if (inner) shell.inner else shell.color, Color.White, whiteness).toArgb()
    Sparks.trails.forEachIndexed { index, lines ->
        paint.strokeWidth = stroke * 0.7f
        paint.color = inkOf(inner = index == 1)
        paint.alpha = (brightness * 0.4f * 255).toInt().coerceIn(0, 255)
        lines.draw(canvas, paint)
    }
    Sparks.heads.forEachIndexed { index, lines ->
        val twinkle = if (life < 0.5f) 0.6f + 0.4f * sin(age * 26f + index * TWO_PI / TWINKLES) else 1f
        paint.strokeWidth = stroke
        paint.color = inkOf(inner = index == TWINKLES)
        paint.alpha = (brightness * twinkle * 255).toInt().coerceIn(0, 255)
        lines.draw(canvas, paint)
    }
}

// Lines of one colour go to the GPU together. Only ever used on the main thread.
private object Sparks {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    val trails = List(2) { LineBatch() }
    val heads = List(TWINKLES + 1) { LineBatch() }
}

private class LineBatch {
    private val points = FloatArray(MAX_SPARKS * 4)
    private var size = 0

    fun add(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        points[size++] = fromX
        points[size++] = fromY
        points[size++] = toX
        points[size++] = toY
    }

    fun draw(canvas: Canvas, paint: Paint) {
        if (size > 0) canvas.drawLines(points, 0, size, paint)
        size = 0
    }
}
