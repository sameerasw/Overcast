package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.ui.theme.systemTypeface
import com.sameerasw.overcast.weather.forCanvas
import com.sameerasw.overcast.weather.isRtlLocale
import com.sameerasw.overcast.weather.usesNativeDigits
import com.sameerasw.overcast.weather.withoutIsolates
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.min

// Widgets can't load custom fonts, so the temperature is drawn here with Google Sans Flex and shown as an image.
// The degree sign hangs off the right of the digits and is balanced by empty space on the left, so only the digits
// count towards centring, the same way the in-app header does it.
object WidgetTemperatureRenderer {
    private const val MEASURE_SIZE = 300f
    private const val DEGREE_SCALE = 0.42f
    private const val DEGREE_GAP = 0.05f
    private const val MAX_SIDE_PX = 700
    private const val DEGREE = "°"

    private val faces = ConcurrentHashMap<String, Typeface>()

    internal fun typeface(context: Context, widthAxis: Int, weightAxis: Int): Typeface {
        if (SystemFontState.enabled) return systemTypeface(weightAxis)
        return faces.getOrPut("$widthAxis/$weightAxis") { build(context.applicationContext, widthAxis, weightAxis) }
    }

    private fun build(context: Context, widthAxis: Int, weightAxis: Int): Typeface {
        val file = File(context.cacheDir, "widget_google_sans_flex.ttf")
        return try {
            synchronized(this) {
                if (!file.exists() || file.length() == 0L) {
                    context.resources.openRawResource(R.font.google_sans_flex).use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                }
            }
            Typeface.Builder(file).setFontVariationSettings("'wdth' $widthAxis, 'wght' $weightAxis, 'ROND' 100").build() ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
    }

    private fun paint(face: Typeface, color: Int, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        typeface = face
        letterSpacing = -0.03f
        textSize = size
    }

    fun render(
        context: Context,
        temperature: String,
        maxWidthPx: Int,
        maxHeightPx: Int,
        color: Int,
        widthAxis: Int = 52,
        weightAxis: Int = 1,
        shadow: Boolean = true,
        balanceDegree: Boolean = true,
    ): Bitmap {
        val maxW = maxWidthPx.coerceIn(1, MAX_SIDE_PX)
        val maxH = maxHeightPx.coerceIn(1, MAX_SIDE_PX)
        val face = typeface(context, widthAxis, weightAxis)
        val plain = temperature.withoutIsolates()
        val hasDegree = plain.endsWith(DEGREE)
        val digits = plain.removeSuffix(DEGREE)

        fun measure(size: Float): Triple<Rect, Rect, Float> {
            val digitBounds = Rect()
            paint(face, color, size).getTextBounds(digits, 0, digits.length, digitBounds)
            val degreeBounds = Rect()
            if (hasDegree) paint(face, color, size * DEGREE_SCALE).getTextBounds(DEGREE, 0, DEGREE.length, degreeBounds)
            val side = if (hasDegree) degreeBounds.width() + size * DEGREE_GAP else 0f
            return Triple(digitBounds, degreeBounds, side)
        }

        val (baseDigits, _, baseSide) = measure(MEASURE_SIZE)
        val sides = if (balanceDegree) 2 else 1
        val totalW = baseDigits.width() + sides * baseSide
        val scale = min(maxW / totalW.coerceAtLeast(1f), maxH.toFloat() / baseDigits.height().coerceAtLeast(1))
        val size = MEASURE_SIZE * scale
        val (digitBounds, degreeBounds, side) = measure(size)

        val digitPaint = paint(face, color, size)
        val degreePaint = paint(face, color, size * DEGREE_SCALE)
        val shadowRadius = if (shadow) size * 0.02f else 0f
        if (shadow) {
            digitPaint.setShadowLayer(shadowRadius, 0f, shadowRadius, 0x55000000)
            degreePaint.setShadowLayer(shadowRadius, 0f, shadowRadius, 0x55000000)
        }
        val pad = ceil(shadowRadius * 2).toInt() + 1

        val width = ceil(digitBounds.width() + sides * side).toInt() + pad * 2
        val height = digitBounds.height() + pad * 2
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val degreeFirst = usesNativeDigits() && isRtlLocale()
        val digitsLeft = pad + if (balanceDegree || (degreeFirst && hasDegree)) side else 0f
        canvas.drawText(digits, digitsLeft - digitBounds.left, (pad - digitBounds.top).toFloat(), digitPaint)
        if (hasDegree) {
            val degreeLeft = if (degreeFirst) digitsLeft - side else digitsLeft + digitBounds.width() + size * DEGREE_GAP
            canvas.drawText(DEGREE, degreeLeft - degreeBounds.left, (pad - degreeBounds.top).toFloat(), degreePaint)
        }
        return bitmap
    }

    fun renderParagraph(
        context: Context,
        text: String,
        maxWidthPx: Int,
        maxHeightPx: Int,
        minSizePx: Float,
        maxSizePx: Float,
        color: Int,
        shadow: Boolean = true,
    ): Bitmap {
        val width = maxWidthPx.coerceAtLeast(1)
        val height = maxHeightPx.coerceAtLeast(1)
        val paint = TextPaint(paint(typeface(context, 100, 500), color, maxSizePx)).apply { letterSpacing = 0f }
        fun layout(maxLines: Int = Int.MAX_VALUE) = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, 1.1f)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        var fitted = layout()
        while (fitted.height > height && paint.textSize > minSizePx) {
            paint.textSize = (paint.textSize * 0.94f).coerceAtLeast(minSizePx)
            fitted = layout()
        }
        if (fitted.height > height) {
            fitted = layout((0 until fitted.lineCount).count { fitted.getLineBottom(it) <= height }.coerceAtLeast(1))
        }
        if (shadow) paint.setShadowLayer(paint.textSize * 0.06f, 0f, paint.textSize * 0.03f, 0x66000000)
        val bitmap = Bitmap.createBitmap(width, fitted.height.coerceIn(1, height), Bitmap.Config.ARGB_8888)
        fitted.draw(Canvas(bitmap))
        return bitmap
    }

    fun renderText(
        context: Context,
        text: String,
        textSizePx: Float,
        maxWidthPx: Int,
        color: Int,
        widthAxis: Int = 100,
        weightAxis: Int = 500,
        shadow: Boolean = true,
    ): Bitmap {
        val paint = paint(typeface(context, widthAxis, weightAxis), color, textSizePx).apply { letterSpacing = 0f }
        val measured = paint.measureText(text)
        if (measured > maxWidthPx && maxWidthPx > 0) paint.textSize = textSizePx * maxWidthPx / measured
        val radius = if (shadow) paint.textSize * 0.06f else 0f
        if (shadow) paint.setShadowLayer(radius, 0f, radius * 0.5f, 0x66000000)
        val pad = ceil(radius * 2).toInt() + 1
        val metrics = paint.fontMetrics
        val width = ceil(paint.measureText(text)).toInt() + pad * 2
        val height = ceil(metrics.descent - metrics.ascent).toInt() + pad * 2
        val bitmap = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawText(text.forCanvas(), pad.toFloat(), pad - metrics.ascent, paint)
        return bitmap
    }
}
