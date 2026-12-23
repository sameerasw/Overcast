package com.sameerasw.overcast.weather.scene

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.toPath
import kotlin.math.abs

class SceneDrawable(layers: List<SceneLayer>) : Drawable() {
    private val paths = layers.map { layer ->
        val path = layer.nodes.toPath().asAndroidPath()
        path.fillType = if (layer.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        path to layer.alpha
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap: Bitmap? = null

    override fun draw(canvas: Canvas) {
        val area = bounds
        if (area.isEmpty) return
        canvas.drawBitmap(render(area.width(), area.height()), null, area, bitmapPaint)
    }

    // Parallax rounds the bounds up or down by a pixel, which isn't worth drawing every path again for.
    private fun render(width: Int, height: Int): Bitmap {
        bitmap?.takeIf { abs(it.width - width) <= 2 && abs(it.height - height) <= 2 }?.let { return it }
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paths.forEach { (path, alpha) ->
            paint.color = Color.argb((alpha * 255).toInt(), 0, 0, 0)
            canvas.drawPath(path, paint)
        }
        bitmap = result
        return result
    }

    override fun setTintList(tint: ColorStateList?) {
        bitmapPaint.colorFilter = tint?.let { PorterDuffColorFilter(it.defaultColor, PorterDuff.Mode.SRC_IN) }
        invalidateSelf()
    }

    override fun setAlpha(alpha: Int) {
        bitmapPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bitmapPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
