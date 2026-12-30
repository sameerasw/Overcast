package com.sameerasw.overcast.ui.features.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.SceneWeather
import kotlin.math.abs
import kotlin.math.roundToInt

// Snow that's already lying when the scene first appears, and the seconds it takes to build up in full.
internal const val SNOW_HEAD_START = 0.35f
internal const val SNOW_BUILD_S = 45f
private const val SNOW_STEPS = 12
private const val HAZE_MS = 2_000

internal class SceneAtmosphere(haze: State<Float>, snow: State<Float>, private val lightning: State<Float>) {
    val haze by haze
    val snow by snow
    val flash: Float get() = lightning.value
}

@Composable
internal fun rememberSceneAtmosphere(snapshot: WeatherSnapshot?, animate: Boolean, lightning: State<Float>): SceneAtmosphere {
    val weather = remember(snapshot?.condition, snapshot?.humidity) { snapshot?.let { SceneWeather.of(it) } ?: SceneWeather.Clear }
    val haze = animateFloatAsState(weather.haze, if (animate) tween(HAZE_MS) else snap(), label = "sceneHaze")
    val lying = remember { Animatable(0f) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(weather.snow, animate, snapshot != null) {
        if (snapshot == null) return@LaunchedEffect
        if (!started || !animate) lying.snapTo(if (animate) weather.snow * SNOW_HEAD_START else weather.snow)
        started = true
        lying.animateTo(weather.snow, tween((abs(weather.snow - lying.value) * SNOW_BUILD_S * 1000).toInt(), easing = LinearEasing))
    }
    val snow = remember { derivedStateOf { (lying.value * SNOW_STEPS).roundToInt() / SNOW_STEPS.toFloat() } }
    return remember(haze, snow, lightning) { SceneAtmosphere(haze, snow, lightning) }
}

internal fun snowTint(palette: WeatherPalette): Color =
    if (palette.isLight) Color.White else lerp(sceneTint(palette), Color.White, 0.55f + 0.4f * (palette.glow.luminance() * 2.5f).coerceAtMost(1f))
