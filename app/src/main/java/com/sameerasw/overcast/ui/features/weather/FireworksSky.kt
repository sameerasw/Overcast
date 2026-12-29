package com.sameerasw.overcast.ui.features.weather

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.DeviceUtils
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.effects.FIREWORKS_SHOW_S
import com.sameerasw.overcast.weather.effects.FIREWORKS_STILL_S
import com.sameerasw.overcast.weather.effects.FPS_MAX
import com.sameerasw.overcast.weather.effects.SOLID_COVER
import com.sameerasw.overcast.weather.effects.WeatherEffectHaptics
import com.sameerasw.overcast.weather.effects.ambientTicks
import com.sameerasw.overcast.weather.effects.drawFireworkGlow
import com.sameerasw.overcast.weather.effects.drawFireworks
import com.sameerasw.overcast.weather.effects.emitFireworkHaptics
import com.sameerasw.overcast.weather.effects.isNewYearsDay
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import kotlinx.coroutines.delay
import kotlin.math.abs

private const val MAX_DRIFT_S = 0.25f

internal object FireworksTrigger {
    var startedAt by mutableLongStateOf(0L)
        private set
    var armed by mutableStateOf(false)
        private set

    val elapsed: Float get() = (SystemClock.elapsedRealtime() - startedAt) / 1000f
    val isPlaying: Boolean get() = startedAt > 0L && elapsed < FIREWORKS_SHOW_S

    // Stays armed until New Year's Day, so an app left open overnight still starts at midnight.
    fun arm() {
        if (!isPlaying) armed = true
    }

    fun start() {
        armed = false
        startedAt = SystemClock.elapsedRealtime()
    }
}

internal class FireworksShow {
    var time by mutableFloatStateOf(FireworksTrigger.elapsed)
    var finished by mutableStateOf(false)

    fun DrawScope.drawGlow(area: Size) = drawFireworkGlow(time, area, Offset(0f, size.height - area.height))
}

@Composable
internal fun rememberFireworksShow(snapshot: WeatherSnapshot?, collapse: () -> Float, haptics: WeatherEffectHaptics?): FireworksShow? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val simulated = remember(settingsVersion) { settings.isFireworksSimulated() }
    val enabled = remember(settingsVersion) { settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(context) }
    val minute by rememberMinuteClock()
    val currentCollapse by rememberUpdatedState(collapse)
    val currentHaptics by rememberUpdatedState(haptics)
    val active = enabled && snapshot != null && (simulated || isNewYearsDay(minute, WeatherTime.zoneOf(snapshot)))
    val armed = FireworksTrigger.armed
    val startedAt = FireworksTrigger.startedAt
    LaunchedEffect(active, armed) {
        if (active && armed) FireworksTrigger.start()
    }
    val still = CompatibilityMode.stillEffects || CompatibilityMode.reducedMotion
    val show = remember(active, startedAt) { if (active && FireworksTrigger.isPlaying) FireworksShow() else null }
    LaunchedEffect(show) {
        if (show == null) return@LaunchedEffect
        delay(((FIREWORKS_SHOW_S - FireworksTrigger.elapsed) * 1000).toLong())
        show.finished = true
    }
    LaunchedEffect(show, still) {
        if (show == null) return@LaunchedEffect
        if (still) {
            show.time = FIREWORKS_STILL_S
        } else {
            ambientTicks({ FPS_MAX }, 0f, { sceneVisibility(currentCollapse()) > 0f }) { _, dt, _ ->
                val previous = show.time
                val next = previous + dt
                val elapsed = FireworksTrigger.elapsed
                show.time = if (abs(elapsed - next) > MAX_DRIFT_S) elapsed else next
                currentHaptics?.let { emitFireworkHaptics(it, previous, show.time) }
            }
        }
    }
    return show?.takeUnless { it.finished }
}

@Composable
internal fun BoxScope.FireworksSky(show: FireworksShow, scene: LocationScene?, collapse: () -> Float) {
    val cover = scene?.let { rememberScenePainter(it) }
    val coverPaint = remember {
        Paint().apply {
            blendMode = BlendMode.DstOut
            colorFilter = ColorFilter.colorMatrix(ColorMatrix(SOLID_COVER))
        }
    }
    Canvas(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(SCENE_AREA_HEIGHT)
            .graphicsLayer {
                translationY = -collapse() * 30.dp.toPx()
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        drawFireworks(show.time, fade = sceneVisibility(collapse()))
        cover?.let { drawCover(it, coverPaint) }
    }
}

// Placed like the scene's FillWidth image, which is centred when it's taller than the area.
private fun DrawScope.drawCover(scene: Painter, paint: Paint) {
    val height = size.width * scene.intrinsicSize.height / scene.intrinsicSize.width
    val top = size.height - minOf(height, size.height) / 2f - height / 2f
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(Offset.Zero, size), paint)
        translate(top = top) {
            with(scene) { draw(Size(size.width, height)) }
        }
        canvas.restore()
    }
}
