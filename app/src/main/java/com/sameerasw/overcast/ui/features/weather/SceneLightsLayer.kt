package com.sameerasw.overcast.ui.features.weather

import android.os.SystemClock
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.sameerasw.overcast.weather.effects.FPS_CALM
import com.sameerasw.overcast.weather.effects.ambientTicks
import com.sameerasw.overcast.weather.effects.fireworkFlares
import com.sameerasw.overcast.weather.effects.stormShade
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneLights
import com.sameerasw.overcast.weather.scene.ScenePlanes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val LIGHTS_FADE_START = 0.8f
private const val LAKE_FADE_START = 0.9f
private const val OPEN_WATER_FADE_START = 0.92f
internal const val LIGHTS_FADING_MS = 40L
internal const val LIGHTS_IDLE_MS = 400L

internal fun lightsFadeStart(place: PlaceScene): Float = when {
    place.waterRunsOn -> OPEN_WATER_FADE_START
    place.hasWater -> LAKE_FADE_START
    else -> LIGHTS_FADE_START
}

private class LightsState {
    var revision by mutableIntStateOf(0)
    var isDark by mutableStateOf(false)
    var time by mutableFloatStateOf(0f)
}

// The silhouettes fade out towards the bottom sooner than the lights do, or the water would hardly show any.
@Composable
internal fun BoxScope.SceneLightsLayer(
    scene: LocationScene,
    planes: ScenePlanes,
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    palette: WeatherPalette,
    collapse: () -> Float,
    motion: SceneMotion?,
    atmosphere: SceneAtmosphere,
    fireworks: FireworksShow?,
) {
    val place = (scene as? LocationScene.Place)?.place ?: return
    val lights by produceState<SceneLights?>(null, place) { value = withContext(Dispatchers.Default) { SceneLights.of(place) } }
    val shown = lights ?: return
    val state = remember(shown) { LightsState() }
    val currentSnapshot by rememberUpdatedState(snapshot)
    val currentNow by rememberUpdatedState(now)
    val currentCollapse by rememberUpdatedState(collapse)
    val animate = motion != null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(shown, animate, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                var fading = false
                if (sceneVisibility(currentCollapse()) > 0f) {
                    val moment = currentSnapshot?.let { NightMoment.of(it, currentNow()) }
                    fading = withContext(Dispatchers.Default) { shown.step(moment, SystemClock.uptimeMillis(), animate) }
                    state.isDark = shown.isDark
                    state.revision = shown.revision
                }
                delay(if (fading) LIGHTS_FADING_MS else LIGHTS_IDLE_MS)
            }
        }
    }
    LaunchedEffect(shown, animate) {
        if (animate && shown.moves) {
            ambientTicks({ FPS_CALM }, 0f, { (state.isDark || place.hasWater) && sceneVisibility(currentCollapse()) > 0f }) { time, _, _ -> state.time = time }
        }
    }
    val below = if (place.waterRunsOn) PlaceScene.WATER_BELOW else 0f
    Spacer(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .sceneHeight(below)
            .graphicsLayer {
                alpha = sceneVisibility(collapse())
                translationY = -collapse() * 30.dp.toPx()
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawBehind {
                state.revision
                val flash = atmosphere.flash
                planes.haze = atmosphere.haze * (1f - flash)
                val flares = if (place.hasWater) fireworks?.let { fireworkFlares(it.time, Size(size.width, SCENE_AREA_HEIGHT.toPx())) }.orEmpty() else emptyList()
                val belowPx = (size.width + 2 * SCENE_REACH.toPx()) * below / PlaceScene.SCENE_WIDTH
                drawSceneLights(shown, planes, motion, collapse(), state.time, stormShade(sceneTint(palette), flash).toArgb(), belowPx, flares)
                val bottom = size.height - belowPx
                val height = minOf(size.width * SCENE_ASPECT, bottom)
                drawRect(
                    Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = bottom - height * (1f - lightsFadeStart(place)), endY = size.height),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
