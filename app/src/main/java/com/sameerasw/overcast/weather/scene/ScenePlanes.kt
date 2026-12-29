package com.sameerasw.overcast.weather.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.vectorResource
import com.sameerasw.overcast.ui.features.weather.drawableRes
import kotlin.math.ceil
import kotlin.math.roundToInt

private const val SHADE_STEP = 0.04f
private const val FAR_SHARE = 0.15f
private const val HAZE_STRENGTH = 0.75f
private const val SNOW_DEPTH = 1.9f
private const val SHORE_CLEARANCE = 1.5f

internal class SceneShape(val path: Path, val shade: Float, val spinner: SceneSpinner? = null, val water: List<RectF> = emptyList())

private fun shape(nodes: List<PathNode>, evenOdd: Boolean, shade: Float, spinner: SceneSpinner? = null, water: List<RectF> = emptyList()): SceneShape {
    val path = nodes.toPath().asAndroidPath()
    path.fillType = if (evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
    return SceneShape(path, shade, spinner, water)
}

internal fun LocationScene.shapes(context: Context): List<SceneShape> = when (this) {
    is LocationScene.Generic ->
        ImageVector.vectorResource(context.theme, context.resources, type.drawableRes).root.filterIsInstance<VectorPath>()
            .map { shape(it.pathData, it.pathFillType == PathFillType.EvenOdd, it.fillAlpha) }
    is LocationScene.Place -> place.scene.map { layer ->
        shape(
            nodes = layer.nodes,
            evenOdd = layer.evenOdd,
            shade = layer.alpha,
            spinner = layer.spin?.let { (x, y) -> SceneSpinner(layer, x, y) },
            water = layer.waterAreas.map { (left, top, right, bottom) -> RectF(left, top, right, bottom) },
        )
    }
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
    private class Plane(shapes: List<SceneShape>, val depth: Float) {
        val still = shapes.filter { it.spinner == null }
        val spinning = shapes.filter { it.spinner != null }
        val water = shapes.flatMap { it.water }
        var bitmap: Bitmap? = null
        var solid: Bitmap? = null
        var snow: Bitmap? = null
        var snowDepth = 0
    }

    private val planes: List<Plane>
    val spins = shapes.any { it.spinner != null }
    var bladeTurn = 0f
    var wheelTurn = 0f
    var haze = 0f
    var snow = 0f

    private val hidePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    init {
        val depths = planeDepths(shapes.map { it.shade }, sizes)
        var from = 0
        planes = sizes.mapIndexed { index, size -> Plane(shapes.subList(from, from + size), depths[index]).also { from += size } }
    }

    // The nearest plane moves by the whole shift and the farthest by a small part of it. Sinking lowers the far planes behind the near ones.
    fun draw(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        planes.indices.forEach { drawPlane(canvas, it, left, top, width, height, paint, shift, sink) }
    }

    fun drawPlane(canvas: Canvas, index: Int, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        val w = ceil(width).toInt()
        val h = ceil(height).toInt()
        if (w <= 0 || h <= 0) return
        val plane = planes[index]
        val image = plane.bitmap?.takeIf { it.fits(w, h) } ?: plane.render(w, h) { it.shade }.also { plane.bitmap = it }
        val alpha = paint.alpha
        paint.alpha = (alpha * clarityOf(index)).toInt()
        canvas.drawBitmap(image, left + shiftOf(index, shift), top + sinkOf(index, sink), paint)
        plane.drawSpinning(canvas, left + shiftOf(index, shift), top + sinkOf(index, sink), width, height, paint) { it.shade }
        paint.alpha = alpha
    }

    // Cuts the whole scene out of whatever is drawn already.
    fun hide(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, shift: Float, sink: Float) {
        planes.indices.forEach { drawSolid(canvas, it, left, top, width, height, hidePaint, shift, sink) }
    }

    // A cap on every upper edge: each plane minus itself moved down.
    fun drawSnow(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        val w = ceil(width).toInt()
        val h = ceil(height).toInt()
        val depth = (snow * SNOW_DEPTH * height / PlaceScene.SCENE_HEIGHT).roundToInt()
        if (depth < 1 || w <= 0 || h <= 0) return
        val alpha = paint.alpha
        val layer = canvas.saveLayer(left, top, left + width, top + height, null)
        planes.forEachIndexed { index, plane ->
            if (index > 0) drawSolid(canvas, index, left, top, width, height, hidePaint, shift, sink)
            val cap = plane.snow?.takeIf { it.fits(w, h) && plane.snowDepth == depth } ?: plane.snowCap(w, h, depth)
            paint.alpha = (alpha * clarityOf(index)).toInt()
            canvas.drawBitmap(cap, left + shiftOf(index, shift), top + sinkOf(index, sink), paint)
        }
        canvas.restoreToCount(layer)
        paint.alpha = alpha
    }

    private fun Plane.snowCap(w: Int, h: Int, depth: Int): Bitmap {
        val shape = solidImage(w, h)
        val cap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(cap)
        canvas.drawBitmap(shape, 0f, 0f, Paint())
        canvas.drawBitmap(shape, 0f, depth.toFloat(), hidePaint)
        canvas.scale(w / PlaceScene.SCENE_WIDTH, h / PlaceScene.SCENE_HEIGHT)
        water.forEach { canvas.drawRect(it.left, it.top - SHORE_CLEARANCE, it.right, it.bottom, hidePaint) }
        snow = cap
        snowDepth = depth
        return cap
    }

    private fun Plane.solidImage(w: Int, h: Int): Bitmap = solid?.takeIf { it.fits(w, h) } ?: render(w, h) { 1f }.also { solid = it }

    fun clarityOf(index: Int): Float = 1f - haze * HAZE_STRENGTH * (1f - planes[index].depth)

    // One plane without its see-through shade, for hiding what's behind it.
    fun drawSolid(canvas: Canvas, index: Int, left: Float, top: Float, width: Float, height: Float, paint: Paint, shift: Float, sink: Float) {
        val w = ceil(width).toInt()
        val h = ceil(height).toInt()
        if (w <= 0 || h <= 0) return
        val plane = planes[index]
        canvas.drawBitmap(plane.solidImage(w, h), left + shiftOf(index, shift), top + sinkOf(index, sink), paint)
        plane.drawSpinning(canvas, left + shiftOf(index, shift), top + sinkOf(index, sink), width, height, paint) { 1f }
    }

    private inline fun Plane.drawSpinning(canvas: Canvas, x: Float, y: Float, width: Float, height: Float, paint: Paint, shade: (SceneShape) -> Float) {
        if (spinning.isEmpty()) return
        val alpha = paint.alpha
        paint.isAntiAlias = true
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        spinning.forEach { shape ->
            val spinner = shape.spinner ?: return@forEach
            paint.alpha = (alpha * shade(shape)).toInt()
            spinner.draw(canvas, paint, if (spinner.isWheel) wheelTurn else bladeTurn)
        }
        canvas.restore()
        paint.alpha = alpha
    }

    fun shiftOf(index: Int, shift: Float): Float = shift * (FAR_SHARE + (1f - FAR_SHARE) * planes[index].depth)

    fun sinkOf(index: Int, sink: Float): Float = sink * (1f - planes[index].depth)

    private fun Bitmap.fits(w: Int, h: Int) = width == w && height == h

    private fun Plane.render(width: Int, height: Int, shade: (SceneShape) -> Float): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(result)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        still.forEach { shape ->
            paint.alpha = (shade(shape) * 255).toInt()
            canvas.drawPath(shape.path, paint)
        }
        return result
    }
}
