package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.annotation.StringRes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.nativeZeroDigit
import com.sameerasw.overcast.weather.scene.PlaceScene
import kotlin.math.ceil

enum class ClockFont(val id: String, @param:StringRes val labelRes: Int, val widthAxis: Int, val weightAxis: Int) {
    DEFAULT("default", R.string.widget_clock_font_default, widthAxis = 100, weightAxis = 500),
    WIDE("wide", R.string.widget_clock_font_wide, widthAxis = 151, weightAxis = 300),
    ;

    companion object {
        fun fromId(id: String?): ClockFont = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

private const val MEASURE_SIZE = 200f
private const val SHADOW_PAD = 0.05f
private const val MAX_DIGIT_PX = 320f
private const val SCENE_DEPTH = 0.42f
private val CLOCK_GAP = 8.dp
private val MIN_DIGITS = 18.dp
private val PLACE_MIN_HEIGHT = 130.dp
private val PLACE_HEIGHT = 20.dp

private class ClockMeasure(val top: Float, val bottom: Float, val cell: Float, val colon: Float) {
    val height: Float get() = bottom - top
}

private fun digits(): List<String> = List(10) { (nativeZeroDigit() + it).toString() }

private fun clockPaint(context: Context, font: ClockFont, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = WidgetTemperatureRenderer.typeface(context, font.widthAxis, font.weightAxis)
    textSize = size
}

private fun measure(paint: Paint): ClockMeasure {
    val bounds = digits().map { digit -> Rect().also { paint.getTextBounds(digit, 0, digit.length, it) } }
    return ClockMeasure(
        top = bounds.minOf { it.top }.toFloat(),
        bottom = bounds.maxOf { it.bottom }.toFloat(),
        cell = digits().maxOf { paint.measureText(it) },
        colon = paint.measureText(":"),
    )
}

// How wide four digits and the colon are for each unit of height.
internal fun clockRatio(context: Context, font: ClockFont): Float {
    val measure = measure(clockPaint(context, font, MEASURE_SIZE))
    return (measure.cell * 4 + measure.colon) / measure.height.coerceAtLeast(1f)
}

// Sizes are in screen pixels. The pictures can be smaller, to stay within what a launcher accepts.
internal class ClockFace(val strip: Bitmap, val colon: Bitmap, val cell: Float, val row: Float, val colonWidth: Float) {
    fun still(time: String, widthPx: Int): Bitmap {
        val bitmap = createBitmap(widthPx.coerceAtLeast(1), row.toInt().coerceAtLeast(1))
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var x = (widthPx - time.sumOf { (if (it == ':') colonWidth else cell).toDouble() }.toFloat()) / 2
        time.forEach { char ->
            canvas.save()
            canvas.translate(x, 0f)
            if (char == ':') {
                canvas.drawBitmap(colon, null, RectF(0f, 0f, colonWidth, row), paint)
                x += colonWidth
            } else {
                val top = -row * (char - '0')
                canvas.clipRect(0f, 0f, cell, row)
                canvas.drawBitmap(strip, null, RectF(0f, top, cell, top + row * 10), paint)
                x += cell
            }
            canvas.restore()
        }
        return bitmap
    }
}

internal fun clockFace(context: Context, font: ClockFont, heightPx: Float, color: Int, shadow: Boolean): ClockFace {
    val drawnHeight = heightPx.coerceIn(1f, MAX_DIGIT_PX)
    val size = MEASURE_SIZE * drawnHeight / measure(clockPaint(context, font, MEASURE_SIZE)).height.coerceAtLeast(1f)
    val paint = clockPaint(context, font, size).apply {
        this.color = color
        if (shadow) setShadowLayer(size * 0.03f, 0f, size * 0.015f, 0x66000000)
    }
    val measure = measure(paint)
    val pad = if (shadow) size * SHADOW_PAD else 1f
    val row = ceil(measure.height + pad * 2).toInt()
    val cell = ceil(measure.cell).toInt().coerceAtLeast(1)
    val colonWidth = ceil(measure.colon).toInt().coerceAtLeast(1)
    val strip = createBitmap(cell, row * 10)
    val canvas = Canvas(strip)
    digits().forEachIndexed { index, digit ->
        canvas.drawText(digit, (cell - paint.measureText(digit)) / 2, row * index + pad - measure.top, paint)
    }
    val colon = createBitmap(colonWidth, row)
    Canvas(colon).drawText(":", (colonWidth - measure.colon) / 2, pad - measure.top, paint)
    val scale = heightPx / drawnHeight
    return ClockFace(strip, colon, cell * scale, row * scale, colonWidth * scale)
}

internal class ClockLayout(val digits: Dp, val top: Dp, val content: Dp, val showsPlace: Boolean)

// Never so little that the rounded corner cuts the name off.
internal fun placeInset(padding: Dp): Dp = maxOf(padding * 0.7f, 10.dp)

// Null when the widget is too short for the clock and the weather to stack.
internal fun clockLayout(size: DpSize, padding: Dp, side: Dp, ratio: Float, hasScene: Boolean): ClockLayout? {
    val showsPlace = size.height >= PLACE_MIN_HEIGHT
    val floor = size.height - if (showsPlace) placeInset(padding) + PLACE_HEIGHT else padding * 0.6f
    val content = (size.height * 0.26f).coerceIn(34.dp, 64.dp)
    val digitsTop = padding + content + CLOCK_GAP
    if (floor < digitsTop + MIN_DIGITS) return null
    val bottom = if (hasScene) {
        val scene = size.width * (PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH)
        (sceneTop(size.width.value, size.height.value).dp + scene * SCENE_DEPTH).coerceIn(digitsTop + MIN_DIGITS, floor)
    } else {
        floor
    }
    val room = bottom - digitsTop
    val digits = minOf((size.width - side * 2) / ratio, room)
    val top = bottom - digits
    return ClockLayout(digits, top, top - CLOCK_GAP - padding, showsPlace)
}
