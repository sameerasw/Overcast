package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.text.format.DateUtils
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherIcon
import com.sameerasw.overcast.ui.modifiers.progressiveSideBlur
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.SolarTimes
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.ui.activities.SkyViewfinderActivity
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.WeatherUnits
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
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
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
private const val EDGE_FRACTION = 0.16f
private val EDGE_BLUR = 8.dp
private val READOUT_TOP = ARC_TOP + 76.dp
private val READOUT_WIDTH = 320.dp
private val CIRCLE_MARGIN = 44.dp
private val TOP_BAR = 64.dp
private val CARD_CORNER = 28.dp
private val WIDE_CONTROLS = 80.dp
private val WIDE_ARC_TOP = 48.dp
private val HEADER_ARC_GAP = 40.dp
private val READOUT_GAP = 84.dp
private val WIDE_READOUT_GAP = 40.dp
private val TICK_ROOM = 14.dp
private const val MIN_READOUT_SCALE = 0.4f
private const val ANCHOR_STAGE = "stage"
private const val ANCHOR_NOW = "now"
private const val ANCHOR_EXPAND = "expand"
private const val ANCHOR_BUTTONS = "buttons"
private const val WIDE_PANEL_FRACTION = 0.45f
private const val BACK_SHRINK = 0.3f

private class Span(val start: Float, val sweep: Float) {
    operator fun contains(degrees: Float) = wrap(degrees - start) <= sweep
}

private class Marker(val millis: Long, val degrees: Float, val label: String, val iconRes: Int, val badge: Color)

private class EventWindow(val event: SkyEvent, val start: Long, val end: Long, val peak: Long)

private class EventArc(
    val event: SkyEvent,
    val start: Long,
    val end: Long,
    val peak: Long,
    val span: Span,
    val peakDegrees: Float,
    val label: String,
    val iconRes: Int,
)

private class Dial(
    val daylight: List<Span>,
    val golden: List<Span>,
    val blue: List<Span>,
    val markers: List<Marker>,
    val events: List<EventArc>,
)

private class SunDay(val rise: Long?, val set: Long?, val solar: SolarTimes.Day?)

private class DialModel(
    val dial: Dial,
    val now: Long,
    val midnight: Long,
    val rise: Long?,
    val set: Long?,
    val morningGolden: SolarTimes.Window?,
    val morningBlue: SolarTimes.Window?,
    val eveningGolden: SolarTimes.Window?,
    val eveningBlue: SolarTimes.Window?,
    val location: WeatherLocation?,
) {
    fun degrees(millis: Long) = wrap((millis - midnight) * 360f / DAY_MS)
    val nowDegrees get() = degrees(now)
}

private class DialGeometry(val centre: Offset, val radius: Float)

private typealias DialShape = Density.(Size) -> DialGeometry

private fun Density.cardGeometry(size: Size): DialGeometry {
    val radius = size.width * RADIUS_RATIO
    return DialGeometry(Offset(size.width / 2f, ARC_TOP.toPx() + radius), radius)
}

private fun wrap(degrees: Float) = ((degrees % 360f) + 360f) % 360f

@Composable
private fun rememberDialModel(snapshot: WeatherSnapshot, now: Long): DialModel? {
    val context = LocalContext.current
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
    if (days.all { it.rise == null && it.set == null && it.solar == null }) return null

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
            event = event,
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

    return DialModel(
        dial = dial,
        now = now,
        midnight = midnight,
        rise = rise,
        set = set,
        morningGolden = upcoming(days.mapNotNull { it.solar?.morningGolden }).firstOrNull(),
        morningBlue = upcoming(days.mapNotNull { it.solar?.morningBlue }).firstOrNull(),
        eveningGolden = upcoming(days.mapNotNull { it.solar?.eveningGolden }).firstOrNull(),
        eveningBlue = upcoming(days.mapNotNull { it.solar?.eveningBlue }).firstOrNull(),
        location = location,
    )
}

@Composable
internal fun DayDialCard(snapshot: WeatherSnapshot, now: Long, palette: WeatherPalette) {
    val model = rememberDialModel(snapshot, now) ?: return
    val view = LocalView.current
    val host = LocalMapFullscreenHost.current
    val localTurn = remember { Animatable(0f) }
    val turn = host?.dialTurn ?: localTurn
    val scope = rememberCoroutineScope()
    var forward by remember { mutableStateOf(true) }
    val away = host?.dialShown == true

    LaunchedEffect(host, snapshot, now) {
        host?.dialData = snapshot to now
    }
    val detent = rememberDialDetent(turn)
    DialHaptics(turn) { host?.dialFullscreen != true && !detent.holding }

    Surface(color = palette.card, shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().graphicsLayer { alpha = if (away) 0f else 1f }, contentAlignment = Alignment.TopCenter) {
                Box(
                    Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .dialAnchor(host, ANCHOR_STAGE),
                ) {
                    DialCanvas(
                        dial = model.dial,
                        nowDegrees = model.nowDegrees,
                        turn = { turn.value },
                        geometry = { cardGeometry(it) },
                        palette = palette,
                        modifier = Modifier
                            .matchParentSize()
                            .rotatesDial(detent, { cardGeometry(it) }) { forward = it }
                            .fadeSides(EDGE_FRACTION) { 1f }
                            .progressiveSideBlur(EDGE_BLUR, EDGE_FRACTION),
                    )
                    DialSlider(model, turn, Modifier.matchParentSize())

                    DialReadout(
                        model,
                        { turn.value },
                        { forward },
                        palette,
                        Modifier.fillMaxWidth().padding(start = 16.dp, top = READOUT_TOP, end = 16.dp, bottom = 20.dp),
                    )
                }

                NowButton(turn, palette, Modifier.align(Alignment.TopStart).padding(8.dp).dialAnchor(host, ANCHOR_NOW)) { forward = false }
                IconButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        host?.dialFullscreen = true
                    },
                    enabled = host != null,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).dialAnchor(host, ANCHOR_EXPAND),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_fullscreen_24),
                        contentDescription = stringResource(R.string.day_dial_fullscreen),
                        tint = palette.accent,
                    )
                }
            }

            DialButtons(
                model,
                turn,
                palette,
                Modifier
                    .graphicsLayer { alpha = if (away) 0f else 1f }
                    .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
                    .dialAnchor(host, ANCHOR_BUTTONS),
            ) { forward = it }
        }
    }
}

@Composable
internal fun FullscreenDialOverlay(host: MapFullscreenHost, units: WeatherUnits, palette: WeatherPalette) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (host.dialFullscreen) 1f else 0f) }
    var zoomedOut by rememberSaveable { mutableStateOf(true) }
    val zoom = remember { Animatable(if (zoomedOut) 1f else 0f) }
    var forward by remember { mutableStateOf(true) }

    LaunchedEffect(host.dialFullscreen) {
        if (host.dialFullscreen) {
            host.dialShown = true
            progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f))
        } else if (host.dialShown) {
            progress.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f))
            host.dialShown = false
            zoomedOut = true
            zoom.snapTo(1f)
        }
    }
    LaunchedEffect(zoomedOut) {
        zoom.animateTo(if (zoomedOut) 1f else 0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow))
    }

    PredictiveBackHandler(enabled = host.dialFullscreen) { events ->
        try {
            events.collect { event -> progress.snapTo(1f - event.progress * BACK_SHRINK) }
            host.dialFullscreen = false
        } catch (e: CancellationException) {
            scope.launch { progress.animateTo(1f) }
            throw e
        }
    }

    if (!host.dialShown) return
    val (snapshot, now) = host.dialData ?: return
    val model = rememberDialModel(snapshot, now) ?: return
    val turn = host.dialTurn
    val detent = rememberDialDetent(turn)
    DialHaptics(turn) { !detent.holding }

    val origin = remember { mutableStateOf(Offset.Zero) }
    var controlsHeight by remember { mutableIntStateOf(0) }
    var headerHeight by remember { mutableIntStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin.value = it.positionInRoot() }) {
        val fullWidth = constraints.maxWidth.toFloat()
        val fullHeight = constraints.maxHeight.toFloat()
        val wide = fullWidth > fullHeight
        val widthDp = maxWidth
        val side = if (wide) widthDp * WIDE_PANEL_FRACTION else 0.dp
        val statusTop = WindowInsets.statusBars.getTop(LocalDensity.current)

        // Where the dial sits once expanded: a large arc, or the whole circle when zoomed out.
        fun Density.fullGeometry(): Pair<DialGeometry, DialGeometry> {
            val width = fullWidth - side.toPx()
            val height = fullHeight - if (wide) WIDE_CONTROLS.toPx() else controlsHeight.toFloat()
            val arcRadius = minOf(width * 0.95f, height * 1.1f)
            val header = headerHeight.toFloat()
            val arcTop = statusTop + if (wide) {
                maxOf(WIDE_ARC_TOP.toPx(), header + HEADER_ARC_GAP.toPx())
            } else {
                maxOf(header + HEADER_ARC_GAP.toPx(), (height - statusTop) * 0.22f)
            }
            val arc = DialGeometry(Offset(width / 2f, arcTop + arcRadius), arcRadius)
            val margin = CIRCLE_MARGIN.toPx()
            val top = statusTop + if (wide) header else maxOf(TOP_BAR.toPx(), header)
            val circleRadius = maxOf(minOf(width / 2f, (height - top) / 2f) - margin, margin)
            val circle = DialGeometry(Offset(width / 2f, top + (height - top) / 2f), circleRadius)
            return arc to circle
        }

        val geometry: DialShape = { size ->
            val from = cardGeometry(size)
            val (arc, circle) = fullGeometry()
            val z = zoom.value
            val p = progress.value
            DialGeometry(
                lerp(from.centre, lerp(arc.centre, circle.centre, z), p),
                lerp(from.radius, lerp(arc.radius, circle.radius, z), p),
            )
        }
        val latestGeometry by rememberUpdatedState(geometry)
        val edges = (1f - zoom.value * progress.value).coerceIn(0f, 1f)
        val background = palette.card.compositeOver(palette.base)

        Box(
            Modifier
                .layout { measurable, limits ->
                    val p = progress.value.coerceIn(0f, 1f)
                    val from = host.dialAnchors[ANCHOR_STAGE] ?: Rect.Zero
                    val left = lerp(from.left - origin.value.x, 0f, p)
                    val top = lerp(from.top - origin.value.y, 0f, p)
                    val width = lerp(from.width, limits.maxWidth.toFloat(), p).roundToInt().coerceAtLeast(1)
                    val height = lerp(from.height, limits.maxHeight.toFloat(), p).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(limits.maxWidth, limits.maxHeight) { placeable.place(left.roundToInt(), top.roundToInt()) }
                }
                .graphicsLayer {
                    val corner = lerp(CARD_CORNER.toPx(), 0f, progress.value.coerceIn(0f, 1f))
                    shape = RoundedCornerShape(topStart = corner, topEnd = corner)
                    clip = true
                }
                .background(background)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            DialCanvas(
                dial = model.dial,
                nowDegrees = model.nowDegrees,
                turn = { turn.value },
                geometry = geometry,
                palette = palette,
                modifier = Modifier
                    .fillMaxSize()
                    .rotatesDial(detent, { latestGeometry(it) }) { forward = it }
                    .fadeSides(EDGE_FRACTION) { edges }
                    .progressiveSideBlur(EDGE_BLUR * edges, EDGE_FRACTION),
            )
            DialSlider(model, turn, Modifier.fillMaxSize())

            DialReadout(
                model,
                { turn.value },
                { forward },
                palette,
                Modifier.layout { measurable, limits ->
                    val placeable = measurable.measure(Constraints(maxWidth = minOf(limits.maxWidth, READOUT_WIDTH.roundToPx())))
                    val size = Size(limits.maxWidth.toFloat(), limits.maxHeight.toFloat())
                    val centre = geometry(size).centre
                    val (arc, circle) = fullGeometry()
                    val width = placeable.width.toFloat()
                    val height = placeable.height.toFloat()

                    // Shrinks to whatever room the dial leaves, so large text never runs into the ring or off screen.
                    val arcY = arc.centre.y - arc.radius + (if (wide) WIDE_READOUT_GAP else READOUT_GAP).toPx()
                    val arcRoom = fullHeight - (if (wide) WIDE_CONTROLS.toPx() else controlsHeight.toFloat()) - arcY
                    val arcScale = minOf(1.2f, arcRoom / height).coerceAtLeast(MIN_READOUT_SCALE)
                    val inner = circle.radius - (RING_WIDTH / 2 + TICK_ROOM).toPx()
                    val circleScale = minOf(1f, inner * 2f / hypot(width, height)).coerceAtLeast(MIN_READOUT_SCALE)

                    val z = zoom.value
                    val p = progress.value
                    val y = lerp(READOUT_TOP.toPx(), lerp(arcY, circle.centre.y - height / 2f, z), p)
                    layout(limits.maxWidth, limits.maxHeight) {
                        placeable.placeWithLayer((centre.x - width / 2f).roundToInt(), y.roundToInt()) {
                            val scale = lerp(1f, lerp(arcScale, circleScale, z), p)
                            scaleX = scale
                            scaleY = scale
                            transformOrigin = TransformOrigin(0.5f, 0.5f * (z * p).coerceIn(0f, 1f))
                        }
                    }
                },
            )
        }

        // Kept outside the dial's clip, so the pieces shared with the card can travel from where they sit there.
        val fade = { (progress.value * 2f - 1f).coerceIn(0f, 1f) }
        val settled by remember { derivedStateOf { progress.value >= 0.999f } }
        Box(Modifier.fillMaxSize().zIndex(1f)) {
            DialWeather(
                snapshot,
                now,
                units,
                { turn.value },
                { forward },
                palette,
                Modifier
                    .align(Alignment.TopStart)
                    .width(widthDp - side)
                    .graphicsLayer { alpha = fade() }
                    .statusBarsPadding()
                    .onSizeChanged { headerHeight = it.height }
                    .padding(start = 64.dp, top = 8.dp, end = 64.dp, bottom = 8.dp),
            )
            NowButton(
                turn,
                palette,
                Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .travelsFrom({ host.dialAnchors[ANCHOR_NOW] }, { progress.value }),
            ) { forward = false }
            IconButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    host.dialFullscreen = false
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .travelsFrom({ host.dialAnchors[ANCHOR_EXPAND] }, { progress.value }),
            ) {
                Icon(
                    painterResource(R.drawable.rounded_fullscreen_24),
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.graphicsLayer { alpha = 1f - progress.value.coerceIn(0f, 1f) },
                )
                Icon(
                    painterResource(R.drawable.rounded_fullscreen_exit_24),
                    contentDescription = stringResource(R.string.day_dial_exit_fullscreen),
                    tint = palette.accent,
                    modifier = Modifier.graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) },
                )
            }

            val zoomButton = @Composable {
                FilledTonalIconButton(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        zoomedOut = !zoomedOut
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = palette.onBase.copy(alpha = 0.1f),
                        contentColor = palette.onBase,
                    ),
                    modifier = Modifier.graphicsLayer { alpha = fade() }.size(width = 72.dp, height = 56.dp),
                ) {
                    Icon(
                        painterResource(if (zoomedOut) R.drawable.rounded_zoom_in_24 else R.drawable.rounded_zoom_out_24),
                        contentDescription = stringResource(if (zoomedOut) R.string.day_dial_zoom_in else R.string.day_dial_zoom_out),
                    )
                }
            }
            val buttons = Modifier.travelsFrom({ host.dialAnchors[ANCHOR_BUTTONS] }, { progress.value }, resize = true)

            if (wide) {
                Box(Modifier.align(Alignment.BottomStart).width(widthDp - side).navigationBarsPadding().padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
                    zoomButton()
                }
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .width(side)
                        .fillMaxHeight()
                        .drawBehind { drawRect(background, alpha = fade()) }
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(top = TOP_BAR, end = 16.dp, bottom = 16.dp)
                        // Scrolling clips, so it waits until the buttons have arrived.
                        .then(if (settled) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    verticalArrangement = Arrangement.Center,
                ) {
                    DialButtons(model, turn, palette, buttons) { forward = it }
                }
            } else {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .onSizeChanged { controlsHeight = it.height }
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DialButtons(model, turn, palette, buttons) { forward = it }
                    zoomButton()
                }
            }
        }
    }
}

private fun Modifier.dialAnchor(host: MapFullscreenHost?, key: String): Modifier = onGloballyPositioned {
    host?.dialAnchors?.set(key, Rect(it.positionInRoot(), it.size.toSize()))
}

// Starts over the matching piece on the card and settles into its own place as progress reaches 1. With resize the
// content is laid out again at each width rather than scaled, so it matches the card exactly when it lands. The space
// it takes stays that of the final layout, which keeps everything around it still.
@Composable
private fun Modifier.travelsFrom(from: () -> Rect?, progress: () -> Float, resize: Boolean = false): Modifier {
    var slot by remember { mutableStateOf(Offset.Unspecified) }
    return onGloballyPositioned { slot = it.positionInRoot() }.layout { measurable, limits ->
        val start = from()
        val p = progress().coerceIn(0f, 1f)
        val placeable = measurable.measure(
            if (resize && start != null) {
                val width = lerp(start.width, limits.maxWidth.toFloat(), p).roundToInt()
                limits.copy(minWidth = width, maxWidth = width)
            } else {
                limits
            },
        )
        val width = if (resize) limits.maxWidth else placeable.width
        val height = if (resize) measurable.minIntrinsicHeight(limits.maxWidth) else placeable.height
        layout(width, height) {
            if (start != null && slot != Offset.Unspecified) {
                placeable.place(
                    lerp(start.left - slot.x, 0f, p).roundToInt(),
                    lerp(start.top - slot.y, 0f, p).roundToInt(),
                )
            } else {
                placeable.place(0, 0)
            }
        }
    }
}

@Composable
private fun DialHaptics(turn: Animatable<Float, AnimationVector1D>, enabled: () -> Boolean) {
    val view = LocalView.current
    val active by rememberUpdatedState(enabled)
    LaunchedEffect(turn) {
        snapshotFlow { floor(turn.value / TICK_DEGREES).toInt() }.drop(1).collect {
            if (active()) HapticUtil.performSliderHaptic(view)
            delay(TICK_GAP_MS)
        }
    }
}

private fun Modifier.rotatesDial(
    detent: DialDetent,
    geometry: DialShape,
    onDirection: (Boolean) -> Unit,
): Modifier = pointerInput(detent) {
    detectRotation(
        geometry = geometry,
        onStart = { detent.start() },
        onTurn = { delta ->
            if (delta != 0f) onDirection(delta < 0f)
            detent.drag(-delta)
        },
        onFling = { velocity -> detent.end(-velocity) },
    )
}

@Composable
private fun rememberDialDetent(turn: Animatable<Float, AnimationVector1D>): DialDetent {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(turn) { DialDetent(context, scope, turn) }
}

@Composable
private fun NowButton(turn: Animatable<Float, AnimationVector1D>, palette: WeatherPalette, modifier: Modifier, onReturn: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val moved by remember(turn) { derivedStateOf { minutesAhead(turn.value) != 0 } }
    IconButton(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onReturn()
            scope.launch { turn.animateTo((turn.value / 360f).roundToInt() * 360f, spring(stiffness = Spring.StiffnessMediumLow)) }
        },
        enabled = moved,
        modifier = modifier,
    ) {
        Icon(
            painterResource(R.drawable.rounded_schedule_24),
            contentDescription = stringResource(R.string.sky_now),
            tint = if (moved) palette.accent else palette.onBaseMuted.copy(alpha = 0.35f),
        )
    }
}

@Composable
private fun DialButtons(
    model: DialModel,
    turn: Animatable<Float, AnimationVector1D>,
    palette: WeatherPalette,
    modifier: Modifier,
    onDirection: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    fun show(millis: Long) {
        HapticUtil.performVirtualKeyHaptic(view)
        val target = wrap(model.degrees(maxOf(millis, model.now)) - model.nowDegrees)
        val shortest = wrap(target - turn.value + 180f) - 180f
        onDirection(shortest > 0f)
        scope.launch { turn.animateTo(turn.value + shortest, spring(stiffness = Spring.StiffnessLow)) }
    }

    fun range(window: SolarTimes.Window) = "${formatTime(context, window.startMillis)} – ${formatTime(context, window.endMillis)}"

    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SunColumn(palette, Modifier.weight(1f).fillMaxHeight()) {
            TimeButton(
                R.string.weather_detail_sunrise, model.rise?.let { formatTime(context, it) }, R.drawable.rounded_sunrise_24, DAY_COLOR, palette,
                model.rise?.let { { show(it) } },
            )
            TimeButton(
                R.string.golden_hour, model.morningGolden?.let { range(it) }, null, GOLDEN_COLOR, palette,
                model.morningGolden?.let { { show(it.startMillis) } },
            )
            TimeButton(
                R.string.blue_hour, model.morningBlue?.let { range(it) }, null, BLUE_COLOR, palette,
                model.morningBlue?.let { { show(it.startMillis) } },
            )
        }
        SunColumn(palette, Modifier.weight(1f).fillMaxHeight()) {
            TimeButton(
                R.string.weather_detail_sunset, model.set?.let { formatTime(context, it) }, R.drawable.rounded_sunset_24, SUNSET_COLOR, palette,
                model.set?.let { { show(it) } },
            )
            TimeButton(
                R.string.golden_hour, model.eveningGolden?.let { range(it) }, null, GOLDEN_COLOR, palette,
                model.eveningGolden?.let { { show(it.startMillis) } },
            )
            TimeButton(
                R.string.blue_hour, model.eveningBlue?.let { range(it) }, null, BLUE_COLOR, palette,
                model.eveningBlue?.let { { show(it.startMillis) } },
            )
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

private fun Dial.phaseAt(degrees: Float): Int = when {
    blue.any { degrees in it } -> R.string.blue_hour
    golden.any { degrees in it } -> R.string.golden_hour
    daylight.any { degrees in it } -> R.string.day_dial_day
    else -> R.string.day_dial_night
}

private fun Dial.markerAt(millis: Long): Marker? = markers.firstOrNull { abs(it.millis - millis) <= MARKER_REACH_MS }

private fun Dial.eventAt(millis: Long): EventArc? = events.firstOrNull { millis in it.start..it.end || abs(it.peak - millis) <= MARKER_REACH_MS }

// The ring takes its own drags, so this only gives screen readers a slider in half-hour steps.
@Composable
private fun DialSlider(model: DialModel, turn: Animatable<Float, AnimationVector1D>, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val title = stringResource(R.string.section_sun)
    val minutes by remember(turn) { derivedStateOf { minutesAhead(turn.value) } }
    val pointed = model.now + minutes * 60_000L
    val shown = listOfNotNull(
        formatTime(context, pointed),
        relativeDay(pointed, model.now),
        stringResource(model.dial.phaseAt(model.degrees(pointed))),
        model.dial.markerAt(pointed)?.label ?: model.dial.eventAt(pointed)?.label,
    ).joinToString(", ")
    Box(
        modifier.semantics {
            contentDescription = title
            stateDescription = shown
            progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), 0f..DAY_MINUTES.toFloat(), DAY_MINUTES / DIAL_STEP_MINUTES - 1)
            setProgress { target ->
                scope.launch { turn.snapTo(turnFor(target.roundToInt(), turn.value)) }
                true
            }
        },
    )
}

@Composable
private fun DialReadout(model: DialModel, turn: () -> Float, forward: () -> Boolean, palette: WeatherPalette, modifier: Modifier) {
    val dial = model.dial
    val now = model.now
    val context = LocalContext.current
    // Turning backwards wraps to the far end of the window, so every position is still ahead of now.
    val minutes by remember { derivedStateOf { minutesAhead(turn()) } }
    val pointed = now + minutes * 60_000L
    val degrees = model.degrees(pointed)
    val phase = dial.phaseAt(degrees)
    val nearMarker = dial.markerAt(pointed)
    val nearEvent = if (nearMarker != null) null else dial.eventAt(pointed)
    val view = LocalView.current

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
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
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            if (nearEvent != null) {
                val target = nearEvent.event.target.takeIf { model.location != null }
                val opens = target != null || nearEvent.event.searchable
                AssistChip(
                    onClick = {
                        HapticUtil.performVirtualKeyHaptic(view)
                        if (target != null) SkyViewfinderActivity.open(context, SkyPick.Event(nearEvent.event)) else searchSkyEvent(context, nearEvent.label, nearEvent.event)
                    },
                    enabled = opens,
                    label = { Text(nearEvent.label) },
                    trailingIcon = if (opens) {
                        { Icon(painterResource(R.drawable.rounded_chevron_right_24), contentDescription = null, Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    colors = AssistChipDefaults.assistChipColors(labelColor = palette.accent, trailingIconContentColor = palette.accent),
                )
            } else {
                Text(nearMarker?.label.orEmpty(), color = palette.accent, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

// The forecast for whatever time the dial points at.
@Composable
private fun DialWeather(snapshot: WeatherSnapshot, now: Long, units: WeatherUnits, turn: () -> Float, forward: () -> Boolean, palette: WeatherPalette, modifier: Modifier) {
    val context = LocalContext.current
    val minutes by remember { derivedStateOf { minutesAhead(turn()) } }
    val pointed = now + minutes * 60_000L
    val hour = if (minutes == 0) null else snapshot.hourly.lastOrNull { it.timeMillis <= pointed }?.takeIf { pointed - it.timeMillis < HOUR_MS }
    val known = minutes == 0 || hour != null
    val condition = hour?.condition ?: snapshot.condition

    Column(modifier.spokenTogether().graphicsLayer { if (!known) alpha = 0f }, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WeatherIcon(condition, hour?.isDay ?: snapshot.isDay, palette.accent, Modifier.size(32.dp))
            RollingClock(
                WeatherFormat.temperature(hour?.tempC ?: snapshot.tempC, units.temperature),
                palette.onBase,
                forward(),
                MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                Modifier,
            )
        }
        Text(conditionLabel(context, condition), color = palette.onBaseMuted, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

private const val DAY_MINUTES = 24 * 60
private const val DIAL_STEP_MINUTES = 30

internal fun minutesAhead(degrees: Float): Int = (wrap(degrees) * 4f).roundToInt() % DAY_MINUTES

// Stays within the turn the dial is already on, so it never spins through whole days to get there.
internal fun turnFor(minutes: Int, turn: Float): Float = floor(turn / 360f) * 360f + minutes.coerceIn(0, DAY_MINUTES - 1) / 4f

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
private fun Modifier.fadeSides(fraction: Float, strength: () -> Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val edge = Color.Black.copy(alpha = 1f - strength())
        drawRect(
            Brush.horizontalGradient(0f to edge, fraction to Color.Black, 1f - fraction to Color.Black, 1f to edge),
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
private suspend fun PointerInputScope.detectRotation(geometry: DialShape, onStart: () -> Unit, onTurn: (Float) -> Unit, onFling: (Float) -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val dial = geometry(size.toSize())
        val radius = dial.radius
        val centre = dial.centre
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
private fun DialCanvas(dial: Dial, nowDegrees: Float, turn: () -> Float, geometry: DialShape, palette: WeatherPalette, modifier: Modifier) {
    val painters = (dial.markers.map { it.iconRes } + dial.events.map { it.iconRes }).distinct().associateWith { painterResource(it) }

    Canvas(modifier) {
        val rotation = nowDegrees + turn()
        val band = RING_WIDTH.toPx()
        val shape = geometry(size)
        val radius = shape.radius
        val center = shape.centre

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
