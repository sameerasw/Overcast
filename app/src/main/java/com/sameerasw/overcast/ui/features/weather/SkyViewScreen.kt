package com.sameerasw.overcast.ui.features.weather

import android.content.Context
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.toArgb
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sameerasw.overcast.R
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.effects.DeviceWeatherHaptics
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.sky.SkyBody
import com.sameerasw.overcast.weather.sky.SkyEvent
import com.sameerasw.overcast.weather.sky.SkyEventKind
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
private const val FLOOR_AIM = 0.9f
private const val FLOOR_DELAY_MS = 2000L
private const val AIM_TICK_MS = 500L
private const val AURORA_HALF_SPAN = 40.0
private const val GLOW_STRENGTH = 0.65f
private const val BACK_SCALE = 0.1f
private const val ENTER_SCALE = 0.08f
private const val MOON_DISC_DP = 22
private const val MOON_THROUGH_CLOUD = 0.35f
private const val SKY_WEATHER_STEP_MS = 5 * 60_000L
private const val WEATHER_FADE_MS = 700
private val SUN_COLOR = Color(0xFFFFC400)
private val MOON_COLOR = Color(0xFFFFFFFF)
private val AURORA_COLOR = Color(0xFF33FF8A)
private val METEOR_COLOR = Color(0xFF00E5FF)
private val ZENITH_COLOR = Color(0xFF000003)
private val MOON_SHADE = Color(0xFF0B1430)
private val COMPASS = listOf(
    R.string.compass_n, R.string.compass_ne, R.string.compass_e, R.string.compass_se,
    R.string.compass_s, R.string.compass_sw, R.string.compass_w, R.string.compass_nw,
)

private class SkyScene(val sun: SkyPosition, val starTurn: FloatArray, val moonPhase: Double?)

private class Orientation(val matrix: FloatArray, val needsCalibration: Boolean)

@Composable
internal fun SkyViewScreen(
    event: SkyEvent,
    target: SkyTarget,
    location: WeatherLocation,
    snapshot: WeatherSnapshot,
    title: String,
    onSearch: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val context = LocalContext.current
        val view = LocalView.current
        val times = remember(event) { timeWindow(event, target) }
        val positions = remember(event, location) {
            times.map { SkyPositions.of(target, it, location.latitude, location.longitude) }
        }
        var index by remember(event) { mutableIntStateOf(initialIndex(event, target, location, times, positions)) }
        val selected = index.coerceIn(positions.indices)
        val live = event.kind == SkyEventKind.MOON && selected == 0
        val now by rememberSecondClock(live)
        val moment = if (live) now else times[selected]
        val position = if (live) SkyPositions.of(target, moment, location.latitude, location.longitude) else positions[selected]
        val moves = target.body != SkyBody.POLE
        val declination = remember(location) {
            GeomagneticField(location.latitude.toFloat(), location.longitude.toFloat(), 0f, System.currentTimeMillis()).declination.toDouble()
        }
        val scene = remember(moment, location, declination) {
            SkyScene(
                sun = SkyPositions.of(SkyTarget(SkyBody.SUN), moment, location.latitude, location.longitude),
                starTurn = SkyPositions.starTurn(moment, location.latitude, location.longitude, declination),
                moonPhase = if (target.body == SkyBody.MOON) SkyPositions.moonPhase(moment) else null,
            )
        }
        val weather = remember(snapshot, moment / SKY_WEATHER_STEP_MS) { snapshot.skyWeatherAt(moment) }
        val orientation = rememberOrientation()
        val color = when (target.body) {
            SkyBody.SUN -> SUN_COLOR
            SkyBody.MOON -> MOON_COLOR
            SkyBody.POLE -> AURORA_COLOR
            SkyBody.RADIANT -> METEOR_COLOR
        }
        val peak = remember(event, location) { peakIndex(event, target, location, times, positions) }
        AimHaptics(orientation, position, declination)

        DisposableEffect(view) {
            view.keepScreenOn = true
            (view.parent as? DialogWindowProvider)?.window?.apply {
                setDimAmount(0f)
                setWindowAnimations(0)
            }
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

        var cameraOn by remember(event) { mutableStateOf(false) }
        val requestCamera = rememberCameraAccess { cameraOn = true }
        val toggleCamera = { if (cameraOn) cameraOn = false else requestCamera() }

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
            if (cameraOn) CameraBackground(onError = { cameraOn = false }, Modifier.fillMaxSize())
            SkyCanvas(target, position, scene, weather, if (moves) positions else emptyList(), declination, orientation, color, cameraOn, Modifier.fillMaxSize())

            FloorEgg(orientation, Modifier.align(Alignment.Center))

            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.55f to Color.Black.copy(alpha = 0.55f), 1f to Color.Transparent))
                    .statusBarsPadding()
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(R.drawable.rounded_close_24, R.string.sky_view_close, close)
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text(
                        WeatherTime.formatter("EEE d MMM").format(Date(moment)),
                        color = Color.White.copy(alpha = 0.66f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                // Aiming a camera at the sun can damage its sensor.
                val cameraAllowed = event.kind != SkyEventKind.SOLAR_ECLIPSE
                when {
                    cameraAllowed && onSearch != null -> CameraSearchButtons(cameraOn, toggleCamera, onSearch)
                    cameraAllowed -> RoundButton(R.drawable.rounded_photo_camera_24, R.string.sky_view_camera, toggleCamera)
                    onSearch != null -> RoundButton(R.drawable.rounded_search_24, R.string.sky_dome_search, onSearch)
                }
            }

            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.88f)))
                    .navigationBarsPadding()
                    .padding(start = 24.dp, top = 72.dp, end = 24.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val message = when {
                    orientation.value == null -> R.string.sky_view_no_sensor
                    orientation.value?.needsCalibration == true -> R.string.sky_view_calibrate
                    event.kind == SkyEventKind.SOLAR_ECLIPSE -> R.string.sky_dome_sun_warning
                    else -> null
                }
                if (message != null) {
                    Text(stringResource(message), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                }
                Row(Modifier.fillMaxWidth()) {
                    val compass = stringResource(COMPASS[((position.azimuth + 22.5) / 45.0).toInt() % COMPASS.size])
                    Reading(stringResource(R.string.sky_dome_direction), if (moves) "$compass ${formatDegrees(position.azimuth, live)}" else compass, Modifier.weight(1f))
                    if (moves) {
                        Reading(
                            stringResource(R.string.sky_dome_height),
                            if (position.altitude < 0) stringResource(R.string.sky_dome_below) else formatDegrees(position.altitude, live),
                            Modifier.weight(1f),
                        )
                        Reading(stringResource(if (live) R.string.sky_now else R.string.sky_dome_time), if (live) formatSeconds(context, moment) else formatTime(context, moment), Modifier.weight(1f))
                    }
                }
                if (moves) {
                    Text(
                        stringResource(R.string.sky_view_peak, formatTime(context, times[peak])),
                        color = color,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    PeakSlider(index, times.lastIndex, peak, color) { index = it }
                }
            }
        }
    }
}

@Composable
private fun rememberSecondClock(running: Boolean): State<Long> = produceState(System.currentTimeMillis(), running) {
    while (running) {
        value = System.currentTimeMillis()
        delay(1000L - value % 1000L)
    }
}

private fun formatDegrees(value: Double, precise: Boolean): String =
    if (precise) "%.2f°".format(value) else "${value.roundToInt()}°"

private fun formatSeconds(context: Context, millis: Long): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm:ss" else "h:mm:ss a"
    return WeatherTime.formatter(pattern).format(Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeakSlider(index: Int, last: Int, peak: Int, color: Color, onChange: (Int) -> Unit) {
    val colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Color.White.copy(alpha = 0.3f))
    Slider(
        value = index.toFloat(),
        onValueChange = {
            val next = it.roundToInt()
            if (next != index) onChange(next)
        },
        valueRange = 0f..last.toFloat(),
        colors = colors,
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                colors = colors,
                modifier = Modifier.drawWithContent {
                    drawContent()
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

    DisposableEffect(Unit) {
        DeviceWeatherHaptics.muted = true
        onDispose { DeviceWeatherHaptics.muted = false }
    }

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
private fun FloorEgg(orientation: State<Orientation?>, modifier: Modifier) {
    val down by remember(orientation) { derivedStateOf { (orientation.value?.matrix?.get(8) ?: 0f) > FLOOR_AIM } }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(down) {
        if (down) delay(FLOOR_DELAY_MS)
        shown = down
    }
    AnimatedVisibility(shown, modifier, enter = fadeIn() + scaleIn(initialScale = 0.85f), exit = fadeOut()) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(
                stringResource(R.string.sky_view_floor),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CameraSearchButtons(cameraOn: Boolean, onCamera: () -> Unit, onSearch: () -> Unit) {
    val view = LocalView.current
    val height = SplitButtonDefaults.SmallContainerHeight
    SplitButtonLayout(
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onCamera()
                },
                shapes = SplitButtonDefaults.leadingButtonShapesFor(height),
                colors = if (cameraOn) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                contentPadding = SplitButtonDefaults.leadingButtonContentPaddingFor(height),
                modifier = Modifier.heightIn(min = height),
            ) {
                Icon(
                    painterResource(R.drawable.rounded_photo_camera_24),
                    contentDescription = stringResource(R.string.sky_view_camera),
                    modifier = Modifier.size(SplitButtonDefaults.leadingButtonIconSizeFor(height)),
                )
            }
        },
        trailingButton = {
            SplitButtonDefaults.TrailingButton(
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    onSearch()
                },
                shapes = SplitButtonDefaults.trailingButtonShapesFor(height),
                colors = ButtonDefaults.filledTonalButtonColors(),
                contentPadding = SplitButtonDefaults.trailingButtonContentPaddingFor(height),
                modifier = Modifier.heightIn(min = height),
            ) {
                Icon(
                    painterResource(R.drawable.rounded_search_24),
                    contentDescription = stringResource(R.string.sky_dome_search),
                    modifier = Modifier.size(SplitButtonDefaults.trailingButtonIconSizeFor(height)),
                )
            }
        },
    )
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
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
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
        var unreliable = false
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(raw, event.values)
                val (x, y) = when (view.display?.rotation) {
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

private fun direction(azimuth: Double, altitude: Double): FloatArray {
    val a = Math.toRadians(azimuth)
    val h = Math.toRadians(altitude)
    return floatArrayOf((cos(h) * sin(a)).toFloat(), (cos(h) * cos(a)).toFloat(), sin(h).toFloat())
}

@Composable
private fun SkyCanvas(
    target: SkyTarget,
    position: SkyPosition,
    scene: SkyScene,
    weather: SkyWeather,
    path: List<SkyPosition>,
    declination: Double,
    orientation: State<Orientation?>,
    color: Color,
    overCamera: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val cameraHalfTan = remember { cameraLongHalfTan(context) }
    val textMeasurer = rememberTextMeasurer()
    val compass = COMPASS.map { stringResource(it) }
    val labelStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 8f))
    // Meteors streak across a wide patch around their source; the sun and moon are exactly where they are.
    val spread = when (target.body) {
        SkyBody.RADIANT -> 45.0
        SkyBody.POLE -> 24.0
        SkyBody.SUN, SkyBody.MOON -> 12.0
    }
    val field = remember { SkyField() }
    val clouds = rememberCloudLayer()
    val clock = rememberSkyClock(weather)
    val stars by produceState<StarField?>(null) { value = StarField(StarCatalog.load(context)) }
    val cover by animateFloatAsState(weather.cover, tween(WEATHER_FADE_MS), label = "skyCover")
    val fog by animateFloatAsState(weather.fog, tween(WEATHER_FADE_MS), label = "skyFog")
    val gloom by animateFloatAsState(weather.gloom, tween(WEATHER_FADE_MS), label = "skyGloom")

    Canvas(modifier) {
        val matrix = orientation.value?.matrix ?: return@Canvas
        val focal = if (overCamera) {
            cameraFocal(size.width, size.height, cameraHalfTan)
        } else {
            (size.height / 2f / tan(Math.toRadians(VERTICAL_FOV / 2.0))).toFloat()
        }
        val centres = if (target.body == SkyBody.POLE) {
            (-AURORA_HALF_SPAN.toInt()..AURORA_HALF_SPAN.toInt() step 10).map { direction(position.azimuth + it - declination, position.altitude) }
        } else {
            listOf(direction(position.azimuth - declination, position.altitude))
        }
        val sun = direction(scene.sun.azimuth - declination, scene.sun.altitude)
        // Without the cloud shader the whole sky greys over instead.
        val haze = if (clouds == null) maxOf(cover, fog) else fog
        val tones = SkyTones(scene.sun.altitude.toFloat(), maxOf(cover, fog), gloom)
        field.draw(this, matrix, focal, centres, spread, color, tones, sun, overCamera)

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

        val body = project(centres[centres.size / 2])
        val towardsSun = project(FloatArray(3) { centres[centres.size / 2][it] * 0.99f + sun[it] * 0.01f })
        if (!overCamera) {
            val time = clock.time
            val starFade = tones.starlight * (1f - haze) * (1f - smoothStep(0.85f, 1f, cover))
            stars?.draw(this, matrix, scene.starTurn, focal, starFade, time)
            if (scene.moonPhase != null && body != null) drawMoonDisc(body, towardsSun, scene.moonPhase, tones.moonShade, 1f)
            if (clouds != null) {
                val centre = centres[centres.size / 2]
                val light = if (target.body == SkyBody.MOON && scene.sun.altitude < 0 && centre[2] > 0f) {
                    CloudLight(centre, MOON_COLOR, 0.35f * MoonPhase.illumination(scene.moonPhase ?: 0.0).toFloat())
                } else {
                    CloudLight(sun, SUN_COLOR, 0.35f * smoothStep(-8f, 4f, scene.sun.altitude.toFloat()) * (1f - 0.7f * cover))
                }
                clouds.draw(this, matrix, focal, tones, cover, fog, clock.driftEast, clock.driftNorth, light)
            }
            if (scene.moonPhase != null && body != null && maxOf(cover, fog) > 0.02f) {
                drawMoonDisc(body, towardsSun, scene.moonPhase, tones.moonShade, MOON_THROUGH_CLOUD)
            }
        } else if (scene.moonPhase != null && body != null) {
            drawCircle(MOON_COLOR, MOON_DISC_DP.dp.toPx(), body, style = Stroke(3.dp.toPx()))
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
                color,
            )
        }

        val centre = centres[centres.size / 2]
        if (body == null || body.x !in 0f..size.width || body.y !in 0f..size.height) {
            drawGuide(matrix, centre, color)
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

    fun draw(scope: DrawScope, matrix: FloatArray, focal: Float, centres: List<FloatArray>, spread: Double, color: Color, tones: SkyTones, sun: FloatArray, overCamera: Boolean) = with(scope) {
        val height = (FIELD_WIDTH * size.height / size.width).roundToInt().coerceIn(1, FIELD_WIDTH * 3)
        val target = bitmap?.takeIf { it.height == height }
            ?: Bitmap.createBitmap(FIELD_WIDTH, height, Bitmap.Config.ARGB_8888).also {
                bitmap = it
                pixels = IntArray(FIELD_WIDTH * height)
            }
        val limit = cos(Math.toRadians(spread)).toFloat()
        val glow = color.toArgb()
        val zenith = tones.zenith.toArgb()
        val horizon = tones.horizon.toArgb()
        val ground = tones.ground.toArgb()
        val dusk = tones.dusk.toArgb()
        for (row in 0 until height) {
            val dy = -((row + 0.5f) / height * size.height - center.y) / focal
            for (column in 0 until FIELD_WIDTH) {
                val dx = ((column + 0.5f) / FIELD_WIDTH * size.width - center.x) / focal
                val length = sqrt(dx * dx + dy * dy + 1f)
                val east = (matrix[0] * dx + matrix[1] * dy - matrix[2]) / length
                val north = (matrix[3] * dx + matrix[4] * dy - matrix[5]) / length
                val up = (matrix[6] * dx + matrix[7] * dy - matrix[8]) / length
                var closest = -1f
                for (centre in centres) {
                    closest = maxOf(closest, east * centre[0] + north * centre[1] + up * centre[2])
                }
                val base = if (up >= 0f) {
                    val height = sqrt(up.coerceAtMost(1f))
                    val facing = 0.5f + 0.5f * (east * sun[0] + north * sun[1] + up * sun[2])
                    val warmth = tones.duskStrength * (1f - height) * facing * facing
                    mix(mix(horizon, zenith, height), dusk, warmth.coerceIn(0f, 1f))
                } else {
                    ground
                }
                var strength = 0f
                if (closest > limit) {
                    val near = 1f - (acos(closest.coerceAtMost(1f)) / Math.toRadians(spread).toFloat())
                    strength = sqrt(near * near * (3f - 2f * near)) * GLOW_STRENGTH
                    if (up < 0f) strength *= 0.3f
                }
                pixels[row * FIELD_WIDTH + column] = if (overCamera) {
                    ((strength * 255).toInt() shl 24) or (glow and 0xFFFFFF)
                } else {
                    mix(base, glow, strength)
                }
            }
        }
        target.setPixels(pixels, 0, FIELD_WIDTH, 0, 0, FIELD_WIDTH, height)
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

private fun timeWindow(event: SkyEvent, target: SkyTarget): List<Long> {
    val (start, end) = when {
        target.body == SkyBody.RADIANT -> event.timeMillis - 4 * HOUR_MS to event.timeMillis + 8 * HOUR_MS
        event.kind == SkyEventKind.MOON -> event.timeMillis to event.timeMillis + DateUtils.DAY_IN_MILLIS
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

private fun initialIndex(event: SkyEvent, target: SkyTarget, location: WeatherLocation, times: List<Long>, positions: List<SkyPosition>): Int {
    val now = System.currentTimeMillis()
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
