package com.sameerasw.overcast.weather.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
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

// The scene's layers are see-through, so its faintest parts are made solid before they hide what's behind them.
internal val SOLID_COVER = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 10f, 0f,
)

private const val FULL_SHOW = 1f
private const val CALM_SHOW = 0.35f
private const val MAX_SHELLS = 6
private const val PERIOD_S = 4.8f
private const val RISE_S = 1.1f
private const val BURST_S = 2.4f
private const val LAUNCH_FELT_S = 0.15f
private const val SHELL_GAP_S = 0.8f
private const val DRAG = 2.6f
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

// A full show for the first hour of January 1 in the given zone, then a calm one whenever it's dark that day.
internal fun fireworksLevel(time: Long, zone: ZoneId, dark: Boolean): Float {
    val local = Instant.ofEpochMilli(time).atZone(zone)
    return when {
        local.dayOfYear != 1 -> 0f
        local.hour == 0 -> FULL_SHOW
        dark -> CALM_SHOW
        else -> 0f
    }
}

private enum class ShellStyle { PEONY, RING, TWO_TONE, WILLOW }

private class Shell(seed: Int) {
    val seed = seed * 4099
    val style = ShellStyle.entries[(hash(this.seed + 1) * ShellStyle.entries.size).toInt().coerceAtMost(ShellStyle.entries.lastIndex)]
    val color = if (style == ShellStyle.WILLOW) WILLOW_GOLD else SHELL_COLORS[(hash(this.seed + 2) * SHELL_COLORS.size).toInt().coerceAtMost(SHELL_COLORS.lastIndex)]
    val inner = SHELL_COLORS[(hash(this.seed + 3) * SHELL_COLORS.size).toInt().coerceAtMost(SHELL_COLORS.lastIndex)]
    private val x = 0.1f + 0.8f * hash(this.seed + 4)
    private val y = 0.16f + 0.32f * hash(this.seed + 5)
    val weight = hash(this.seed + 6)
    private val spread = 0.2f + 0.13f * weight

    fun center(area: Size) = Offset(area.width * x, area.height * y)

    fun radius(area: Size) = area.minDimension * spread
}

private inline fun forEachShell(t: Float, level: Float, action: (Shell, Float) -> Unit) {
    if (level <= 0f) return
    val count = 1 + (level * (MAX_SHELLS - 1)).toInt()
    for (slot in 0 until count) {
        val elapsed = t - slot * SHELL_GAP_S
        if (elapsed < 0f) continue
        val cycle = floor(elapsed / PERIOD_S).toInt()
        val seed = slot * 131 + cycle * 17
        val delay = hash(seed * 31 + 7) * (PERIOD_S - RISE_S - BURST_S)
        val age = elapsed - cycle * PERIOD_S - delay
        if (age in 0f..RISE_S + BURST_S) action(Shell(seed), age)
    }
}

internal fun emitFireworkHaptics(sink: WeatherEffectHaptics, previous: Float, now: Float, level: Float) {
    val dt = now - previous
    forEachShell(now, level) { shell, age ->
        if (age - dt < LAUNCH_FELT_S && age >= LAUNCH_FELT_S) sink.onLaunch(shell.weight)
        if (age - dt < RISE_S && age >= RISE_S) sink.onBurst(shell.weight, shell.style == ShellStyle.WILLOW)
    }
}

internal fun DrawScope.drawFireworks(t: Float, level: Float, area: Size = size, fade: Float = 1f) {
    if (fade <= 0f) return
    forEachShell(t, level) { shell, age ->
        if (age < RISE_S) drawLaunch(shell, age / RISE_S, area, fade) else drawBurst(shell, age - RISE_S, area, fade)
    }
}

// Lights up whatever is already drawn. The origin is where the fireworks' area starts in this scope.
internal fun DrawScope.drawFireworkGlow(t: Float, level: Float, area: Size, origin: Offset = Offset.Zero) {
    forEachShell(t, level) { shell, age ->
        val strength = flash(age - RISE_S)
        if (strength < 0.01f) return@forEachShell
        val center = origin + shell.center(area)
        val brush = Brush.radialGradient(
            listOf(shell.color.copy(alpha = 0.85f * strength), Color.Transparent),
            center = center,
            radius = area.minDimension * 1.4f,
        )
        drawRect(brush, blendMode = BlendMode.SrcAtop)
    }
}

private fun flash(age: Float): Float = if (age <= 0f) 0f else (age / 0.1f).coerceAtMost(1f) * exp(-2.2f * age)

private fun DrawScope.drawLaunch(shell: Shell, progress: Float, area: Size, fade: Float) {
    val target = shell.center(area)
    val from = Offset(target.x + area.width * 0.08f * (hash(shell.seed + 8) - 0.5f), area.height)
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
    val life = (1f - age / BURST_S).coerceIn(0f, 1f)
    val brightness = fade * life.pow(if (willow) 0.7f else 1f)
    if (brightness <= 0.01f) return
    val gravity = radius * if (willow) 0.2f else 0.09f
    val trail = if (willow) 0.6f else 0.3f
    val whiteness = exp(-5f * age)
    val stroke = (1f + 1.2f * life).dp.toPx()
    val count = ((if (shell.style == ShellStyle.RING) 44 else 76) * EffectQuality.particleScale).toInt()
    val squash = if (shell.style == ShellStyle.RING) 0.35f + 0.65f * hash(shell.seed + 9) else 1f
    val lean = (hash(shell.seed + 10) - 0.5f) * 1.2f

    for (i in 0 until count) {
        val roll = hash(shell.seed + 100 + i)
        val isInner = shell.style == ShellStyle.TWO_TONE && i % 3 == 0
        val angle = (i + 0.6f * roll) / count * TWO_PI
        val speed = when {
            shell.style == ShellStyle.RING -> 0.96f + 0.08f * roll
            isInner -> 0.4f + 0.1f * roll
            else -> 0.12f + 0.88f * sqrt(hash(shell.seed + 300 + i))
        }
        val across = cos(angle) * speed
        val down = sin(angle) * speed * squash
        val dx = across * cos(lean) - down * sin(lean)
        val dy = across * sin(lean) + down * cos(lean)
        fun at(time: Float): Offset {
            val reach = radius * (1f - exp(-DRAG * time))
            return Offset(center.x + dx * reach, center.y + dy * reach + gravity * time * time)
        }
        val twinkle = if (life < 0.5f) 0.55f + 0.45f * sin(age * 26f + roll * TWO_PI) else 1f
        val color = lerp(if (isInner) shell.inner else shell.color, Color.White, whiteness)
        val alpha = (brightness * twinkle).coerceIn(0f, 1f)
        val head = at(age)
        drawLine(color.copy(alpha = alpha * 0.4f), at((age - trail).coerceAtLeast(0f)), head, strokeWidth = stroke * 0.7f, cap = StrokeCap.Round)
        drawLine(color.copy(alpha = alpha), at((age - trail * 0.3f).coerceAtLeast(0f)), head, strokeWidth = stroke, cap = StrokeCap.Round)
    }
}
