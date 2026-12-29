package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.PlaceScene
import com.sameerasw.overcast.weather.scene.SceneShape
import com.sameerasw.overcast.weather.scene.shapes
import kotlin.math.ceil

internal fun LocationScene.solid(context: Context): SolidScene = SolidScene(shapes(context))

// A nearer, darker layer replaces what it covers. A fainter one on top of a darker one is a detail, so it only darkens it.
internal fun solidShade(below: Float, shade: Float): Float = if (shade >= below) shade else below + (1 - below) * shade

// Scenes are drawn in see-through layers. Here each layer becomes a solid shade instead, so nothing shows through it.
internal class SolidScene(private val shapes: List<SceneShape>) {
    fun draw(width: Int, far: Int, near: Int): Bitmap {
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
            pixels[i] = if (covers[i] == 0f) {
                Color.TRANSPARENT
            } else {
                val color = ColorUtils.blendARGB(far, near, (shades[i] / covers[i]).coerceIn(0f, 1f))
                ColorUtils.setAlphaComponent(color, (covers[i] * 255).toInt().coerceIn(0, 255))
            }
        }
        layer.setPixels(pixels, 0, width, 0, 0, width, height)
        return layer
    }
}
