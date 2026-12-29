package com.sameerasw.overcast.weather.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.res.vectorResource
import com.sameerasw.overcast.ui.features.weather.drawableRes
import kotlin.math.roundToInt

private const val SHADE_STEP = 0.04f
private const val FAR_SHARE = 0.15f
private const val HAZE_STRENGTH = 0.75f
private const val SNOW_DEPTH = 1.9f
private const val SHORE_CLEARANCE = 1.5f
internal val WHOLE_SCENE = RectF(0f, 0f, PlaceScene.SCENE_WIDTH, PlaceScene.SCENE_HEIGHT)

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

// Where the scene stands on a canvas, and how far its planes have moved apart.
internal class ScenePlace(val left: Float, val top: Float, val width: Float, val height: Float, val shift: Float = 0f, val sink: Float = 0f) {
    val scaleX = width / PlaceScene.SCENE_WIDTH
    val scaleY = height / PlaceScene.SCENE_HEIGHT
}

// Reading and drawing a scene's shapes is slow, so the last few are kept for everything on screen to share.
internal object ScenePlanesStore {
    private val kept = LruCache<LocationScene, ScenePlanes>(2)

    fun peek(scene: LocationScene): ScenePlanes? = kept.get(scene)

    @Synchronized
    fun get(context: Context, scene: LocationScene): ScenePlanes = kept.get(scene) ?: scene.planes(context).also { kept.put(scene, it) }
}

internal class ScenePlanes(shapes: List<SceneShape>, sizes: List<Int>) {
    private class Plane(shapes: List<SceneShape>, val depth: Float) {
        val still = shapes.filter { it.spinner == null }
        val spinning = shapes.filter { it.spinner != null }
        val water = shapes.flatMap { it.water }
    }

    private class Images(val width: Int, val height: Int, val shaded: List<Bitmap>, val solid: List<Bitmap>)

    private class SnowCaps(val images: Images, val depth: Int, val caps: List<Bitmap>)

    private val planes: List<Plane>
    val hasBlades = shapes.any { it.spinner?.isWheel == false }
    val hasWheels = shapes.any { it.spinner?.isWheel == true }
    val spins get() = hasBlades || hasWheels
    var bladeTurn = 0f
    var wheelTurn = 0f
    var haze = 0f
    var snow = 0f

    @Volatile private var images: Images? = null
    private var snowCaps: SnowCaps? = null
    private val target = RectF()
    private val hidePaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    val isReady: Boolean get() = images != null

    init {
        val depths = planeDepths(shapes.map { it.shade }, sizes)
        var from = 0
        planes = sizes.mapIndexed { index, size -> Plane(shapes.subList(from, from + size), depths[index]).also { from += size } }
    }

    // Slow, so it belongs on a background thread. Nothing is drawn before the first call. Returns whether the pictures changed.
    @Synchronized
    fun prepare(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0 || images?.let { it.width == width && it.height == height } == true) return false
        images = Images(
            width,
            height,
            shaded = planes.map { it.render(width, height) { shape -> shape.shade } },
            solid = planes.map { it.render(width, height) { 1f } },
        )
        return true
    }

    // The nearest plane moves by the whole shift and the farthest by a small part of it. Sinking lowers the far planes behind the near ones.
    fun draw(canvas: Canvas, place: ScenePlace, paint: Paint) {
        val images = images ?: return
        val alpha = paint.alpha
        planes.forEachIndexed { index, plane ->
            paint.alpha = (alpha * clarityOf(index)).toInt()
            canvas.drawBitmap(images.shaded[index], null, place.of(index), paint)
            plane.drawSpinning(canvas, place, index, paint) { it.shade }
        }
        paint.alpha = alpha
    }

    // One plane without its see-through shade, for hiding what's behind it.
    fun drawSolid(canvas: Canvas, index: Int, place: ScenePlace, paint: Paint, spinning: Boolean = true) {
        val images = images ?: return
        canvas.drawBitmap(images.solid[index], null, place.of(index), paint)
        if (spinning) planes[index].drawSpinning(canvas, place, index, paint) { 1f }
    }

    // Cuts the whole scene out of whatever is drawn already.
    fun hide(canvas: Canvas, place: ScenePlace) {
        planes.indices.forEach { drawSolid(canvas, it, place, hidePaint) }
    }

    // For drawing away from the main thread, on a canvas measured in the scene's own units.
    fun paint(canvas: Canvas, index: Int, paint: Paint, solid: Boolean) {
        val images = images ?: return
        canvas.drawBitmap(if (solid) images.solid[index] else images.shaded[index], null, WHOLE_SCENE, paint)
    }

    // Whether a nearer plane stands in front of a spot, given in the scene's own units.
    fun covers(index: Int, x: Float, y: Float): Boolean {
        val images = images ?: return false
        val column = (x / PlaceScene.SCENE_WIDTH * images.width).toInt()
        val row = (y / PlaceScene.SCENE_HEIGHT * images.height).toInt()
        if (column !in 0 until images.width || row !in 0 until images.height) return false
        return (index + 1..planes.lastIndex).any { images.solid[it].getPixel(column, row) ushr 24 > 127 }
    }

    // A cap on every upper edge: each plane minus itself moved down.
    fun drawSnow(canvas: Canvas, place: ScenePlace, paint: Paint) {
        val images = images ?: return
        val depth = (snow * SNOW_DEPTH * images.height / PlaceScene.SCENE_HEIGHT).roundToInt()
        if (depth < 1) return
        val caps = snowCaps?.takeIf { it.images === images && it.depth == depth }
            ?: SnowCaps(images, depth, planes.mapIndexed { index, plane -> plane.snowCap(images, index, depth) }).also { snowCaps = it }
        val alpha = paint.alpha
        val layer = canvas.saveLayer(place.left, place.top, place.left + place.width, place.top + place.height, null)
        planes.indices.forEach { index ->
            if (index > 0) drawSolid(canvas, index, place, hidePaint)
            paint.alpha = (alpha * clarityOf(index)).toInt()
            canvas.drawBitmap(caps.caps[index], null, place.of(index), paint)
        }
        canvas.restoreToCount(layer)
        paint.alpha = alpha
    }

    private fun Plane.snowCap(images: Images, index: Int, depth: Int): Bitmap {
        val cap = Bitmap.createBitmap(images.width, images.height, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(cap)
        canvas.drawBitmap(images.solid[index], 0f, 0f, Paint())
        canvas.drawBitmap(images.solid[index], 0f, depth.toFloat(), hidePaint)
        canvas.scale(images.width / PlaceScene.SCENE_WIDTH, images.height / PlaceScene.SCENE_HEIGHT)
        water.forEach { canvas.drawRect(it.left, it.top - SHORE_CLEARANCE, it.right, it.bottom, hidePaint) }
        return cap
    }

    fun clarityOf(index: Int, haze: Float = this.haze): Float = 1f - haze * HAZE_STRENGTH * (1f - planes[index].depth)

    fun shiftOf(index: Int, shift: Float): Float = shift * (FAR_SHARE + (1f - FAR_SHARE) * planes[index].depth)

    fun sinkOf(index: Int, sink: Float): Float = sink * (1f - planes[index].depth)

    private fun ScenePlace.of(index: Int): RectF {
        val x = left + shiftOf(index, shift)
        val y = top + sinkOf(index, sink)
        target.set(x, y, x + width, y + height)
        return target
    }

    private inline fun Plane.drawSpinning(canvas: Canvas, place: ScenePlace, index: Int, paint: Paint, shade: (SceneShape) -> Float) {
        if (spinning.isEmpty()) return
        val alpha = paint.alpha
        paint.isAntiAlias = true
        canvas.save()
        canvas.translate(place.left + shiftOf(index, place.shift), place.top + sinkOf(index, place.sink))
        canvas.scale(place.scaleX, place.scaleY)
        spinning.forEach { shape ->
            val spinner = shape.spinner ?: return@forEach
            paint.alpha = (alpha * shade(shape)).toInt()
            spinner.draw(canvas, paint, if (spinner.isWheel) wheelTurn else bladeTurn)
        }
        canvas.restore()
        paint.alpha = alpha
    }

    private fun Plane.render(width: Int, height: Int, shade: (SceneShape) -> Float): Bitmap {
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val canvas = Canvas(result)
        canvas.scale(width / PlaceScene.SCENE_WIDTH, height / PlaceScene.SCENE_HEIGHT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        still.forEach { shape ->
            paint.alpha = (shade(shape) * 255).toInt()
            canvas.drawPath(shape.path, paint)
        }
        result.prepareToDraw()
        return result
    }
}
