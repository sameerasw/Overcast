package com.sameerasw.overcast.ui.features.weather

import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.modifiers.progressiveSideBlur
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.SolarTimes
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.sky.SkyBody
import com.sameerasw.overcast.weather.sky.SkyEvent
import com.sameerasw.overcast.weather.sky.SkyEventKind
import com.sameerasw.overcast.weather.sky.SkyEvents
import com.sameerasw.overcast.weather.sky.SkyPositions
import com.sameerasw.overcast.weather.sky.SkyTarget
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private const val DAY_MS = 24 * 60 * 60_000L
private const val MARKER_REACH_MS = 15 * 60_000L
private const val TICK_DEGREES = 5f
private const val TICK_GAP_MS = 35L
private const val SAMPLE_MS = 10 * 60_000L
private const val DARK_SUN_ALTITUDE = -6.0
private const val HOUR_MS = 60 * 60_000L
private const val SOLAR_ECLIPSE_HALF_MS = 90 * 60_000L
private const val LUNAR_ECLIPSE_HALF_MS = 105 * 60_000L
private val DAY_COLOR = Color(0xFFFFC94D)
private val GOLDEN_COLOR = Color(0xFFFF7A3D)
private val BLUE_COLOR = Color(0xFF4C8DFF)
private val RING_WIDTH = 22.dp
private val ARC_TOP = 96.dp
private val TOUCH_BELOW = 90.dp
private val TOUCH_ABOVE = 40.dp
private val EVENT_GAP = 14.dp
private val SEGMENT_GAP = 3.dp
private const val MIN_SEGMENT = 0.5f
private val SUNSET_COLOR = Color(0xFFE8552D)
private const val RADIUS_RATIO = 0.66f
private const val EDGE_FRACTION = 0.24f

private class Span(val start: Float, val sweep: Float) {
    operator fun contains(degrees: Float) = wrap(degrees - start) <= sweep
}

private class Marker(val millis: Long, val degrees: Float, val label: String, val iconRes: Int, val badge: Color)

private class EventWindow(val event: SkyEvent, val start: Long, val end: Long, val peak: Long)

private class EventArc(val start: Long, val end: Long, val peak: Long, val span: Span, val peakDegrees: Float, val label: String, val iconRes: Int)

private class Dial(
    val daylight: List<Span>,
    val golden: List<Span>,
    val blue: List<Span>,
    val markers: List<Marker>,
    val events: List<EventArc>,
)

private class SunDay(val rise: Long?, val set: Long?, val solar: SolarTimes.Day?)

private fun wrap(degrees: Float) = ((degrees % 360f) + 360f) % 360f

@Composable
internal fun DayDialCard(snapshot: WeatherSnapshot, now: Long, palette: WeatherPalette) {
    val context = LocalContext.current
    val view = LocalView.current
    val location = remember(snapshot.updatedAt) { WeatherRepository.lastFetchLocation() }
    val midnight = remember(now / (60 * 60_000L)) {
        WeatherTime.calendar(now).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val days = remember(snapshot, location, midnight) {
        (-1..1).map { offset -> sunDay(snapshot, location, midnight + offset * DAY_MS + DAY_MS / 2, offset) }
    }
    val end = now + DAY_MS
    val windows = remember(snapshot, location, now / HOUR_MS) {
        SkyEvents.upcoming(context, snapshot, location?.latitude, emptyList(), now).mapNotNull { eventWindow(it, location) }
    }.filter { it.end >= now && it.start < end }

    fun upcoming(windows: List<SolarTimes.Window>) = windows.filter { it.endMillis > now && it.startMillis < end }
    val daylight = upcoming(days.mapNotNull { day -> if (day.rise != null && day.set != null) SolarTimes.Window(day.rise, day.set) else null })
    val golden = upcoming(days.flatMap { listOfNotNull(it.solar?.morningGolden, it.solar?.eveningGolden) })
    val blue = upcoming(days.flatMap { listOfNotNull(it.solar?.morningBlue, it.solar?.eveningBlue) })
    val rise = days.mapNotNull { it.rise }.firstOrNull { it in now until end }
    val set = days.mapNotNull { it.set }.firstOrNull { it in now until end }
    if (days.all { it.rise == null && it.set == null && it.solar == null }) return

    fun degrees(millis: Long) = wrap((millis - midnight) * 360f / DAY_MS)
    // Only the coming 24 hours are painted, so the ring never shows times that have passed.
    fun spans(windows: List<SolarTimes.Window>) = windows.map {
        val from = maxOf(it.startMillis, now)
        Span(degrees(from), (minOf(it.endMillis, end) - from) * 360f / DAY_MS)
    }

    val sunriseLabel = stringResource(R.string.weather_detail_sunrise)
    val sunsetLabel = stringResource(R.string.weather_detail_sunset)
    val markers = buildList {
        if (rise != null) add(Marker(rise, degrees(rise), sunriseLabel, R.drawable.rounded_sunrise_24, DAY_COLOR))
        if (set != null) add(Marker(set, degrees(set), sunsetLabel, R.drawable.rounded_sunset_24, SUNSET_COLOR))
    }
    val eventArcs = windows.map { window ->
        val event = window.event
        val from = maxOf(window.start, now)
        val to = minOf(window.end, end - 1)
        // A peak outside the coming day sits at the nearest end of what is visible.
        val peak = window.peak.coerceIn(from, to)
        EventArc(
            start = from,
            end = to,
            peak = peak,
            span = Span(degrees(from), (to - from) * 360f / DAY_MS),
            peakDegrees = degrees(peak),
            label = event.name?.let { stringResource(event.titleRes, it) } ?: stringResource(event.titleRes),
            iconRes = event.kind.iconRes,
        )
    }
    val dial = Dial(spans(daylight), spans(golden), spans(blue), markers, eventArcs)

    val nowDegrees = degrees(now)
    val turn = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val moved by remember { derivedStateOf { minutesAhead(turn.value) != 0 } }
    var forward by remember { mutableStateOf(true) }
    LaunchedEffect(turn) {
        snapshotFlow { floor(turn.value / TICK_DEGREES).toInt() }.drop(1).collect {
            HapticUtil.performSliderHaptic(view)
            delay(TICK_GAP_MS)
        }
    }

    fun show(millis: Long) {
        HapticUtil.performVirtualKeyHaptic(view)
        val target = wrap(degrees(maxOf(millis, now)) - nowDegrees)
        val shortest = wrap(target - turn.value + 180f) - 180f
        forward = shortest > 0f
        scope.launch { turn.animateTo(turn.value + shortest, spring(stiffness = Spring.StiffnessLow)) }
    }

    fun range(window: SolarTimes.Window) = "${formatTime(context, window.startMillis)} – ${formatTime(context, window.endMillis)}"

    Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 440.dp).fillMaxWidth()) {
                    DialCanvas(
                        dial = dial,
                        nowDegrees = nowDegrees,
                        turn = { turn.value },
                        palette = palette,
                        modifier = Modifier
                            .matchParentSize()
                            .fadeSides(EDGE_FRACTION)
                            .progressiveSideBlur(14.dp, EDGE_FRACTION)
                            .pointerInput(Unit) {
                                detectRotation(
                                    onStart = { scope.launch { turn.stop() } },
                                    onTurn = { delta ->
                                        if (delta != 0f) forward = delta < 0f
                                        scope.launch { turn.snapTo(turn.value - delta) }
                                    },
                                    onFling = { velocity -> scope.launch { turn.animateDecay(-velocity, exponentialDecay(frictionMultiplier = 1.5f)) } },
                                )
                            },
                    )

                    DialReadout(dial, now, midnight, { turn.value }, { forward }, palette)
                }

                IconButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        forward = false
                        scope.launch {
                            turn.animateTo((turn.value / 360f).roundToInt() * 360f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    enabled = moved,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_schedule_24),
                        contentDescription = stringResource(R.string.sky_now),
                        tint = if (moved) palette.accent else palette.onBaseMuted.copy(alpha = 0.35f),
                    )
                }
                // Placeholder until the full screen view exists.
                IconButton(onClick = {}, enabled = false, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                    Icon(painterResource(R.drawable.rounded_fullscreen_24), contentDescription = null, tint = palette.onBaseMuted.copy(alpha = 0.35f))
                }
            }

            val morningGolden = upcoming(days.mapNotNull { it.solar?.morningGolden }).firstOrNull()
            val morningBlue = upcoming(days.mapNotNull { it.solar?.morningBlue }).firstOrNull()
            val eveningGolden = upcoming(days.mapNotNull { it.solar?.eveningGolden }).firstOrNull()
            val eveningBlue = upcoming(days.mapNotNull { it.solar?.eveningBlue }).firstOrNull()
            Row(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 18.dp).height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SunColumn(palette, Modifier.weight(1f).fillMaxHeight()) {
                    TimeButton(
                        R.string.weather_detail_sunrise, rise?.let { formatTime(context, it) }, R.drawable.rounded_sunrise_24, DAY_COLOR, palette,
                        rise?.let { { show(it) } },
                    )
                    TimeButton(
                        R.string.golden_hour, morningGolden?.let { range(it) }, null, GOLDEN_COLOR, palette,
                        morningGolden?.let { { show(it.startMillis) } },
                    )
                    TimeButton(
                        R.string.blue_hour, morningBlue?.let { range(it) }, null, BLUE_COLOR, palette,
                        morningBlue?.let { { show(it.startMillis) } },
                    )
                }
                SunColumn(palette, Modifier.weight(1f).fillMaxHeight()) {
                    TimeButton(
                        R.string.weather_detail_sunset, set?.let { formatTime(context, it) }, R.drawable.rounded_sunset_24, SUNSET_COLOR, palette,
                        set?.let { { show(it) } },
                    )
                    TimeButton(
                        R.string.golden_hour, eveningGolden?.let { range(it) }, null, GOLDEN_COLOR, palette,
                        eveningGolden?.let { { show(it.startMillis) } },
                    )
                    TimeButton(
                        R.string.blue_hour, eveningBlue?.let { range(it) }, null, BLUE_COLOR, palette,
                        eveningBlue?.let { { show(it.startMillis) } },
                    )
                }
            }
        }
    }
}

private fun sunDay(snapshot: WeatherSnapshot, location: WeatherLocation?, noon: Long, offset: Int): SunDay {
    fun sun(reported: Long?, morning: Boolean): Long? {
        if (offset == 0 && reported != null && WeatherTime.isToday(reported, noon)) return reported
        return if (location != null) {
            SolarTimes.timeAtElevation(noon, location.latitude, location.longitude, -0.833, morning)
        } else {
            reported?.let { it + offset * DAY_MS }
        }
    }
    return SunDay(
        rise = sun(snapshot.extras?.sunriseMillis, true),
        set = sun(snapshot.extras?.sunsetMillis, false),
        solar = location?.let { SolarTimes.forDay(noon, it.latitude, it.longitude) },
    )
}

// When an event can be seen from here; instant ones collapse to their own time.
private fun eventWindow(event: SkyEvent, location: WeatherLocation?): EventWindow? {
    val time = event.timeMillis
    val half = when (event.kind) {
        SkyEventKind.SOLAR_ECLIPSE -> SOLAR_ECLIPSE_HALF_MS
        SkyEventKind.LUNAR_ECLIPSE -> LUNAR_ECLIPSE_HALF_MS
        else -> 0L
    }
    val target = event.target
    if (event.kind != SkyEventKind.METEOR_SHOWER || target == null || location == null) {
        return EventWindow(event, time - half, time + half, time)
    }
    val sun = SkyTarget(SkyBody.SUN)
    fun altitude(body: SkyTarget, millis: Long) = SkyPositions.of(body, millis, location.latitude, location.longitude).altitude
    val visible = (time - 6 * HOUR_MS..time + 10 * HOUR_MS step SAMPLE_MS)
        .filter { altitude(sun, it) < DARK_SUN_ALTITUDE && altitude(target, it) > 0 }
    if (visible.isEmpty()) return null
    return EventWindow(event, visible.first(), visible.last(), visible.maxBy { altitude(target, it) })
}

private fun relativeDay(millis: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.DAY_IN_MILLIS).toString()

@Composable
private fun DialReadout(dial: Dial, now: Long, midnight: Long, turn: () -> Float, forward: () -> Boolean, palette: WeatherPalette) {
    val context = LocalContext.current
    // Turning backwards wraps to the far end of the window, so every position is still ahead of now.
    val minutes by remember { derivedStateOf { minutesAhead(turn()) } }
    val pointed = now + minutes * 60_000L
    val degrees = wrap((pointed - midnight) * 360f / DAY_MS)
    val phase = when {
        dial.blue.any { degrees in it } -> R.string.blue_hour
        dial.golden.any { degrees in it } -> R.string.golden_hour
        dial.daylight.any { degrees in it } -> R.string.day_dial_day
        else -> R.string.day_dial_night
    }
    val nearLabel = dial.markers.firstOrNull { abs(it.millis - pointed) <= MARKER_REACH_MS }?.label
        ?: dial.events.firstOrNull { pointed in it.start..it.end || abs(it.peak - pointed) <= MARKER_REACH_MS }?.label

    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = ARC_TOP + 76.dp, end = 16.dp, bottom = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val timeSize = with(LocalDensity.current) { 34.dp.toSp() }
        RollingClock(
            formatTime(context, pointed),
            palette.onBase,
            forward(),
            MaterialTheme.typography.headlineMedium.copy(fontSize = timeSize, lineHeight = timeSize * 1.2f, fontFeatureSettings = "tnum"),
            Modifier
                .background(palette.onBase.copy(alpha = 0.07f), CircleShape)
                .padding(horizontal = 20.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(18.dp))
        Text(relativeDay(pointed, now), color = palette.onBase, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(phase), color = palette.onBaseMuted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(nearLabel.orEmpty(), color = palette.accent, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, minLines = 1)
    }
}

private fun minutesAhead(degrees: Float): Int = (wrap(degrees) * 4f).roundToInt() % (24 * 60)

@Composable
private fun SunColumn(palette: WeatherPalette, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.background(palette.onBase.copy(alpha = 0.05f), MaterialTheme.shapes.extraLarge).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
private fun TimeButton(label: Int, time: String?, iconRes: Int?, color: Color, palette: WeatherPalette, onClick: (() -> Unit)?) {
    FilledTonalButton(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = palette.card, contentColor = palette.onBase, disabledContainerColor = palette.card),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        } else {
            Box(Modifier.size(12.dp).background(color, CircleShape))
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), color = palette.onBaseMuted, style = MaterialTheme.typography.labelMedium)
            Text(time ?: "—", color = palette.onBase, style = MaterialTheme.typography.titleSmall)
        }
    }
}

// Fades the ends of the arc out into the card.
private fun Modifier.fadeSides(fraction: Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.horizontalGradient(0f to Color.Transparent, fraction to Color.Black, 1f - fraction to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

// Splits the ring wherever its colour changes, and at the present moment.
private fun Dial.segments(nowDegrees: Float): List<Span> {
    val edges = (daylight + golden + blue)
        .flatMap { listOf(wrap(it.start), wrap(it.start + it.sweep)) }
        .plus(wrap(nowDegrees))
        .sorted()
        .fold(mutableListOf<Float>()) { kept, edge ->
            if (kept.isEmpty() || edge - kept.last() > MIN_SEGMENT) kept.add(edge)
            kept
        }
    return edges.indices.map { index ->
        val start = edges[index]
        val sweep = wrap(edges[(index + 1) % edges.size] - start)
        Span(start, if (edges.size == 1) 360f else sweep)
    }
}

// A slice of the ring with rounded ends, which stay round however short the slice is.
private fun DrawScope.segment(centre: Offset, radius: Float, band: Float, start: Float, sweep: Float, gap: Float, color: Color) {
    val length = Math.toRadians(sweep.toDouble()).toFloat() * radius - gap
    if (length <= 0f) return
    val corner = minOf(band, length) / 2f * 0.98f
    val inset = Math.toDegrees(((gap / 2f + corner) / radius).toDouble()).toFloat()
    val from = start + inset
    val span = (sweep - inset * 2f).coerceAtLeast(0.01f)
    val outer = radius + band / 2f - corner
    val inner = radius - band / 2f + corner
    val path = Path().apply {
        arcTo(Rect(centre, outer), from, span, true)
        arcTo(Rect(centre, inner), from + span, -span, false)
        close()
    }
    drawPath(path, color)
    drawPath(path, color, style = Stroke(corner * 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// Claims a drag only when it runs along the ring, so swipes across it still scroll the page.
private suspend fun PointerInputScope.detectRotation(onStart: () -> Unit, onTurn: (Float) -> Unit, onFling: (Float) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val radius = size.width * RADIUS_RATIO
        val centre = Offset(size.width / 2f, ARC_TOP.toPx() + radius)
        val arm = down.position - centre
        val distance = arm.getDistance()
        if (distance < radius - TOUCH_BELOW.toPx() || distance > radius + TOUCH_ABOVE.toPx()) return@awaitEachGesture

        fun angle(position: Offset) = Math.toDegrees(atan2(position.y - centre.y, position.x - centre.x).toDouble()).toFloat()

        var claimed = false
        while (!claimed) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            if (!change.pressed || change.isConsumed) return@awaitEachGesture
            val travel = change.position - down.position
            if (travel.getDistance() < viewConfiguration.touchSlop * 0.8f) continue
            val along = abs(arm.x * travel.y - arm.y * travel.x)
            val across = abs(arm.x * travel.x + arm.y * travel.y)
            if (along < across) return@awaitEachGesture
            change.consume()
            claimed = true
        }

        onStart()
        val tracker = VelocityTracker()
        var total = 0f
        var last = angle(down.position)
        drag(down.id) { change ->
            if (change.positionChange() != Offset.Zero) change.consume()
            val next = angle(change.position)
            val delta = wrap(next - last + 180f) - 180f
            last = next
            total += delta
            tracker.addPosition(change.uptimeMillis, Offset(total, 0f))
            onTurn(delta)
        }
        onFling(tracker.calculateVelocity().x)
    }
}

@Composable
private fun DialCanvas(dial: Dial, nowDegrees: Float, turn: () -> Float, palette: WeatherPalette, modifier: Modifier) {
    val painters = (dial.markers.map { it.iconRes } + dial.events.map { it.iconRes }).distinct().associateWith { painterResource(it) }

    Canvas(modifier) {
        val rotation = nowDegrees + turn()
        val band = RING_WIDTH.toPx()
        val radius = size.width * RADIUS_RATIO
        val center = Offset(size.width / 2f, ARC_TOP.toPx() + radius)

        fun polar(degrees: Float, distance: Float): Offset {
            val radians = Math.toRadians((degrees - rotation - 90f).toDouble())
            return center + Offset(cos(radians).toFloat() * distance, sin(radians).toFloat() * distance)
        }

        val track = palette.onBase.copy(alpha = 0.14f).compositeOver(palette.card)
        dial.segments(nowDegrees).forEach { span ->
            val middle = wrap(span.start + span.sweep / 2f)
            val color = when {
                dial.blue.any { middle in it } -> BLUE_COLOR
                dial.golden.any { middle in it } -> GOLDEN_COLOR
                dial.daylight.any { middle in it } -> DAY_COLOR
                else -> track
            }
            segment(center, radius, band, span.start - rotation - 90f, span.sweep, SEGMENT_GAP.toPx(), color)
        }

        for (half in 0 until 48) {
            val long = half % 2 == 0
            drawLine(
                palette.onBase.copy(alpha = if (long) 0.6f else 0.25f),
                polar(half * 7.5f, radius - band / 2f - 4.dp.toPx()),
                polar(half * 7.5f, radius - band / 2f - (if (long) 11.dp else 8.dp).toPx()),
                1.5.dp.toPx(),
                StrokeCap.Round,
            )
        }

        fun icon(iconRes: Int, at: Offset, side: Float, tint: Color) = translate(at.x - side / 2f, at.y - side / 2f) {
            with(painters.getValue(iconRes)) { draw(Size(side, side), colorFilter = ColorFilter.tint(tint)) }
        }

        val outer = radius + band / 2f + EVENT_GAP.toPx()
        dial.events.forEach { event ->
            drawArc(
                palette.accent,
                event.span.start - rotation - 90f,
                event.span.sweep,
                false,
                center - Offset(outer, outer),
                Size(outer * 2, outer * 2),
                style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
            val at = polar(event.peakDegrees, outer)
            drawCircle(palette.card, 12.dp.toPx(), at)
            drawCircle(palette.accent, 12.dp.toPx(), at, style = Stroke(2.dp.toPx()))
            icon(event.iconRes, at, 14.dp.toPx(), palette.accent)
        }

        dial.markers.forEach { marker ->
            val at = polar(marker.degrees, radius)
            drawCircle(marker.badge, 17.dp.toPx(), at)
            drawCircle(palette.card, 17.dp.toPx(), at, style = Stroke(2.dp.toPx()))
            icon(marker.iconRes, at, 24.dp.toPx(), if (marker.badge == SUNSET_COLOR) Color.White else Color(0xFF3A2600))
        }

        val present = polar(nowDegrees, radius)
        drawCircle(palette.card, 9.dp.toPx(), present)
        drawCircle(palette.accent, 6.dp.toPx(), present)

        val tip = Offset(center.x, center.y - radius + band / 2f + 2.dp.toPx())
        val wing = 6.dp.toPx()
        val pointer = Path().apply {
            moveTo(tip.x, tip.y - 4.dp.toPx())
            lineTo(tip.x - wing, tip.y + wing)
            lineTo(tip.x + wing, tip.y + wing)
            close()
        }
        drawPath(pointer, palette.onBase)
    }
}
