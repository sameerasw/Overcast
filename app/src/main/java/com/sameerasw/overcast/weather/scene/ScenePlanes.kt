package com.sameerasw.overcast.weather.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.vectorResource
import com.sameerasw.overcast.ui.features.weather.drawableRes
import kotlin.math.ceil

private const val SHADE_STEP = 0.04f
private const val FAR_SHARE = 0.15f

internal class SceneShape(val path: Path, val shade: Float)

private fun shape(nodes: List<PathNode>, evenOdd: Boolean, shade: Float): SceneShape {
    val path = nodes.toPath().asAndroidPath()
    path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
    return SceneShape(path, shade)
}

internal fun LocationScene.shapes(context: Context): List<SceneShape> = when (this) {
    is LocationScene.Generic ->
        ImageVector.vectorResource(context.theme, context.resources, type.drawableRes).root.filterIsInstance<VectorPath>()
            .map { shape(it.pathData, it.pathFillType == PathFillType.EvenOdd, it.fillAlpha) }
    is LocationScene.Place -> place.scene.map { shape(it.nodes, it.evenOdd, it.alpha) }
}

internal fun LocationScene.planes(context: Context): ScenePlanes {
    val shapes = shapes(context)
    return ScenePlanes(shapes, (this as? LocationScene.Place)?.place?.planes ?: planeSizes(shapes.map { it.shade }))
}

// Each darker layer is nearer. A fainter one on top of it is a detail, so it moves along with it.
internal fun planeSizes(shades: List<Float>): List<Int> {
    val sizes = mutableListOf<Int>()
    var darkest = 0f
    shades.forEach { shade ->
        if (sizes.isEmpty() || shade > darkest + SHADE_STEP) sizes += 1 else sizes[sizes.lastIndex]++
        darkest = maxOf(darkest, shade)
    }
    return sizes
}

// 0 for the farthest plane and 1 for the nearest.
internal fun planeDepths(shades: List<Float>, sizes: List<Int>): List<Float> {
    var from = 0
    val nearest = sizes.map { size -> shades.subList(from, from + size).max().also { from += size } }
    val low = nearest.min()
    val range = nearest.max() - low
    return nearest.map { if (range > 0f) (it - low) / range else 1f }
}

internal class ScenePlanes(shapes: List<SceneShape>, sizes: List<Int>) {
    private class Plane(val shapes: List<SceneShape>, val depth: Float) {
        var bitmap: Bitmap? = null
        var solid: Bitmap? = null
    }

    private val planes: List<Plane>

    init {
        val depths = planeDepths(shapes.map { it.shade }, sizes)
        var from = 0
        planes = sizes.mapIndexed { index, size -> Plane(shapes.subList(from, from + size), depths[index]).also { from += size } }
    }

    // The nearest plane moves by the whole shift and the farthest by a small part of it. Sinking lowers the far planes behind the near ones.
    fun draw(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        val w = ceil(width).toInt()
        val h = ceil(height).toInt()
        if (w <= 0 || h <= 0) return
        planes.forEachIndexed { index, plane ->
            val image = plane.bitmap?.takeIf { it.fits(w, h) } ?: plane.render(w, h) { it.shade }.also { plane.bitmap = it }
            canvas.drawBitmap(image, left + shiftOf(index, shift), top + sinkOf(index, sink), paint)
        }
    }

    // One plane without its see-through shade, for hiding what's behind it.
    fun drawSolid(canvas: Canvas, index: Int, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        val w = ceil(width).toInt()
        val h = ceil(height).toInt()
        if (w <= 0 || h <= 0) return
        val plane = planes[index]
        val image = plane.solid?.takeIf { it.fits(w, h) } ?: plane.render(w, h) { 1f }.also { plane.solid = it }
        canvas.drawBitmap(image, left + shiftOf(index, shift), top + sinkOf(index, sink), paint)
    }

    fun shiftOf(index: Int, shift: Float): Float = shift * (FAR_SHARE + (1f - FAR_SHARE) * planes[index].depth)

    fun sinkOf(index: Int, sink: Float): Float = sink * (1f - planes[index].depth)

    private fun Bitmap.fits(w: Int, h: Int) = width == w && height == h

    private fun Plane.render(width: Int, height: Int, shade: (SceneShape) -> Float): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(result)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        shapes.forEach { shape ->
            paint.alpha = (shade(shape) * 255).toInt()
            canvas.drawPath(shape.path, paint)
        }
        return result
    }
}
