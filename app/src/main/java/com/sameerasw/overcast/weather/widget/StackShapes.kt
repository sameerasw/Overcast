package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.sameerasw.overcast.ui.features.weather.drawMoonPhase
import com.sameerasw.overcast.weather.forCanvas
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.rtlSign
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val BADGE_INK = 0xFF14181F.toInt()
private const val INNER_ALPHA = 51
private const val GAUGE_START = 135f
private const val GAUGE_SWEEP = 270f
private const val WAVES = 3
private const val LABEL_LINES = 2
private const val LABEL_MIN_SCALE = 0.7f
private val MOON_DARK = Color(0xFF3A4254)
private val MOON_LIT = Color(0xFFF3EFD9)

internal class StackTile(
    val icon: WeatherIconArt,
    val label: String,
    val number: String,
    val unit: String,
    val outline: RoundedPolygon?,
    val isSquare: Boolean,
    val inner: RoundedPolygon?,
    val gauge: Float?,
    val water: Float?,
)

private fun RoundedPolygon.sized(size: Float, inset: Float = 0f): Path = toPath().apply {
    transform(Matrix().apply {
        setScale(size - inset * 2, size - inset * 2)
        postTranslate(inset, inset)
    })
}

private fun StackTile.shape(size: Float): Path = when {
    outline != null -> outline.sized(size)
    isSquare -> Path().apply { addRoundRect(RectF(0f, 0f, size, size), size * 0.26f, size * 0.26f, Path.Direction.CW) }
    else -> Path().apply { addOval(RectF(0f, 0f, size, size), Path.Direction.CW) }
}

private fun white(alpha: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(WIDGET_TEXT_ARGB, alpha) }

internal fun tilePlate(tile: StackTile, sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1))
    Canvas(bitmap).drawPath(tile.shape(bitmap.width.toFloat()), white(255))
    return bitmap
}

internal fun tileFace(context: Context, tile: StackTile, sizePx: Int, labelled: Boolean): Bitmap {
    val bitmap = createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val size = bitmap.width.toFloat()
    tile.inner?.let { canvas.drawPath(it.sized(size, inset = size * 0.09f), white(INNER_ALPHA)) }
    tile.water?.let { level ->
        canvas.save()
        canvas.clipPath(tile.shape(size))
        canvas.drawPath(water(size, level), white(INNER_ALPHA))
        canvas.restore()
    }
    tile.gauge?.let { share ->
        val stroke = size * 0.05f
        val inset = size * 0.08f + stroke / 2
        val oval = RectF(inset, inset, size - inset, size - inset)
        fun arc(sweep: Float, alpha: Int) = canvas.drawArc(
            oval, GAUGE_START, sweep, false,
            white(alpha).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
            },
        )
        arc(GAUGE_SWEEP, INNER_ALPHA)
        arc(GAUGE_SWEEP * share.coerceIn(0f, 1f), 255)
    }

    val number = textPaint(context, size * 0.24f, 255, shadow = false)
    val unit = textPaint(context, size * 0.12f, 255, shadow = false)
    val gap = if (tile.unit.isEmpty()) 0f else size * 0.03f
    val fit = (size * 0.7f / (number.measureText(tile.number) + gap + unit.measureText(tile.unit)).coerceAtLeast(1f)).coerceAtMost(1f)
    number.textSize *= fit
    unit.textSize *= fit
    val numberWidth = number.measureText(tile.number)
    val total = numberWidth + gap * fit + unit.measureText(tile.unit)
    val baseline = number.baseline(size * if (labelled) 0.53f else 0.62f)
    val start = (size - total) / 2
    val rtl = isRtlLocale()
    canvas.drawText(tile.number.forCanvas(), if (rtl) size - start - numberWidth else start, baseline, number)
    canvas.drawText(tile.unit.forCanvas(), if (rtl) start else start + numberWidth + gap * fit, baseline, unit)
    if (labelled) {
        val label = tileLabel(context, tile.label, size, size * if (tile.isSquare) 0.8f else if (tile.gauge != null) 0.52f else 0.62f)
        canvas.translate((size - label.width) / 2, size * 0.655f)
        label.draw(canvas)
    }
    return bitmap
}

// Shrinks a little to keep words whole, then uses a second line for whatever still doesn't fit.
private fun tileLabel(context: Context, text: String, size: Float, width: Float): StaticLayout {
    val paint = TextPaint(textPaint(context, size * 0.105f, 255, shadow = false))
    val longestWord = text.split(' ').maxOf { paint.measureText(it) }
    paint.textSize *= (width / longestWord.coerceAtLeast(1f)).coerceIn(LABEL_MIN_SCALE, 1f)
    fun layout(maxLines: Int = Int.MAX_VALUE) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(1))
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_FULL)
        .setLineSpacing(0f, 0.95f)
        .setIncludePad(false)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()
    val smallest = size * 0.105f * LABEL_MIN_SCALE
    while (paint.textSize > smallest && layout().lineCount > LABEL_LINES) paint.textSize = (paint.textSize * 0.95f).coerceAtLeast(smallest)
    return layout(LABEL_LINES)
}

private fun water(size: Float, level: Float): Path {
    val top = (size * (1f - level.coerceIn(0f, 1f))).coerceAtLeast(size * 0.08f)
    val wave = size / WAVES
    val swell = size * 0.035f
    return Path().apply {
        moveTo(0f, top)
        repeat(WAVES) { index ->
            val x = index * wave
            quadTo(x + wave / 4, top - swell, x + wave / 2, top)
            quadTo(x + wave * 3 / 4, top + swell, x + wave, top)
        }
        lineTo(size, size)
        lineTo(0f, size)
        close()
    }
}

internal fun aqiBadge(context: Context, outline: RoundedPolygon, value: String, color: Int, sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val size = bitmap.width.toFloat()
    canvas.drawPath(outline.sized(size), Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    val text = textPaint(context, size * 0.36f, 255, shadow = false).apply { this.color = BADGE_INK }
    text.textSize *= (size * 0.64f / text.measureText(value).coerceAtLeast(1f)).coerceAtMost(1f)
    canvas.drawText(value, (size - text.measureText(value)) / 2, text.baseline(size / 2), text)
    return bitmap
}

internal fun iconBadge(context: Context, @DrawableRes icon: Int, color: Int, sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val size = bitmap.width.toFloat()
    canvas.drawCircle(size / 2, size / 2, size / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    val side = (size * 0.58f).toInt().coerceAtLeast(1)
    val glyph = ContextCompat.getDrawable(context, icon)?.toBitmap(side, side) ?: return bitmap
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = PorterDuffColorFilter(BADGE_INK, PorterDuff.Mode.SRC_IN) }
    canvas.drawBitmap(glyph, (size - side) / 2, (size - side) / 2, paint)
    return bitmap
}

internal fun moonDisc(phase: Double, sizePx: Int): Bitmap {
    val bitmap = createBitmap(sizePx.coerceAtLeast(1), sizePx.coerceAtLeast(1))
    val size = bitmap.width.toFloat()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(Canvas(bitmap)), Size(size, size)) {
        drawMoonPhase(Offset(size / 2, size / 2), size / 2 - 1f, phase, MOON_LIT, litAlpha = 1f, darkAlpha = 1f, darkColor = MOON_DARK)
    }
    return bitmap
}

internal fun sunArc(progress: Float?, widthPx: Int, heightPx: Int, density: Float): Bitmap {
    val bitmap = createBitmap(widthPx.coerceAtLeast(1), heightPx.coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    val dot = 7f * density
    val radiusX = (bitmap.width / 2f - dot).coerceAtLeast(1f)
    val radiusY = (bitmap.height - dot * 2).coerceAtLeast(1f)
    val centreX = bitmap.width / 2f
    val bottom = bitmap.height - dot
    val oval = RectF(centreX - radiusX, bottom - radiusY, centreX + radiusX, bottom + radiusY)
    fun stroke(alpha: Int) = white(alpha).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        strokeCap = Paint.Cap.ROUND
    }
    canvas.drawArc(oval, 180f, 180f, false, stroke(INNER_ALPHA))
    val passed = progress?.coerceIn(0f, 1f) ?: return bitmap
    if (rtlSign > 0) canvas.drawArc(oval, 180f, 180f * passed, false, stroke(255)) else canvas.drawArc(oval, 0f, -180f * passed, false, stroke(255))
    val angle = PI * passed
    canvas.drawCircle(centreX - rtlSign * radiusX * cos(angle).toFloat(), bottom - radiusY * sin(angle).toFloat(), dot, white(255))
    return bitmap
}

internal fun pageDots(count: Int, density: Float): Bitmap {
    val radius = 2f * density
    val step = 8f * density
    val bitmap = createBitmap((radius * 2).toInt().coerceAtLeast(1), (radius * 2 + step * (count - 1)).toInt().coerceAtLeast(1))
    val canvas = Canvas(bitmap)
    repeat(count) { canvas.drawCircle(radius, radius + step * it, radius, white(if (it == 0) 255 else 90)) }
    return bitmap
}
