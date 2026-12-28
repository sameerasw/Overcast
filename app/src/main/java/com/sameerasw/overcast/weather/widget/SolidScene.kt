package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.vectorResource
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.sameerasw.overcast.ui.features.weather.drawableRes
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.PlaceScene
import kotlin.math.ceil

internal class SceneShape(val path: Path, val shade: Float)

private fun shape(nodes: List<PathNode>, evenOdd: Boolean, shade: Float): SceneShape {
    val path = nodes.toPath().asAndroidPath()
    path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
    return SceneShape(path, shade)
}

internal fun LocationScene.solid(context: Context): SolidScene = SolidScene(
    when (this) {
        is LocationScene.Generic ->
            ImageVector.vectorResource(context.theme, context.resources, type.drawableRes).root.filterIsInstance<VectorPath>()
                .map { shape(it.pathData, it.pathFillType == PathFillType.EvenOdd, it.fillAlpha) }
        is LocationScene.Place -> place.scene.map { shape(it.nodes, it.evenOdd, it.alpha) }
    },
)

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
