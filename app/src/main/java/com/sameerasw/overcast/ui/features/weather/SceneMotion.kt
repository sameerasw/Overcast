package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.weather.effects.FPS_CALM
import com.sameerasw.overcast.weather.effects.FPS_SMOOTH
import com.sameerasw.overcast.weather.effects.ambientTicks
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.ScenePlace
import com.sameerasw.overcast.weather.scene.ScenePlanes
import com.sameerasw.overcast.weather.scene.ScenePlanesStore
import com.sameerasw.overcast.weather.scene.planes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.tanh

internal const val SCENE_ASPECT = PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH
internal val SCENE_REACH = 12.dp
private val SCENE_SINK = 28.dp

private const val SAMPLE_US = 16_000
private const val STILL_RATE = 0.035f
private const val FULL_TURN = 0.25f
private const val MAX_ANGLE = 0.6f
private const val RECENTRE_S = 2.5f
private const val SMOOTHING_S = 0.06f

// About half a pixel for the nearest plane. Anything less would redraw the scene for a hand that's merely holding the phone.
private const val MIN_CHANGE = 0.012f
private const val WHEEL_DEGREES_S = 5f
private const val CALM_KPH = 2.0
private const val BLADE_DEGREES_PER_KPH = 1.6
private const val MIN_BLADE_DEGREES_S = 8f
private const val MAX_BLADE_DEGREES_S = 75f

// Blades stand still in calm air and stop speeding up in a storm.
private fun bladeSpeed(windKph: Double): Float = if (windKph < CALM_KPH) 0f else (windKph * BLADE_DEGREES_PER_KPH).toFloat().coerceIn(MIN_BLADE_DEGREES_S, MAX_BLADE_DEGREES_S)

internal class SceneMotion {
    var turn by mutableFloatStateOf(0f)
    private var angle = 0f
    private var smoothed = 0f
    var bladeTurn by mutableFloatStateOf(0f)
        private set
    var wheelTurn by mutableFloatStateOf(0f)
        private set

    // Turning the phone builds up an angle that slowly returns to the middle, so any way of holding it feels neutral.
    fun advance(rate: Float, dt: Float) {
        val moved = if (abs(rate) < STILL_RATE) 0f else rate * dt
        angle = ((angle + moved) * exp(-dt / RECENTRE_S)).coerceIn(-MAX_ANGLE, MAX_ANGLE)
        smoothed += (tanh(angle / FULL_TURN) - smoothed) * (1f - exp(-dt / SMOOTHING_S))
        if (abs(smoothed) < MIN_CHANGE) turn = 0f else if (abs(smoothed - turn) > MIN_CHANGE) turn = smoothed
    }

    fun spin(windKph: Double, dt: Float) {
        bladeTurn = (bladeTurn + bladeSpeed(windKph) * dt) % 360f
        wheelTurn = (wheelTurn + WHEEL_DEGREES_S * dt) % 360f
    }
}

@Composable
internal fun rememberWeatherMotionAllowed(): Boolean {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    return remember(settingsVersion) { settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(context) }
}

@Composable
internal fun rememberSceneMotion(collapse: () -> Float): SceneMotion? {
    val context = LocalContext.current
    val view = LocalView.current
    val allowed = rememberWeatherMotionAllowed() && !CompatibilityMode.reducedMotion && !CompatibilityMode.stillEffects
    val motion = remember(allowed) { if (allowed) SceneMotion() else null }
    val currentCollapse by rememberUpdatedState(collapse)
    val shown by remember { derivedStateOf { sceneVisibility(currentCollapse()) > 0f } }
    LifecycleResumeEffect(motion, shown) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = manager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val listener = object : SensorEventListener {
            private var last = 0L

            override fun onSensorChanged(event: SensorEvent) {
                val dt = if (last == 0L) 0f else ((event.timestamp - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
                last = event.timestamp
                val rate = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> -event.values[0]
                    Surface.ROTATION_180 -> -event.values[1]
                    Surface.ROTATION_270 -> event.values[0]
                    else -> event.values[1]
                }
                motion?.advance(rate, dt)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (motion != null && shown && sensor != null) manager.registerListener(listener, sensor, SAMPLE_US)
        onPauseOrDispose { manager.unregisterListener(listener) }
    }
    return motion
}

@Composable
internal fun SpinEffect(planes: ScenePlanes, motion: SceneMotion?, windKph: Double, collapse: () -> Float) {
    val currentWind by rememberUpdatedState(windKph)
    val currentCollapse by rememberUpdatedState(collapse)
    LaunchedEffect(planes, motion) {
        if (motion == null || !planes.spins) return@LaunchedEffect
        val fps = if (planes.hasBlades) FPS_SMOOTH else FPS_CALM
        ambientTicks({ fps }, 0f, { sceneVisibility(currentCollapse()) > 0f }) { _, dt, _ -> motion.spin(currentWind, dt) }
    }
}

// Null until its shapes are read. Shared by everything on screen that shows the same scene.
@Composable
internal fun rememberScenePlanes(scene: LocationScene): ScenePlanes? {
    val context = LocalContext.current.applicationContext
    val planes by produceState(ScenePlanesStore.peek(scene), scene) {
        value = withContext(Dispatchers.Default) { ScenePlanesStore.get(context, scene) }
    }
    return planes
}

// Counts up whenever the planes' pictures for this width are ready.
@Composable
internal fun rememberPreparedPlanes(planes: ScenePlanes, widthPx: Int): Int {
    val reach = with(LocalDensity.current) { SCENE_REACH.toPx() }
    var version by remember(planes) { mutableIntStateOf(0) }
    LaunchedEffect(planes, widthPx) {
        if (widthPx <= 0) return@LaunchedEffect
        val width = widthPx + 2 * reach
        withContext(Dispatchers.Default) { planes.prepare(ceil(width).toInt(), ceil(width * SCENE_ASPECT).toInt()) }
        version++
    }
    return version
}

// Drawn a little wider than the screen, so the edges stay covered when the planes move. A scene taller than its area is centred.
internal fun DrawScope.scenePlace(motion: SceneMotion?, collapse: Float, below: Float = 0f): ScenePlace {
    val reach = SCENE_REACH.toPx()
    val width = size.width + 2 * reach
    val height = width * SCENE_ASPECT
    val shown = size.height - below
    val bottom = shown + ((size.width * SCENE_ASPECT - shown) / 2f).coerceAtLeast(0f)
    return ScenePlace(
        left = -reach,
        top = bottom - height,
        width = width,
        height = height,
        shift = (motion?.turn ?: 0f) * reach,
        sink = if (motion == null) 0f else collapse * SCENE_SINK.toPx(),
    )
}
