package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.Surface as DisplaySurface
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sameerasw.overcast.R
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.effects.DeviceWeatherHaptics
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.sky.Constellation
import com.sameerasw.overcast.weather.sky.Constellations
import com.sameerasw.overcast.weather.sky.SkyBody
import com.sameerasw.overcast.weather.sky.SkyEvent
import com.sameerasw.overcast.weather.sky.SkyEventKind
import com.sameerasw.overcast.weather.sky.SkyEvents
import com.sameerasw.overcast.weather.sky.SkyPosition
import com.sameerasw.overcast.weather.sky.SkyPositions
import com.sameerasw.overcast.weather.sky.SkyTarget
import com.sameerasw.overcast.weather.sky.SkyWeather
import com.sameerasw.overcast.weather.sky.StarCatalog
import com.sameerasw.overcast.weather.sky.skyWeatherAt
import java.util.Calendar
import java.util.Date
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOUR_MS = 60 * 60_000L
private const val STEP_MS = 10 * 60_000L
private const val DARK_SUN_ALTITUDE = -6.0
private const val VERTICAL_FOV = 68.0
private const val FIELD_WIDTH = 48
private const val SENSOR_SMOOTHING = 0.2f
private const val AIM_RANGE = 90.0
private const val AIM_TICK_MS = 500L
private const val AURORA_HALF_SPAN = 40.0
private const val GLOW_STRENGTH = 0.65f
private const val BACK_SCALE = 0.1f
private const val ENTER_SCALE = 0.08f
private const val HIDDEN_EYE_ALPHA = 0.5f
private val GROUP_OUTER_CORNER = 20.dp
private val GROUP_INNER_CORNER = 4.dp
private const val MOON_DISC_DP = 22
private const val EVENT_REACH_MS = 12 * HOUR_MS
private const val TAP_REACH_DEGREES = 7.0
private const val FIGURES_ALPHA = 0.28f
private const val FIGURE_REVEAL_MS = 450
private val FIGURE_COLOR = Color(0xFF8FB8FF)
private const val MOON_THROUGH_CLOUD = 0.35f
private const val SKY_WEATHER_STEP_MS = 5 * 60_000L
private const val WEATHER_FADE_MS = 700
private val SUN_COLOR = Color(0xFFFFC400)
private val MOON_COLOR = Color(0xFFFFFFFF)
private val AURORA_COLOR = Color(0xFF33FF8A)
private val METEOR_COLOR = Color(0xFF00E5FF)
private val ZENITH_COLOR = Color(0xFF000003)
private val NIGHT_SHINE = Color(0xFF9FB0CC)
private val MOON_SHADE = Color(0xFF0B1430)
private val COMPASS = listOf(
    R.string.compass_n, R.string.compass_ne, R.string.compass_e, R.string.compass_se,
    R.string.compass_s, R.string.compass_sw, R.string.compass_w, R.string.compass_nw,
)

/** What the viewfinder is asked to find. */
internal sealed interface SkyPick {
    data object All : SkyPick
    data object Moon : SkyPick
    data object Stars : SkyPick
    class Event(val event: SkyEvent) : SkyPick
}

internal val SkyPick.key: String get() = if (this is SkyPick.Event) event.key else toString()

private val SkyPick.target: SkyTarget?
    get() = when (this) {
        SkyPick.All, SkyPick.Stars -> null
        SkyPick.Moon -> SkyTarget(SkyBody.MOON)
        is SkyPick.Event -> event.target
    }

private val SkyPick.iconRes: Int
    get() = when (this) {
        SkyPick.All -> R.drawable.rounded_explore_24
        SkyPick.Moon -> R.drawable.rounded_bedtime_24
        SkyPick.Stars -> R.drawable.round_star_24
        is SkyPick.Event -> event.kind.iconRes
    }

@Composable
private fun pickTitle(pick: SkyPick): String = when (pick) {
    SkyPick.All -> stringResource(R.string.sky_pick_all)
    SkyPick.Moon -> stringResource(R.string.weather_detail_moon)
    SkyPick.Stars -> stringResource(R.string.sky_pick_stars)
    is SkyPick.Event -> skyEventTitle(pick.event)
}

private class SkyTimeline(val times: List<Long>, val path: List<SkyPosition>, val initial: Int, val peak: Int?)

private class SkyMark(val body: SkyBody, val position: SkyPosition, val label: String? = null)

private class SkyScene(val sun: SkyPosition, val moon: SkyPosition, val starTurn: FloatArray, val moonPhase: Double)

private class StarLayer(val field: StarField, val figures: Constellations, val painter: FigurePainter)

private class Orientation(val matrix: FloatArray, val needsCalibration: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SkyViewScreen(
    initialKey: String,
    location: WeatherLocation,
    snapshot: WeatherSnapshot,
    simulatedWeather: SkyWeather?,
    timeOffset: Long,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val opened = rememberSaveable { System.currentTimeMillis() + timeOffset }
    // The weather stays that of the real hour when only the time of day is simulated.
    val weatherAt: (Long) -> SkyWeather = { simulatedWeather ?: snapshot.skyWeatherAt(it - timeOffset) }
    val auroraKp by rememberAuroraForecast(location)
    val events = remember(snapshot, location, auroraKp) { SkyEvents.upcoming(context, snapshot, location.latitude, auroraKp, opened) }
    val picks = remember(events) { skyPicks(initialKey, events, opened) }
    var pickKey by rememberSaveable { mutableStateOf(initialKey) }
    val pick = picks.firstOrNull { it.key == pickKey } ?: SkyPick.All
    val target = pick.target
    val event = (pick as? SkyPick.Event)?.event
    val timeline = remember(pick, location, snapshot) { skyTimeline(pick, location, opened, weatherAt) }
    var index by rememberSaveable(pick.key) { mutableIntStateOf(timeline.initial) }
    val selected = index.coerceIn(timeline.times.indices)
    val live = event == null && selected == 0
    val now by rememberSecondClock(live, timeOffset)
    val moment = if (live) now else timeline.times[selected]
    val moves = timeline.times.size > 1
    val glide = remember(pick.key) { Animatable(selected.toFloat()) }
    LaunchedEffect(glide, selected) {
        if (CompatibilityMode.reducedMotion) glide.snapTo(selected.toFloat()) else glide.animateTo(selected.toFloat(), spring(stiffness = Spring.StiffnessMediumLow))
    }
    // The time shown keeps to the steps while the sky glides between them, starting from the live moment when there is one.
    val skyMoment = if (glide.value < 1f && moves) {
        val from = if (event == null) now else timeline.times[0]
        from + ((timeline.times[1] - from) * glide.value.coerceAtLeast(0f)).toLong()
    } else {
        timeline.times[0] + (glide.value * STEP_MS).toLong()
    }
    val declination = remember(location) {
        GeomagneticField(location.latitude.toFloat(), location.longitude.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble()
    }
    val scene = remember(skyMoment, location, declination) {
        SkyScene(
            sun = SkyPositions.of(SkyTarget(SkyBody.SUN), skyMoment, location.latitude, location.longitude),
            moon = SkyPositions.of(SkyTarget(SkyBody.MOON), skyMoment, location.latitude, location.longitude),
            starTurn = SkyPositions.starTurn(skyMoment, location.latitude, location.longitude, declination),
            moonPhase = SkyPositions.moonPhase(skyMoment),
        )
    }
    val focus = target?.let { SkyMark(it.body, SkyPositions.of(it, skyMoment, location.latitude, location.longitude)) }
    val marks = when {
        focus != null -> listOf(focus)
        pick == SkyPick.All -> buildList {
            add(SkyMark(SkyBody.SUN, scene.sun))
            add(SkyMark(SkyBody.MOON, scene.moon, stringResource(R.string.weather_detail_moon)))
            events.forEach { nearby ->
                val body = nearby.target?.takeIf { it.body == SkyBody.RADIANT || it.body == SkyBody.POLE } ?: return@forEach
                if (abs(nearby.timeMillis - skyMoment) > EVENT_REACH_MS) return@forEach
                add(SkyMark(body.body, SkyPositions.of(body, skyMoment, location.latitude, location.longitude), skyEventTitle(nearby)))
            }
        }
        else -> emptyList()
    }
    val weather = remember(snapshot, skyMoment / SKY_WEATHER_STEP_MS) { weatherAt(skyMoment) }
    val orientation = rememberOrientation()
    val sensorMissing by remember(orientation) { derivedStateOf { orientation.value == null } }
    val needsCalibration by remember(orientation) { derivedStateOf { orientation.value?.needsCalibration == true } }
    val color = focus?.body?.color ?: Color.White
    var figure by remember { mutableStateOf<Constellation?>(null) }
    if (focus != null) AimHaptics(orientation, focus.position, declination)

    DisposableEffect(Unit) {
        DeviceWeatherHaptics.muted = true
        onDispose { DeviceWeatherHaptics.muted = false }
    }

    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val scope = rememberCoroutineScope()
    val presence = remember { Animatable(0f) }
    val back = remember { Animatable(0f) }
    var backFromLeftEdge by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { presence.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
    val close: () -> Unit = {
        scope.launch {
            presence.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
            onDismiss()
        }
    }
    PredictiveBackHandler { events ->
        try {
            events.collect { backEvent ->
                backFromLeftEdge = backEvent.swipeEdge == BackEventCompat.EDGE_LEFT
                back.snapTo(backEvent.progress)
            }
            close()
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            throw e
        }
    }

    var cameraRequested by rememberSaveable { mutableStateOf(false) }
    // Aiming a camera at the sun can damage its sensor.
    val cameraAllowed = event?.kind != SkyEventKind.SOLAR_ECLIPSE
    val cameraOn = cameraRequested && cameraAllowed
    val requestCamera = rememberCameraAccess { cameraRequested = true }
    val toggleCamera = { if (cameraOn) cameraRequested = false else requestCamera() }

    var controlsHidden by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(controlsHidden) {
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (controlsHidden) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
    }
    // Hiding the system bars must not move the eye button, so their space is always kept.
    val bars = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.6f * presence.value.coerceIn(0f, 1f) * (1f - 0.5f * back.value)) }
            .graphicsLayer {
                val entered = presence.value.coerceIn(0f, 1f)
                val scale = 1f - BACK_SCALE * back.value - ENTER_SCALE * (1f - entered)
                scaleX = scale
                scaleY = scale
                alpha = entered
                translationX = (if (backFromLeftEdge) 1 else -1) * back.value * 24.dp.toPx()
                shape = RoundedCornerShape(32.dp * maxOf(back.value, 1f - entered))
                clip = true
            }
            .background(ZENITH_COLOR),
    ) {
        val canvasLabel = stringResource(R.string.sky_viewfinder)
        if (cameraOn) CameraBackground(onError = { cameraRequested = false }, Modifier.fillMaxSize())
        SkyCanvas(
            marks = marks,
            focus = focus,
            scene = scene,
            // Anything other than All is about finding one thing, so the weather clears out of the way.
            weather = if (pick == SkyPick.All) weather else SkyWeather.Clear,
            sheltered = cameraOn || pick != SkyPick.All,
            path = timeline.path,
            declination = declination,
            orientation = orientation,
            overCamera = cameraOn,
            showFigures = pick == SkyPick.Stars,
            figure = figure,
            onFigure = {
                HapticUtil.performVirtualKeyHaptic(view)
                figure = it.takeIf { it != figure }
            },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = canvasLabel },
        )

        val title = pickTitle(pick)
        val controlsAlpha by animateFloatAsState(if (controlsHidden) 0f else 1f, label = "controlsAlpha")
        // The row outlives the other controls so the eye button never moves.
        Row(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.55f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent),
                        alpha = controlsAlpha,
                    )
                }
                .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = if (landscape) 24.dp else 48.dp)
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(!controlsHidden, enter = fadeIn(), exit = fadeOut()) {
                RoundButton(R.drawable.rounded_close_24, R.string.sky_view_close, close)
            }
            Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                HeaderTitle(
                    title = if (pick == SkyPick.All) stringResource(R.string.sky_viewfinder) else title,
                    date = WeatherTime.dateFormatter("EEEdMMM").format(Date(moment)),
                    visible = !controlsHidden,
                )
            }
            HeaderButtons(
                cameraOn = cameraOn,
                onCamera = toggleCamera.takeIf { cameraAllowed },
                onSearch = event?.takeIf { it.searchable }?.let { { searchSkyEvent(context, title, it) } },
                hidden = controlsHidden,
                onHide = { controlsHidden = !controlsHidden },
            )
        }

        AnimatedVisibility(!controlsHidden, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut()) {
            val readings: @Composable (Modifier) -> Unit = { modifier ->
                Row(modifier) {
                    if (focus != null) {
                        DirectionReadings(focus.position, precise = live, exact = moves)
                    } else {
                        FacingReadings(orientation, declination)
                    }
                    if (moves) {
                        Reading(
                            stringResource(if (live) R.string.sky_now else R.string.sky_dome_time),
                            if (live) formatSeconds(context, moment) else formatTime(context, moment),
                            Modifier.weight(1f),
                        )
                    }
                }
            }
            val schedule: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (landscape) 4.dp else 12.dp)) {
                    val summary = listOfNotNull(
                        pickInfo(pick, scene, weather, figure),
                        timeline.peak?.let { stringResource(R.string.sky_view_peak, formatTime(context, timeline.times[it])) },
                    )
                    if (summary.isNotEmpty()) {
                        Text(summary.joinToString(" · "), color = color, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                    }
                    if (moves) PeakSlider(index, glide.value, timeline.times.lastIndex, timeline.peak, formatTime(context, moment), color) { index = it }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.88f)))
                    .windowInsetsPadding(bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(top = if (landscape) 32.dp else 72.dp, bottom = if (landscape) 4.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (landscape) 4.dp else 12.dp),
            ) {
                val message = when {
                    sensorMissing -> R.string.sky_view_no_sensor
                    needsCalibration -> R.string.sky_view_calibrate
                    event?.kind == SkyEventKind.SOLAR_ECLIPSE -> R.string.sky_dome_sun_warning
                    else -> null
                }
                if (message != null) {
                    Text(
                        stringResource(message),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
                if (landscape) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        readings(Modifier.weight(1f))
                        schedule(Modifier.weight(1f))
                    }
                } else {
                    readings(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                    schedule(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
                }
                PickRow(picks, pick) { pickKey = it.key }
            }
        }
    }
}

@Composable
private fun HeaderTitle(title: String, date: String, visible: Boolean) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Column {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, modifier = Modifier.basicMarquee())
            Text(date, color = Color.White.copy(alpha = 0.66f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

// A joined group that folds away to just the eye button.
@Composable
private fun HeaderButtons(cameraOn: Boolean, onCamera: (() -> Unit)?, onSearch: (() -> Unit)?, hidden: Boolean, onHide: () -> Unit) {
    val eyeAlpha by animateFloatAsState(if (hidden) HIDDEN_EYE_ALPHA else 1f, label = "eyeAlpha")
    val alone = hidden || (onCamera == null && onSearch == null)
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(!hidden && onCamera != null) {
            GroupButton(
                R.drawable.rounded_photo_camera_24, R.string.sky_view_camera, first = true, last = false,
                modifier = Modifier.semantics { selected = cameraOn }, active = cameraOn,
            ) { onCamera?.invoke() }
        }
        AnimatedVisibility(!hidden && onSearch != null) {
            GroupButton(R.drawable.rounded_search_24, R.string.sky_dome_search, first = onCamera == null, last = false) { onSearch?.invoke() }
        }
        GroupButton(
            if (hidden) R.drawable.rounded_visibility_24 else R.drawable.rounded_visibility_off_24,
            if (hidden) R.string.sky_view_show_controls else R.string.sky_view_hide_controls,
            first = alone,
            last = true,
            modifier = Modifier.graphicsLayer { alpha = eyeAlpha },
            onClick = onHide,
        )
    }
}

@Composable
private fun GroupButton(icon: Int, description: Int, first: Boolean, last: Boolean, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    val view = LocalView.current
    val start by animateDpAsState(if (first) GROUP_OUTER_CORNER else GROUP_INNER_CORNER, label = "groupStart")
    val end = if (last) GROUP_OUTER_CORNER else GROUP_INNER_CORNER
    FilledTonalIconButton(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
        modifier = modifier.padding(end = if (last) 0.dp else 2.dp).size(width = 48.dp, height = 40.dp),
        shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end),
        colors = if (active) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.filledTonalIconButtonColors(),
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(description))
    }
}

@Composable
private fun PickRow(picks: List<SkyPick>, selected: SkyPick, onPick: (SkyPick) -> Unit) {
    val view = LocalView.current
    val state = rememberLazyListState(picks.indexOfFirst { it.key == selected.key }.coerceAtLeast(0))
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(picks, key = { it.key }) { pick ->
            FilterChip(
                selected = pick.key == selected.key,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onPick(pick)
                },
                label = { Text(pickTitle(pick)) },
                leadingIcon = { Icon(painterResource(pick.iconRes), contentDescription = null, Modifier.size(FilterChipDefaults.IconSize)) },
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.White.copy(alpha = 0.16f),
                    labelColor = Color.White,
                    iconColor = Color.White,
                    selectedContainerColor = Color.White,
                    selectedLabelColor = Color.Black,
                    selectedLeadingIconColor = Color.Black,
                ),
            )
        }
    }
}

@Composable
private fun pickInfo(pick: SkyPick, scene: SkyScene, weather: SkyWeather, figure: Constellation?): String? = when (pick) {
    SkyPick.All -> figure?.label(LocalContext.current)
    SkyPick.Stars -> figure?.label(LocalContext.current) ?: "${stringResource(R.string.weather_detail_cloud_cover)} ${(weather.cover * 100).roundToInt()}%".localized()
    SkyPick.Moon -> "${stringResource(MoonPhase.nameRes(scene.moonPhase))} · ${MoonPhase.illuminationPercent(scene.moonPhase)}%".localized()
    is SkyPick.Event -> listOfNotNull(pick.event.detailRes?.let { stringResource(it) }, pick.event.detail).joinToString(" · ").ifEmpty { null }
}

@Composable
private fun RowScope.DirectionReadings(position: SkyPosition, precise: Boolean, exact: Boolean) {
    val compass = stringResource(COMPASS[((position.azimuth + 22.5) / 45.0).toInt() % COMPASS.size])
    Reading(stringResource(R.string.sky_dome_direction), if (exact) "$compass ${formatDegrees(position.azimuth, precise)}" else compass, Modifier.weight(1f))
    if (exact) {
        Reading(
            stringResource(R.string.sky_dome_height),
            if (position.altitude < 0) stringResource(R.string.sky_dome_below) else formatDegrees(position.altitude, precise),
            Modifier.weight(1f),
        )
    }
}

// With nothing to aim for, the readings follow the phone.
@Composable
private fun RowScope.FacingReadings(orientation: State<Orientation?>, declination: Double) {
    val facing by remember(orientation, declination) {
        derivedStateOf {
            orientation.value?.matrix?.let {
                val azimuth = (Math.toDegrees(atan2(-it[2], -it[5]).toDouble()) + declination).roundToInt()
                val altitude = Math.toDegrees(asin((-it[8]).coerceIn(-1f, 1f)).toDouble()).roundToInt()
                (azimuth % 360 + 360) % 360 to altitude
            }
        }
    }
    val (azimuth, altitude) = facing ?: return
    DirectionReadings(SkyPosition(azimuth.toDouble(), altitude.toDouble()), precise = false, exact = true)
}

@Composable
private fun rememberSecondClock(running: Boolean, offset: Long): State<Long> = produceState(System.currentTimeMillis() + offset, running, offset) {
    while (running) {
        val clock = System.currentTimeMillis()
        value = clock + offset
        delay(1000L - clock % 1000L)
    }
}

private fun formatDegrees(value: Double, precise: Boolean): String =
    if (precise) "%.2f°".format(value).localized() else "${value.roundToInt()}°".localized()

private fun formatSeconds(context: Context, millis: Long): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm:ss" else "h:mm:ss a"
    return WeatherTime.formatter(pattern).format(Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeakSlider(index: Int, position: Float, last: Int, peak: Int?, time: String, color: Color, onChange: (Int) -> Unit) {
    val title = stringResource(R.string.sky_dome_time)
    val colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Color.White.copy(alpha = 0.3f))
    Slider(
        value = position.coerceIn(0f, last.toFloat()),
        onValueChange = {
            val next = it.roundToInt()
            if (next != index) onChange(next)
        },
        modifier = Modifier.semantics {
            contentDescription = title
            stateDescription = time
        },
        valueRange = 0f..last.toFloat(),
        colors = colors,
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                colors = colors,
                modifier = Modifier.drawWithContent {
                    drawContent()
                    if (peak == null) return@drawWithContent
                    val x = size.width * peak / last.coerceAtLeast(1)
                    val half = 14.dp.toPx()
                    val top = Offset(x, center.y - half)
                    val bottom = Offset(x, center.y + half)
                    drawLine(Color.Black, top, bottom, 8.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, top, bottom, 4.dp.toPx(), StrokeCap.Round)
                },
            )
        },
    )
}

// A soft, evenly paced tick that strengthens as the phone turns towards the target.
@Composable
private fun AimHaptics(orientation: State<Orientation?>, position: SkyPosition, declination: Double) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val centre = rememberUpdatedState(direction(position.azimuth - declination, position.altitude))

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(AIM_TICK_MS)
                val matrix = orientation.value?.matrix ?: continue
                val forward = floatArrayOf(-matrix[2], -matrix[5], -matrix[8])
                val closeness = (1.0 - angleBetween(forward, centre.value) / AIM_RANGE).toFloat()
                if (closeness > 0f) HapticUtil.performCustomHaptic(context, 0.4f + 0.6f * closeness)
            }
        }
    }
}

private fun angleBetween(first: FloatArray, second: FloatArray): Double {
    val dot = first[0] * second[0] + first[1] * second[1] + first[2] * second[2]
    return Math.toDegrees(acos(dot.toDouble().coerceIn(-1.0, 1.0)))
}

@Composable
private fun RoundButton(icon: Int, description: Int, onClick: () -> Unit) {
    val view = LocalView.current
    FilledTonalIconButton(
        onClick = {
            HapticUtil.performVirtualKeyHaptic(view)
            onClick()
        },
    ) {
        Icon(painterResource(icon), contentDescription = stringResource(description))
    }
}

@Composable
private fun Reading(label: String, value: String, modifier: Modifier) {
    Column(modifier.spokenTogether(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.White.copy(alpha = 0.66f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        Text(value, color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

// Rows of the matrix are the world's east, north and up axes expressed in screen coordinates.
@Composable
private fun rememberOrientation(): State<Orientation?> {
    val context = LocalContext.current
    val view = LocalView.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val sensor = remember { manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val state = remember {
        mutableStateOf(sensor?.let { Orientation(floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f), false) })
    }
    DisposableEffect(sensor) {
        val raw = FloatArray(9)
        val remapped = FloatArray(9)
        var smoothed: FloatArray? = null
        var turned: Int? = null
        var unreliable = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(raw, event.values)
                val rotation = view.display?.rotation
                if (rotation != turned) {
                    turned = rotation
                    smoothed = null
                }
                val (x, y) = when (rotation) {
                    DisplaySurface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    DisplaySurface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    DisplaySurface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(raw, x, y, remapped)
                val previous = smoothed
                val next = if (previous == null) remapped.copyOf() else FloatArray(9) { previous[it] + (remapped[it] - previous[it]) * SENSOR_SMOOTHING }
                smoothed = next
                state.value = Orientation(next, unreliable)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                unreliable = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }
        if (sensor != null) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return state
}

internal fun direction(azimuth: Double, altitude: Double): FloatArray {
    val a = Math.toRadians(azimuth)
    val h = Math.toRadians(altitude)
    return floatArrayOf((cos(h) * sin(a)).toFloat(), (cos(h) * cos(a)).toFloat(), sin(h).toFloat())
}

private val SkyBody.color: Color
    get() = when (this) {
        SkyBody.SUN -> SUN_COLOR
        SkyBody.MOON -> MOON_COLOR
        SkyBody.POLE -> AURORA_COLOR
        SkyBody.RADIANT -> METEOR_COLOR
    }

// Meteors streak across a wide patch around their source; the sun and moon are exactly where they are.
private val SkyBody.spread: Double
    get() = when (this) {
        SkyBody.RADIANT -> 45.0
        SkyBody.POLE -> 24.0
        SkyBody.SUN, SkyBody.MOON -> 12.0
    }

private class SkyGlow(val centres: List<FloatArray>, val spread: Double, val color: Color) {
    val centre: FloatArray get() = centres[centres.size / 2]
}

private fun glowOf(mark: SkyMark, declination: Double): SkyGlow {
    val azimuth = mark.position.azimuth - declination
    val centres = if (mark.body == SkyBody.POLE) {
        (-AURORA_HALF_SPAN.toInt()..AURORA_HALF_SPAN.toInt() step 10).map { direction(azimuth + it, mark.position.altitude) }
    } else {
        listOf(direction(azimuth, mark.position.altitude))
    }
    return SkyGlow(centres, mark.body.spread, mark.body.color)
}

@Composable
private fun SkyCanvas(
    marks: List<SkyMark>,
    focus: SkyMark?,
    scene: SkyScene,
    weather: SkyWeather,
    sheltered: Boolean,
    path: List<SkyPosition>,
    declination: Double,
    orientation: State<Orientation?>,
    overCamera: Boolean,
    showFigures: Boolean,
    figure: Constellation?,
    onFigure: (Constellation?) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val cameraHalfTan = remember { cameraLongHalfTan(context) }
    val textMeasurer = rememberTextMeasurer()
    val compass = COMPASS.map { stringResource(it) }
    val labelStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 8f))
    val field = remember { SkyField() }
    val clouds = rememberCloudLayer()
    val clock = rememberSkyClock(weather, sheltered = sheltered) { orientation.value?.matrix }
    val rainField = remember { RainField.rain() }
    val hailField = remember { RainField.hail() }
    val snowField = remember { SnowField() }
    val view = LocalView.current
    ShakeEffect(enabled = !sheltered) {
        if (clock.drops.active) {
            HapticUtil.performHeavyHaptic(view)
            clock.drops.fling()
        }
    }
    val rain by animateFloatAsState(weather.rain, tween(WEATHER_FADE_MS), label = "skyRain")
    val snow by animateFloatAsState(weather.snow, tween(WEATHER_FADE_MS), label = "skySnow")
    val hail by animateFloatAsState(weather.hail, tween(WEATHER_FADE_MS), label = "skyHail")
    val storm by animateFloatAsState(weather.lightning, tween(WEATHER_FADE_MS), label = "skyStorm")
    val stars by produceState<StarLayer?>(null) {
        val catalog = StarCatalog.load(context)
        value = StarLayer(StarField(catalog), Constellations.load(context, catalog), FigurePainter(catalog))
    }
    val cover by animateFloatAsState(weather.cover, tween(WEATHER_FADE_MS), label = "skyCover")
    val fog by animateFloatAsState(weather.fog, tween(WEATHER_FADE_MS), label = "skyFog")
    val gloom by animateFloatAsState(weather.gloom, tween(WEATHER_FADE_MS), label = "skyGloom")
    val figures by animateFloatAsState(if (showFigures) FIGURES_ALPHA else 0f, tween(WEATHER_FADE_MS), label = "skyFigures")
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(figure) {
        reveal.snapTo(0f)
        if (figure != null) reveal.animateTo(1f, tween(FIGURE_REVEAL_MS))
    }
    val currentScene by rememberUpdatedState(scene)
    val currentOverCamera by rememberUpdatedState(overCamera)
    val currentOnFigure by rememberUpdatedState(onFigure)

    fun focalFor(width: Float, height: Float, camera: Boolean): Float =
        if (camera) cameraFocal(width, height, cameraHalfTan) else (maxOf(width, height) / 2f / tan(Math.toRadians(VERTICAL_FOV / 2.0))).toFloat()

    val taps = Modifier.pointerInput(Unit) {
        detectTapGestures { tap ->
            val matrix = orientation.value?.matrix ?: return@detectTapGestures
            val layer = stars ?: return@detectTapGestures
            val focal = focalFor(size.width.toFloat(), size.height.toFloat(), currentOverCamera)
            val across = (tap.x - size.width / 2f) / focal
            val upward = (size.height / 2f - tap.y) / focal
            val length = sqrt(across * across + upward * upward + 1f)
            val world = FloatArray(3) { (matrix[it * 3] * across + matrix[it * 3 + 1] * upward - matrix[it * 3 + 2]) / length }
            if (world[2] < 0f) return@detectTapGestures
            val turn = currentScene.starTurn
            val sky = FloatArray(3) { turn[it] * world[0] + turn[it + 3] * world[1] + turn[it + 6] * world[2] }
            currentOnFigure(layer.figures.nearest(sky[0], sky[1], sky[2], TAP_REACH_DEGREES))
        }
    }

    val drops = Modifier.dropsOnScreen(
        clock = clock,
        shine = { lerp(NIGHT_SHINE, Color.White, smoothStep(-8f, 8f, currentScene.sun.altitude.toFloat())) },
    )

    Canvas(modifier.then(taps).then(drops)) {
        val matrix = orientation.value?.matrix ?: return@Canvas
        val focal = focalFor(size.width, size.height, overCamera)
        val sun = direction(scene.sun.azimuth - declination, scene.sun.altitude)
        val moon = direction(scene.moon.azimuth - declination, scene.moon.altitude)
        val glows = marks.map { glowOf(it, declination) }
        // Without the cloud shader the whole sky greys over instead.
        val haze = if (clouds == null) maxOf(cover, fog) else fog
        val tones = SkyTones(scene.sun.altitude.toFloat(), maxOf(cover, fog), gloom)
        field.draw(this, matrix, focal, glows, tones, sun, overCamera)

        fun project(vector: FloatArray): Offset? {
            val x = matrix[0] * vector[0] + matrix[3] * vector[1] + matrix[6] * vector[2]
            val y = matrix[1] * vector[0] + matrix[4] * vector[1] + matrix[7] * vector[2]
            val forward = -(matrix[2] * vector[0] + matrix[5] * vector[1] + matrix[8] * vector[2])
            if (forward < 0.15f) return null
            return Offset(center.x + focal * x / forward, center.y - focal * y / forward)
        }

        fun line(points: List<Offset?>, stroke: Stroke, lineColor: Color) {
            val shape = Path()
            var drawing = false
            points.forEach { point ->
                if (point == null) {
                    drawing = false
                } else {
                    if (drawing) shape.lineTo(point.x, point.y) else shape.moveTo(point.x, point.y)
                    drawing = true
                }
            }
            drawPath(shape, lineColor, style = stroke)
        }

        val findingMoon = marks.any { it.body == SkyBody.MOON }
        val moonShown = findingMoon || (scene.moon.altitude > 0 && focus?.body != SkyBody.SUN)
        val moonAt = if (moonShown) project(moon) else null
        val towardsSun = project(FloatArray(3) { moon[it] * 0.99f + sun[it] * 0.01f })
        val layer = stars
        if (!overCamera) {
            val time = clock.time
            val starFade = tones.starlight * (1f - haze) * (1f - smoothStep(0.85f, 1f, cover))
            layer?.field?.draw(this, matrix, scene.starTurn, focal, starFade, time)
            if (moonAt != null) drawMoonDisc(moonAt, towardsSun, scene.moonPhase, tones.moonShade, 1f)
            if (clouds != null) {
                val light = if (scene.sun.altitude < 0 && scene.moon.altitude > 0) {
                    CloudLight(moon, MOON_COLOR, 0.35f * MoonPhase.illumination(scene.moonPhase).toFloat())
                } else {
                    CloudLight(sun, SUN_COLOR, 0.35f * smoothStep(-8f, 4f, scene.sun.altitude.toFloat()) * (1f - 0.7f * cover))
                }
                clouds.draw(this, matrix, focal, tones, cover, fog, clock.driftEast, clock.driftNorth, light)
            }
            if (findingMoon && moonAt != null && maxOf(cover, fog) > 0.02f) {
                drawMoonDisc(moonAt, towardsSun, scene.moonPhase, tones.moonShade, MOON_THROUGH_CLOUD)
            }
            if (!CompatibilityMode.stillEffects) {
                clock.drops.resize(size.width / density, size.height / density)
                val shine = lerp(NIGHT_SHINE, Color.White, smoothStep(-8f, 8f, scene.sun.altitude.toFloat()))
                clock.lightning.draw(this, time, storm, ::project)
                rainField.draw(this, matrix, focal, weather, rain, shine, time)
                snowField.draw(this, matrix, focal, weather, snow, shine, time)
                hailField.draw(this, matrix, focal, weather, hail, shine, time)
                clock.drops.drawSolids(this, shine)
            }
        } else if (findingMoon && moonAt != null) {
            drawCircle(MOON_COLOR, MOON_DISC_DP.dp.toPx(), moonAt, style = Stroke(3.dp.toPx()))
        }

        if (layer != null) {
            if (figures > 0.01f) {
                layer.painter.draw(this, matrix, scene.starTurn, focal, layer.figures.segments, FIGURE_COLOR.copy(alpha = figures), 1f, 0f, 1f)
            }
            if (figure != null) {
                layer.painter.draw(this, matrix, scene.starTurn, focal, figure.segments, FIGURE_COLOR, 2f, 6f, reveal.value)
                val centre = layer.figures.centre(figure)
                val turn = scene.starTurn
                project(FloatArray(3) { turn[it * 3] * centre[0] + turn[it * 3 + 1] * centre[1] + turn[it * 3 + 2] * centre[2] })?.let {
                    drawLabel(textMeasurer, figure.label(context), labelStyle.copy(color = Color.White.copy(alpha = reveal.value)), it)
                }
            }
        }

        line((0..360 step 5).map { project(direction(it.toDouble(), 0.0)) }, Stroke(2.5.dp.toPx()), Color.White.copy(alpha = 0.85f))
        compass.forEachIndexed { index, label ->
            project(direction(index * 45.0 - declination, 0.0))?.let { drawLabel(textMeasurer, label, labelStyle, it) }
        }
        if (path.isNotEmpty()) {
            val dashes = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 10.dp.toPx()))
            line(
                path.map { if (it.altitude < 0) null else project(direction(it.azimuth - declination, it.altitude)) },
                Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes),
                focus?.body?.color ?: Color.White,
            )
        }

        marks.forEachIndexed { index, mark ->
            val label = mark.label ?: return@forEachIndexed
            if (mark.position.altitude < 0) return@forEachIndexed
            val gap = if (mark.body == SkyBody.MOON) MOON_DISC_DP.dp.toPx() else 0f
            project(glows[index].centre)?.let { drawLabel(textMeasurer, label, labelStyle, it + Offset(0f, gap)) }
        }
        if (focus != null) {
            val centre = glows.first().centre
            val at = project(centre)
            if (at == null || at.x !in 0f..size.width || at.y !in 0f..size.height) drawGuide(matrix, centre, focus.body.color)
        }
    }
}

// Drawn far larger than life.
private fun DrawScope.drawMoonDisc(at: Offset, towardsSun: Offset?, phase: Double, shade: Float, strength: Float) {
    val radius = MOON_DISC_DP.dp.toPx()
    val degrees = towardsSun?.let { Math.toDegrees(atan2(it.y - at.y, it.x - at.x).toDouble()).toFloat() } ?: 0f
    // The waxing shape is lit on the right, so turning it that way points the bright side at the sun.
    rotate(degrees, pivot = at) {
        drawMoonPhase(at, radius, minOf(phase, 1.0 - phase), MOON_COLOR, litAlpha = strength, darkAlpha = shade * strength, darkColor = MOON_SHADE)
    }
}

private fun DrawScope.drawLabel(textMeasurer: TextMeasurer, label: String, style: TextStyle, at: Offset) {
    if (at.x !in 0f..size.width || at.y !in 0f..size.height) return
    val layout = textMeasurer.measure(label, style)
    drawText(layout, topLeft = Offset(at.x - layout.size.width / 2f, at.y + 6.dp.toPx()))
}

// An arrow near the middle of the screen pointing the shortest way to turn.
private fun DrawScope.drawGuide(matrix: FloatArray, target: FloatArray, color: Color) {
    val x = matrix[0] * target[0] + matrix[3] * target[1] + matrix[6] * target[2]
    val y = matrix[1] * target[0] + matrix[4] * target[1] + matrix[7] * target[2]
    val degrees = Math.toDegrees(atan2(x, y).toDouble()).toFloat()
    val tip = center.y - size.minDimension * 0.28f
    val wing = 30.dp.toPx()
    rotate(degrees) {
        val arrow = Path().apply {
            moveTo(center.x - wing, tip + wing)
            lineTo(center.x, tip)
            lineTo(center.x + wing, tip + wing)
        }
        drawPath(arrow, Color.Black, style = Stroke(18.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arrow, color, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// Sky, ground and the glow are shaded per direction on a small bitmap and stretched, which keeps them smooth from any angle.
private class SkyField {
    private var bitmap: Bitmap? = null
    private var pixels = IntArray(0)

    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, glows: List<SkyGlow>, tones: SkyTones, sun: FloatArray, overCamera: Boolean) = with(scope) {
        val cell = size.minDimension / FIELD_WIDTH
        val width = (size.width / cell).roundToInt().coerceIn(1, FIELD_WIDTH * 3)
        val height = (size.height / cell).roundToInt().coerceIn(1, FIELD_WIDTH * 3)
        val target = bitmap?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                bitmap = it
                pixels = IntArray(width * height)
            }
        val limits = FloatArray(glows.size) { cos(Math.toRadians(glows[it].spread)).toFloat() }
        val colors = IntArray(glows.size) { glows[it].color.toArgb() }
        val zenith = tones.zenith.toArgb()
        val horizon = tones.horizon.toArgb()
        val ground = tones.ground.toArgb()
        val dusk = tones.dusk.toArgb()
        for (row in 0 until height) {
            val dy = -((row + 0.5f) / height * size.height - center.y) / focal
            for (column in 0 until width) {
                val dx = ((column + 0.5f) / width * size.width - center.x) / focal
                val length = sqrt(dx * dx + dy * dy + 1f)
                val east = (matrix[0] * dx + matrix[1] * dy - matrix[2]) / length
                val north = (matrix[3] * dx + matrix[4] * dy - matrix[5]) / length
                val up = (matrix[6] * dx + matrix[7] * dy - matrix[8]) / length
                val base = if (up >= 0f) {
                    val height = sqrt(up.coerceAtMost(1f))
                    val facing = 0.5f + 0.5f * (east * sun[0] + north * sun[1] + up * sun[2])
                    val warmth = tones.duskStrength * (1f - height) * facing * facing
                    mix(mix(horizon, zenith, height), dusk, warmth.coerceIn(0f, 1f))
                } else {
                    ground
                }
                var pixel = if (overCamera) 0 else base
                var strongest = 0f
                for (g in glows.indices) {
                    var closest = -1f
                    val centres = glows[g].centres
                    for (c in centres.indices) {
                        closest = maxOf(closest, east * centres[c][0] + north * centres[c][1] + up * centres[c][2])
                    }
                    if (closest <= limits[g]) continue
                    val near = 1f - (acos(closest.coerceAtMost(1f)) / Math.toRadians(glows[g].spread).toFloat())
                    var strength = sqrt(near * near * (3f - 2f * near)) * GLOW_STRENGTH
                    if (up < 0f) strength *= 0.3f
                    if (!overCamera) {
                        pixel = mix(pixel, colors[g], strength)
                    } else if (strength > strongest) {
                        strongest = strength
                        pixel = ((strength * 255).toInt() shl 24) or (colors[g] and 0xFFFFFF)
                    }
                }
                pixels[row * width + column] = pixel
            }
        }
        target.setPixels(pixels, 0, width, 0, 0, width, height)
        drawImage(target.asImageBitmap(), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low)
    }

    private fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val start = from shr shift and 0xFF
            return (start + ((to shr shift and 0xFF) - start) * amount).toInt() shl shift
        }
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }
}

private fun skyPicks(initialKey: String, events: List<SkyEvent>, now: Long): List<SkyPick> =
    listOf(SkyPick.All, SkyPick.Moon, SkyPick.Stars) +
        events.filter { it.target != null && (it.timeMillis > now - EVENT_REACH_MS || it.key == initialKey) }.map { SkyPick.Event(it) }

// Without an event the timeline is the next day, starting live.
private fun skyTimeline(pick: SkyPick, location: WeatherLocation, now: Long, weatherAt: (Long) -> SkyWeather): SkyTimeline {
    val target = pick.target
    val event = (pick as? SkyPick.Event)?.event
    if (event != null && target != null) {
        val times = timeWindow(event, target)
        val positions = times.map { SkyPositions.of(target, it, location.latitude, location.longitude) }
        val single = times.size == 1
        return SkyTimeline(
            times = times,
            path = if (single) emptyList() else positions,
            initial = initialIndex(event, target, location, times, positions, now),
            peak = if (single) null else peakIndex(event, target, location, times, positions),
        )
    }
    val times = (now..now + DateUtils.DAY_IN_MILLIS step STEP_MS).toList()
    val path = target?.let { times.map { time -> SkyPositions.of(it, time, location.latitude, location.longitude) } }.orEmpty()
    val peak = when (pick) {
        SkyPick.Moon -> times.indices.maxBy { path[it].altitude }
        SkyPick.Stars -> bestStarIndex(times, location, weatherAt)
        else -> null
    }
    return SkyTimeline(times, path, 0, peak)
}

// The clearest part of the night, or the darkest when it is all equally clear.
private fun bestStarIndex(times: List<Long>, location: WeatherLocation, weatherAt: (Long) -> SkyWeather): Int? {
    val sun = times.map { SkyPositions.of(SkyTarget(SkyBody.SUN), it, location.latitude, location.longitude).altitude }
    return times.indices
        .filter { sun[it] < DARK_SUN_ALTITUDE }
        .minByOrNull {
            val weather = weatherAt(times[it])
            maxOf(weather.cover, weather.fog) * 90.0 + sun[it]
        }
}

private fun timeWindow(event: SkyEvent, target: SkyTarget): List<Long> {
    val (start, end) = when {
        target.body == SkyBody.RADIANT -> event.timeMillis - 4 * HOUR_MS to event.timeMillis + 8 * HOUR_MS
        event.kind == SkyEventKind.SOLAR_ECLIPSE -> event.timeMillis - 4 * HOUR_MS to event.timeMillis + 4 * HOUR_MS
        event.kind == SkyEventKind.LUNAR_ECLIPSE -> event.timeMillis - 6 * HOUR_MS to event.timeMillis + 6 * HOUR_MS
        target.body == SkyBody.POLE -> event.timeMillis to event.timeMillis
        else -> {
            val midnight = WeatherTime.calendar(event.timeMillis).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            midnight to midnight + DateUtils.DAY_IN_MILLIS
        }
    }
    return (start..end step STEP_MS).toList()
}

private fun initialIndex(event: SkyEvent, target: SkyTarget, location: WeatherLocation, times: List<Long>, positions: List<SkyPosition>, now: Long): Int {
    return if (now in times.first()..times.last()) nearest(times, now) else peakIndex(event, target, location, times, positions)
}

private fun nearest(times: List<Long>, millis: Long): Int = times.indices.minBy { abs(times[it] - millis) }

// Eclipses peak at their listed time, everything else when the target is highest, in darkness for meteors.
private fun peakIndex(event: SkyEvent, target: SkyTarget, location: WeatherLocation, times: List<Long>, positions: List<SkyPosition>): Int {
    if (event.kind == SkyEventKind.SOLAR_ECLIPSE || event.kind == SkyEventKind.LUNAR_ECLIPSE) return nearest(times, event.timeMillis)
    val dark = if (target.body == SkyBody.RADIANT) {
        val sun = SkyTarget(SkyBody.SUN)
        times.indices.filter { SkyPositions.of(sun, times[it], location.latitude, location.longitude).altitude < DARK_SUN_ALTITUDE }
    } else {
        emptyList()
    }
    return dark.ifEmpty { times.indices.toList() }.maxBy { positions[it].altitude }
}
