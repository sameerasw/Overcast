package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.forCanvas
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.model.HourlyForecast
import kotlin.math.max

private const val TRACK_ALPHA = 46
private const val LABEL_SHARE = 0.3f

internal class DayRange(val label: String, val low: Double, val high: Double, val lowText: String, val highText: String)

internal class DailyRanges(val bitmap: Bitmap, val iconStartPx: Float)

internal fun textPaint(context: Context, sizePx: Float, alpha: Int, shadow: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = WidgetTemperatureRenderer.typeface(context, widthAxis = 100, weightAxis = 500)
    color = ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, alpha)
    textSize = sizePx
    if (shadow) setShadowLayer(sizePx * 0.06f, 0f, sizePx * 0.03f, 0x66000000)
}

internal fun Paint.baseline(centre: Float) = centre - (ascent() + descent()) / 2

// The icons go on top as their own images, since some of them are coloured and can't be tinted with the text.
internal fun dailyRanges(
    context: Context,
    days: List<DayRange>,
    widthPx: Int,
    rowPx: Float,
    iconPx: Float,
    textPx: Float,
    density: Float,
    shadow: Boolean,
): DailyRanges {
    val bitmap = createBitmap(widthPx.coerceAtLeast(1), (rowPx * days.size).toInt().coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val rtl = isRtlLocale()
    val width = bitmap.width.toFloat()
    val gap = 10f * density
    val main = textPaint(context, textPx, 255, shadow)
    val muted = textPaint(context, textPx, WIDGET_MUTED_ALPHA, shadow)
    val labelWidth = days.maxOf { main.measureText(it.label) }.coerceAtMost(width * LABEL_SHARE)
    val lowWidth = days.maxOf { muted.measureText(it.lowText) }
    val highWidth = days.maxOf { main.measureText(it.highText) }
    val lowEnd = labelWidth + gap + iconPx + gap + lowWidth
    val barStart = lowEnd + gap
    val barEnd = width - highWidth - gap
    val minimum = days.minOf { it.low }
    val span = (days.maxOf { it.high } - minimum).coerceAtLeast(1.0)
    val thickness = (rowPx * 0.16f).coerceIn(3f * density, 6f * density)
    val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, TRACK_ALPHA) }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WIDGET_TEXT_ARGB }

    fun text(value: String, paint: Paint, x: Float, centre: Float, fromEnd: Boolean) {
        paint.textAlign = if (fromEnd != rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        canvas.drawText(value.forCanvas(), if (rtl) width - x else x, paint.baseline(centre), paint)
    }

    fun bar(from: Float, to: Float, centre: Float, paint: Paint) {
        val left = if (rtl) width - to else from
        val right = if (rtl) width - from else to
        canvas.drawRoundRect(RectF(left, centre - thickness / 2, right, centre + thickness / 2), thickness / 2, thickness / 2, paint)
    }

    days.forEachIndexed { index, day ->
        val centre = rowPx * (index + 0.5f)
        main.textSize = textPx * (labelWidth / main.measureText(day.label).coerceAtLeast(1f)).coerceAtMost(1f)
        text(day.label, main, 0f, centre, fromEnd = false)
        main.textSize = textPx
        text(day.lowText, muted, lowEnd, centre, fromEnd = true)
        text(day.highText, main, width, centre, fromEnd = true)
        val barWidth = barEnd - barStart
        if (barWidth >= thickness * 4) {
            bar(barStart, barEnd, centre, track)
            val from = barStart + barWidth * ((day.low - minimum) / span).toFloat()
            val to = barStart + barWidth * ((day.high - minimum) / span).toFloat()
            val start = from.coerceAtMost(barEnd - thickness)
            bar(start, max(to, start + thickness), centre, fill)
        }
    }
    return DailyRanges(bitmap, labelWidth + gap)
}

internal fun trendChart(
    context: Context,
    hours: List<HourlyForecast>,
    units: WeatherUnits,
    hourLabel: (Long) -> String,
    widthPx: Int,
    heightPx: Int,
    textPx: Float,
    density: Float,
    shadow: Boolean,
): Bitmap {
    val bitmap = createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))
    if (hours.size < 2) return bitmap
    val canvas = Canvas(bitmap)
    val rtl = isRtlLocale()
    val width = bitmap.width.toFloat()
    val height = bitmap.height.toFloat()
    val values = textPaint(context, textPx, 255, shadow)
    val labels = textPaint(context, textPx * 0.9f, WIDGET_MUTED_ALPHA, shadow)
    val valueBand = values.descent() - values.ascent() + 6f * density
    val labelBand = labels.descent() - labels.ascent() + 2f * density
    val wet = hours.any { it.chanceOfRain > 0 }
    val rainSpace = height - labelBand - valueBand * 2
    val rainBand = if (wet && rainSpace >= 48f * density) (rainSpace * 0.36f).coerceAtMost(36f * density) else 0f
    val rainBottom = height - labelBand
    val top = valueBand
    val bottom = (rainBottom - rainBand - valueBand).coerceAtLeast(top + 1f)
    val lowest = hours.minOf { it.tempC }
    val highest = hours.maxOf { it.tempC }
    val span = (highest - lowest).coerceAtLeast(1.0)
    val inset = 5f * density
    val step = (width - inset * 2) / (hours.size - 1)

    fun x(index: Int): Float = (inset + index * step).let { if (rtl) width - it else it }
    fun y(temp: Double): Float = (bottom - (temp - lowest) / span * (bottom - top)).toFloat()
    fun text(value: String, paint: Paint, centreX: Float, centreY: Float) {
        val textWidth = paint.measureText(value)
        canvas.drawText(value.forCanvas(), (centreX - textWidth / 2).coerceIn(0f, (width - textWidth).coerceAtLeast(0f)), paint.baseline(centreY), paint)
    }

    if (rainBand > 0f) {
        val barWidth = (step * 0.55f).coerceAtMost(10f * density)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        hours.forEachIndexed { index, hour ->
            if (hour.chanceOfRain <= 0) return@forEachIndexed
            val share = hour.chanceOfRain / 100f
            paint.color = ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, ((0.18f + 0.45f * share) * 255).toInt().coerceIn(0, 255))
            canvas.drawRoundRect(
                RectF(x(index) - barWidth / 2, rainBottom - rainBand * share, x(index) + barWidth / 2, rainBottom),
                barWidth / 2, barWidth / 2, paint,
            )
        }
    }

    val curve = Path().apply {
        moveTo(x(0), y(hours.first().tempC))
        for (index in 1 until hours.size) {
            val middle = (x(index - 1) + x(index)) / 2
            cubicTo(middle, y(hours[index - 1].tempC), middle, y(hours[index].tempC), x(index), y(hours[index].tempC))
        }
    }
    canvas.drawPath(
        curve,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = WIDGET_TEXT_ARGB
            style = Paint.Style.STROKE
            strokeWidth = 3f * density
            strokeCap = Paint.Cap.ROUND
        },
    )

    val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WIDGET_TEXT_ARGB }
    fun mark(index: Int, above: Boolean) {
        val temp = hours[index].tempC
        canvas.drawCircle(x(index), y(temp), 4f * density, dot)
        text(WeatherFormat.temperature(temp, units.temperature), values, x(index), y(temp) + valueBand * if (above) -0.6f else 0.6f)
    }
    mark(hours.indexOfFirst { it.tempC == highest }, above = true)
    if (lowest < highest) mark(hours.indexOfFirst { it.tempC == lowest }, above = false)

    val every = if (width < 200f * density) 12 else 6
    hours.forEachIndexed { index, hour ->
        if (index % every == 0) text(hourLabel(hour.timeMillis), labels, x(index), height - labelBand / 2)
    }
    return bitmap
}
