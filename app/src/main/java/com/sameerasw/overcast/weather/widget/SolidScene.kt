package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneShape
import com.sameerasw.overcast.weather.scene.SceneStills
import com.sameerasw.overcast.weather.scene.SceneWeather
import com.sameerasw.overcast.weather.scene.shapes
import kotlin.math.ceil

private const val FAR_ALPHA = 0.1f
private const val NEAR_ALPHA = 0.32f

internal fun LocationScene.solid(context: Context): SolidScene = SolidScene(shapes(context))

// The scene as it looks right now, with its lights and snow.
internal fun WidgetWeather.solidScene(context: Context): SolidScene? = scene?.let { scene ->
    val moment = snapshot?.let { NightMoment.of(it, now) }
    val snow = snapshot?.let { SceneWeather.of(it).snow } ?: 0f
    SolidScene(scene.shapes(context)) { width, snowColor -> SceneStills.overlay(context, scene, width, moment, snow, snowColor) }
}

// A nearer, darker layer replaces what it covers. A fainter one on top of a darker one is a detail, so it only darkens it.
internal fun solidShade(below: Float, shade: Float): Float = if (shade >= below) shade else below + (1 - below) * shade

// Scenes are drawn in see-through layers. Here each layer becomes a solid shade instead, so nothing shows through it.
internal class SolidScene(private val shapes: List<SceneShape>, val overlay: (width: Int, snowColor: Int) -> Bitmap? = { _, _ -> null }) {
    fun draw(width: Int, far: Int, near: Int): Bitmap = shaded(width) { cover, shade ->
        ColorUtils.setAlphaComponent(ColorUtils.blendARGB(far, near, shade), (cover * 255).toInt().coerceIn(0, 255))
    }

    // White, to be tinted later. Nearer layers are less see-through, which keeps their depth in a single colour.
    fun silhouette(width: Int): Bitmap = shaded(width) { cover, shade ->
        ColorUtils.setAlphaComponent(Color.WHITE, (cover * (FAR_ALPHA + (NEAR_ALPHA - FAR_ALPHA) * shade) * 255).toInt().coerceIn(0, 255))
    }

    private inline fun shaded(width: Int, pixel: (cover: Float, shade: Float) -> Int): Bitmap {
        val height = ceil(width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH).toInt().coerceAtLeast(1)
        val layer = createBitmap(width, height)
        val canvas = Canvas(layer)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pixels = IntArray(width * height)
        val shades = FloatArray(pixels.size)
        val covers = FloatArray(pixels.size)
        shapes.forEach { shape ->
            layer.eraseColor(Color.TRANSPARENT)
            canvas.drawPath(shape.path, paint)
            layer.getPixels(pixels, 0, width, 0, 0, width, height)
            for (i in pixels.indices) {
                val cover = (pixels[i] ushr 24) / 255f
                if (cover == 0f) continue
                val below = if (covers[i] > 0f) shades[i] / covers[i] else 0f
                shades[i] = shades[i] * (1 - cover) + solidShade(below, shape.shade) * cover
                covers[i] += (1 - covers[i]) * cover
            }
        }
        for (i in pixels.indices) {
            pixels[i] = if (covers[i] == 0f) Color.TRANSPARENT else pixel(covers[i], (shades[i] / covers[i]).coerceIn(0f, 1f))
        }
        layer.setPixels(pixels, 0, width, 0, 0, width, height)
        return layer
    }
}
