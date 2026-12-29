package com.sameerasw.overcast.weather.scene

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private const val RIM_SHARE = 0.7f
private const val CABIN_SHARE = 0.25f
private const val HUB_SHARE = 0.3f
private const val CABIN_WINDOW_SHARE = 0.3f

// Blades or a wheel turning around a point. Cabins with windows go round with the wheel but stay upright.
internal class SceneSpinner(layer: SceneLayer, private val x: Float, private val y: Float) {
    private class Piece(val data: String, val area: RectF)

    private class Cabin(val path: Path, val x: Float, val y: Float)

    private val turning: Path
    private val cabins: List<Cabin>
    val isWheel: Boolean

    init {
        fun path(data: String) = addPathNodes(data).toPath().asAndroidPath().also {
            it.fillType = if (layer.evenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
        }

        val pieces = splitPath(layer.path).map { data -> Piece(data, RectF().also { path(data).computeBounds(it, true) }) }
        val size = pieces.maxOf { it.area.right } - pieces.minOf { it.area.left }
        isWheel = pieces.any { it.area.width() > size * RIM_SHARE }
        val upright = mutableSetOf<Piece>()
        cabins = pieces.mapNotNull { piece ->
            val area = piece.area
            if (area.width() > size * CABIN_SHARE || hypot(area.centerX() - x, area.centerY() - y) < size * HUB_SHARE) return@mapNotNull null
            val windows = pieces.filter { it !== piece && area.contains(it.area) && it.area.width() > area.width() * CABIN_WINDOW_SHARE }
            if (windows.isEmpty()) return@mapNotNull null
            upright += piece
            upright += windows
            Cabin(path((listOf(piece) + windows).joinToString(" ") { it.data }), area.centerX(), area.centerY())
        }
        turning = path(pieces.filterNot { it in upright }.joinToString(" ") { it.data })
    }

    fun draw(canvas: Canvas, paint: Paint, degrees: Float) {
        canvas.save()
        canvas.rotate(degrees, x, y)
        canvas.drawPath(turning, paint)
        canvas.restore()
        if (cabins.isEmpty()) return
        val angle = Math.toRadians(degrees.toDouble()).toFloat()
        val across = cos(angle)
        val along = sin(angle)
        cabins.forEach { cabin ->
            val dx = cabin.x - x
            val dy = cabin.y - y
            canvas.save()
            canvas.translate(dx * across - dy * along - dx, dx * along + dy * across - dy)
            canvas.drawPath(cabin.path, paint)
            canvas.restore()
        }
    }
}
