package com.sameerasw.overcast.ui.features.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.SceneStills
import com.sameerasw.overcast.weather.scene.SceneWeather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal const val WIDE_OVERLAY_PX = 1080
internal const val CARD_OVERLAY_PX = 640

@Composable
internal fun rememberSceneOverlay(scene: LocationScene?, snapshot: WeatherSnapshot, time: Long, palette: WeatherPalette): ImageBitmap? =
    rememberSceneOverlay(scene, NightMoment.of(snapshot, time), SceneWeather.of(snapshot).snow, snowTint(palette).toArgb(), WIDE_OVERLAY_PX)

@Composable
internal fun rememberSceneOverlay(scene: LocationScene?, moment: NightMoment?, snow: Float, snowColor: Int, width: Int): ImageBitmap? {
    val context = LocalContext.current
    val overlay by produceState<ImageBitmap?>(null, scene, moment, snow, snowColor, width) {
        value = scene?.let { withContext(Dispatchers.Default) { SceneStills.overlay(context, it, width, moment, snow, snowColor) } }?.asImageBitmap()
    }
    return overlay
}

// Goes inside whatever fades the scene, so both fade together.
internal fun Modifier.sceneOverlay(overlay: ImageBitmap?): Modifier = if (overlay == null) this else drawWithContent {
    drawContent()
    val height = size.width * SCENE_ASPECT
    drawImage(
        overlay,
        dstOffset = IntOffset(0, ((size.height - height) / 2f).roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), height.roundToInt()),
    )
}
