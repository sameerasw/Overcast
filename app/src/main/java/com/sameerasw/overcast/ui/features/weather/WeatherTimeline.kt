package com.sameerasw.overcast.ui.features.weather

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.R
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.rtlSign
import com.sameerasw.overcast.weather.usesNativeDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

internal class TimelinePoint(
    val timeMillis: Long,
    val tempC: Double,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val chanceOfRain: Int?,
    val conditionText: String?,
)

internal fun timelinePoints(snapshot: WeatherSnapshot, now: Long, loop: Boolean = false): List<TimelinePoint> {
    val current = TimelinePoint(now, snapshot.tempC, snapshot.condition, snapshot.isDay, snapshot.chanceOfRain, snapshot.conditionText)
    val later = snapshot.upcomingHours(now).filter { it.timeMillis > now }
        .map { TimelinePoint(it.timeMillis, it.tempC, it.condition, it.isDay, it.chanceOfRain, null) }
    if (!loop || later.isEmpty()) return listOf(current) + later
    val days = ((later.last().timeMillis - now) / DAY_MS + 1).coerceAtLeast(1)
    return listOf(current) + later + TimelinePoint(now + days * DAY_MS, snapshot.tempC, snapshot.condition, snapshot.isDay, snapshot.chanceOfRain, snapshot.conditionText)
}

private const val DAY_MS = 24 * 60 * 60_000L

@Stable
internal class WeatherTimeline {
    var value by mutableFloatStateOf(0f)
        private set
    var points by mutableStateOf(emptyList<TimelinePoint>())
    var loop by mutableStateOf(false)

    private var job: Job? = null

    val maxPosition: Float get() = (points.size - 1).coerceAtLeast(0).toFloat()

    fun set(position: Float) {
        value = position.coerceIn(0f, maxPosition)
    }

    fun dragBy(delta: Float) = set(value + delta)

    fun cancelAnimation() {
        job?.cancel()
    }

    fun animateTo(scope: CoroutineScope, target: Float, velocity: Float = 0f) {
        job?.cancel()
        job = scope.launch {
            animate(
                initialValue = value,
                targetValue = target.coerceIn(0f, maxPosition),
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
            ) { v, _ -> set(v) }
        }
    }

    fun settle(scope: CoroutineScope, velocityPxPerSec: Float, stepPx: Float) {
        val stepsPerSec = -velocityPxPerSec / stepPx
        animateTo(scope, (value + stepsPerSec * 0.18f).roundToInt().toFloat(), stepsPerSec)
    }

    fun timeAt(position: Float): Long = interpolate(position) { a, b, f -> lerp(a.timeMillis, b.timeMillis, f) } ?: 0L

    fun tempAt(position: Float): Double = interpolate(position) { a, b, f -> a.tempC + (b.tempC - a.tempC) * f } ?: 0.0

    fun pointAt(position: Float): TimelinePoint? = points.getOrNull(position.roundToInt().coerceIn(0, (points.size - 1).coerceAtLeast(0)))

    private fun <T> interpolate(position: Float, mix: (TimelinePoint, TimelinePoint, Float) -> T): T? {
        if (points.isEmpty()) return null
        val clamped = position.coerceIn(0f, maxPosition)
        val low = floor(clamped).toInt()
        val high = (low + 1).coerceAtMost(points.size - 1)
        return mix(points[low], points[high], clamped - low)
    }
}

internal fun Modifier.timelineGestures(
    timeline: WeatherTimeline,
    scope: CoroutineScope,
    stepPx: Float,
    onVerticalDrag: (Float) -> Unit,
    onVerticalEnd: () -> Unit,
): Modifier = pointerInput(timeline, stepPx) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        timeline.cancelAnimation()
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var horizontal = true
        val first = awaitTouchSlopOrCancellation(down.id) { change, overSlop ->
            horizontal = abs(overSlop.x) >= abs(overSlop.y)
            change.consume()
        } ?: return@awaitEachGesture
        tracker.addPosition(first.uptimeMillis, first.position)
        val firstDelta = first.positionChange()
        if (horizontal) timeline.dragBy(-rtlSign * firstDelta.x / stepPx) else onVerticalDrag(firstDelta.y)
        drag(first.id) { change ->
            tracker.addPosition(change.uptimeMillis, change.position)
            val delta = change.positionChange()
            if (horizontal) timeline.dragBy(-rtlSign * delta.x / stepPx) else onVerticalDrag(delta.y)
            change.consume()
        }
        if (horizontal) timeline.settle(scope, rtlSign * tracker.calculateVelocity().x, stepPx) else onVerticalEnd()
    }
}

@Composable
internal fun Modifier.timelineSlider(timeline: WeatherTimeline, unit: TemperatureUnit): Modifier {
    val context = LocalContext.current
    val title = stringResource(R.string.timeline_mode)
    val step by remember(timeline) { derivedStateOf { timeline.value.roundToInt() } }
    val shown = timeline.points.getOrNull(step)?.let { point ->
        listOf(
            timelineDayLabel(context, point.timeMillis, System.currentTimeMillis()),
            formatTime(context, point.timeMillis),
            conditionLabel(context, point.condition),
            WeatherFormat.temperature(point.tempC, unit),
        ).joinToString(", ")
    }.orEmpty()
    return semantics {
        contentDescription = title
        stateDescription = shown
        progressBarRangeInfo = ProgressBarRangeInfo(step.toFloat(), 0f..timeline.maxPosition.coerceAtLeast(1f), (timeline.points.size - 2).coerceAtLeast(0))
        setProgress { target ->
            timeline.cancelAnimation()
            timeline.set(target.roundToInt().toFloat())
            true
        }
    }
}

private fun Modifier.clipVertically(): Modifier = drawWithContent {
    clipRect(left = -size.width, right = size.width * 2) { this@drawWithContent.drawContent() }
}

@Composable
internal fun RollingClock(
    text: String,
    color: Color,
    forward: Boolean?,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    val tracker = remember { DirectionTracker() }
    val tracked = tracker.update(text)
    val rising = forward ?: tracked
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(modifier.clipVertically().spoken(text)) {
        val cells = clockCells(text)
        cells.forEachIndexed { index, cell ->
            key(cells.size - index) {
                AnimatedContent(
                    targetState = cell,
                    transitionSpec = {
                        val slide = spring<IntOffset>(dampingRatio = 0.8f, stiffness = 500f)
                        val sign = if (rising) 1 else -1
                        (slideInVertically(slide) { sign * it } + fadeIn())
                            .togetherWith(slideOutVertically(slide) { -sign * it } + fadeOut())
                            .using(SizeTransform(clip = false))
                    },
                    label = "timelineDigit",
                ) { digit ->
                    Text(digit, color = color, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                }
            }
        }
    }
    }
}

private fun clockCells(text: String): List<String> {
    val joined = text.any { it.isLetter() && Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }
    if (joined) return listOf(text)
    val cells = text.map { it.toString() }
    val suffix = cells.lastOrNull()
    val suffixFirst = usesNativeDigits() && isRtlLocale() && (suffix == "°" || suffix == "\u066A")
    return if (suffixFirst) listOf(suffix!!) + cells.dropLast(1) else cells
}

@Composable
internal fun CounterText(
    text: String,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    forward: Boolean? = null,
) {
    val tracker = remember { DirectionTracker() }
    val tracked = tracker.update(text)
    val rising = forward ?: tracked
    AnimatedContent(
        targetState = text,
        modifier = modifier.clipToBounds(),
        transitionSpec = {
            val slide = spring<IntOffset>(dampingRatio = 0.8f, stiffness = 500f)
            val sign = if (rising) 1 else -1
            (slideInVertically(slide) { sign * it } + fadeIn())
                .togetherWith(slideOutVertically(slide) { -sign * it } + fadeOut())
                .using(SizeTransform(clip = true))
        },
        label = "counterText",
    ) { value ->
        Text(value, color = color, style = style, maxLines = 1, softWrap = false)
    }
}

private class DirectionTracker {
    private var last: String? = null
    private var rising = true

    fun update(text: String): Boolean {
        val previous = last
        if (previous != null && previous != text) {
            val old = previous.filter(Char::isDigit).toLongOrNull()
            val new = text.filter(Char::isDigit).toLongOrNull()
            if (old != null && new != null && old != new) rising = new > old
        }
        last = text
        return rising
    }
}

@Composable
internal fun rememberAnimatedAvailable(target: Int): () -> Int {
    val animated = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (target <= 0) return@LaunchedEffect
        if (animated.value <= 0f) animated.snapTo(target.toFloat()) else animated.animateTo(target.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
    }
    return { animated.value.roundToInt() }
}

internal fun conditionLabel(context: Context, condition: WeatherCondition): String = WeatherFormat.conditionLabel(context, condition)
