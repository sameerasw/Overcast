package com.sameerasw.overcast.ui.features.weather

import android.graphics.Paint as NativePaint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.effects.SOLID_COVER
import com.sameerasw.overcast.weather.effects.SkyTraffic
import com.sameerasw.overcast.weather.effects.drawSkyTraffic
import com.sameerasw.overcast.weather.effects.isBusy
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import kotlinx.coroutines.delay
import kotlin.random.Random

private const val QUIET_SKY_MS = 500L
internal const val TRAFFIC_SESSIONS = 10_000

// Draws in the sky and cuts away whatever the scene stands in front of.
@Composable
internal fun BoxScope.BehindScene(scene: LocationScene?, motion: SceneMotion?, collapse: () -> Float, draw: DrawScope.() -> Unit) {
    val cover = scene?.let { rememberScenePlanes(it) }
    val planePaint = remember { NativePaint(NativePaint.FILTER_BITMAP_FLAG) }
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
        draw()
        cover?.let { planes ->
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(Offset.Zero, size), coverPaint)
                drawScenePlanes(planes, planePaint, motion, collapse())
                canvas.restore()
            }
        }
    }
}

private class TrafficState {
    val session = Random.nextInt(TRAFFIC_SESSIONS)
    var traffic by mutableStateOf(SkyTraffic.None)
    var time by mutableFloatStateOf(0f)
    var isBusy by mutableStateOf(false)
}

@Composable
internal fun BoxScope.SkyTrafficLayer(
    scene: LocationScene?,
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    palette: WeatherPalette,
    collapse: () -> Float,
    motion: SceneMotion?,
) {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val simulated = remember(settingsVersion) { settings.isSkyTrafficSimulated() }
    val state = remember { TrafficState() }
    val currentSnapshot by rememberUpdatedState(snapshot)
    val currentNow by rememberUpdatedState(now)
    val currentCollapse by rememberUpdatedState(collapse)
    val animate = motion != null
    LaunchedEffect(animate, simulated) {
        state.isBusy = false
        if (!animate) return@LaunchedEffect
        var time = 0f
        var last = withFrameNanos { it }
        while (true) {
            if (!state.isBusy) delay(QUIET_SKY_MS)
            val frame = withFrameNanos { it }
            time += ((frame - last) / 1_000_000_000f).coerceIn(0f, 1f)
            last = frame
            if (!state.isBusy) {
                state.traffic = currentSnapshot?.let { SkyTraffic.of(NightMoment.of(it, currentNow()), it.condition, state.session, simulated) } ?: SkyTraffic.None
            }
            state.time = time
            state.isBusy = sceneVisibility(currentCollapse()) > 0f && state.traffic.isBusy(time)
        }
    }
    if (state.isBusy) {
        BehindScene(scene, motion, collapse) {
            drawSkyTraffic(state.traffic, state.time, sceneTint(palette), fade = sceneVisibility(collapse()))
        }
    }
}
