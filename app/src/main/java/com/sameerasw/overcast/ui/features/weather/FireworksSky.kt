package com.sameerasw.overcast.ui.features.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.sameerasw.overcast.weather.effects.FIREWORKS_STILL_S
import com.sameerasw.overcast.weather.effects.FPS_MAX
import com.sameerasw.overcast.weather.effects.SOLID_COVER
import com.sameerasw.overcast.weather.effects.WeatherEffectHaptics
import com.sameerasw.overcast.weather.effects.ambientTicks
import com.sameerasw.overcast.weather.effects.drawFireworkGlow
import com.sameerasw.overcast.weather.effects.drawFireworks
import com.sameerasw.overcast.weather.effects.emitFireworkHaptics
import com.sameerasw.overcast.weather.effects.fireworksLevel
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene

private const val CLOCK_LAG_MS = 2 * 60_000L

internal class FireworksShow(val level: Float) {
    var time by mutableFloatStateOf(0f)

    fun DrawScope.drawGlow(area: Size) = drawFireworkGlow(time, level, area, Offset(0f, size.height - area.height))
}

@Composable
internal fun rememberFireworksShow(snapshot: WeatherSnapshot?, now: () -> Long, collapse: () -> Float, haptics: WeatherEffectHaptics?): FireworksShow? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val simulated = remember(settingsVersion) { settings.isFireworksSimulated() }
    val enabled = remember(settingsVersion) { settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(context) }
    val minute by rememberMinuteClock()
    val currentCollapse by rememberUpdatedState(collapse)
    val currentHaptics by rememberUpdatedState(haptics)
    val level by remember(snapshot, now, simulated, enabled) {
        derivedStateOf {
            val shown = now()
            // The screen's own clock can run up to a minute behind, which would miss midnight.
            val time = if (minute - shown in 0..CLOCK_LAG_MS) minute else shown
            when {
                !enabled || snapshot == null -> 0f
                simulated -> 1f
                else -> fireworksLevel(time, WeatherTime.zoneOf(snapshot), skyState(snapshot, time)?.second?.not() ?: !snapshot.isDay)
            }
        }
    }
    val still = CompatibilityMode.stillEffects || CompatibilityMode.reducedMotion
    val show = remember(level) { if (level > 0f) FireworksShow(level) else null }
    LaunchedEffect(show, still) {
        if (show == null) return@LaunchedEffect
        if (still) {
            show.time = FIREWORKS_STILL_S
        } else {
            ambientTicks({ FPS_MAX }, 0f, { sceneVisibility(currentCollapse()) > 0f }) { time, _, _ ->
                currentHaptics?.let { emitFireworkHaptics(it, show.time, time, show.level) }
                show.time = time
            }
        }
    }
    return show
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
        drawFireworks(show.time, show.level, fade = sceneVisibility(collapse()))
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
