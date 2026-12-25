package com.sameerasw.overcast.weather.notify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import com.sameerasw.overcast.weather.alerts.AlertText
import com.sameerasw.overcast.weather.alerts.AlertTiming
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.widget.WidgetTemperatureRenderer
import kotlin.math.roundToInt

internal object AlertImageRenderer {
    private const val WIDTH = 1200
    private const val HEIGHT = 600
    private const val MARGIN = 64f
    private const val TOP = 48f
    private const val TEXT_WIDTH = 700
    private const val PILL_HEIGHT = 68f
    private const val SYMBOL_X = 970f
    private const val SYMBOL_SIZE = 250f
    private const val DISC_RADIUS = 185f
    private const val BADGE_SIZE = 192
    private val RINGS = listOf(260f, 345f, 440f)

    fun banner(context: Context, alert: WeatherAlert): Bitmap {
        val level = alert.level
        val bitmap = createBitmap(WIDTH, HEIGHT)
        val canvas = Canvas(bitmap)
        // Moves away from the text colour, so the text only gains contrast.
        val contrast = if (ColorUtils.calculateLuminance(level.onColor) < 0.5) Color.WHITE else Color.BLACK
        val shade = ColorUtils.blendARGB(level.color, contrast, 0.15f)
        canvas.drawPaint(
            Paint().apply { shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), shade, level.color, Shader.TileMode.CLAMP) },
        )
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(contrast, 44) }
        RINGS.forEach { canvas.drawCircle(SYMBOL_X, HEIGHT / 2f, it, ring) }
        canvas.drawCircle(SYMBOL_X, HEIGHT / 2f, DISC_RADIUS, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = level.onColor })
        drawSymbol(context, canvas, alert, level.color, SYMBOL_X, HEIGHT / 2f, SYMBOL_SIZE)

        val regular = WidgetTemperatureRenderer.typeface(context, 100, 600)
        val bold = WidgetTemperatureRenderer.typeface(context, 100, 700)
        var top = TOP
        AlertText.severity(alert.severity)?.let { severity ->
            val label = context.getString(severity)
            val text = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = level.color
                typeface = bold
                textSize = 38f
            }
            val width = text.measureText(label) + PILL_HEIGHT
            val pill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = level.onColor }
            canvas.drawRoundRect(RectF(MARGIN, top, MARGIN + width, top + PILL_HEIGHT), PILL_HEIGHT / 2, PILL_HEIGHT / 2, pill)
            canvas.drawText(label, MARGIN + PILL_HEIGHT / 2, top + PILL_HEIGHT / 2 - (text.ascent() + text.descent()) / 2, text)
            top += PILL_HEIGHT + 28f
        }

        fun draw(value: String, size: Float, lines: Int, bolded: Boolean, gap: Float) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = level.onColor
                typeface = if (bolded) bold else regular
                textSize = size
            }
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, TEXT_WIDTH)
                .setMaxLines(lines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .setIncludePad(false)
                .build()
            if (top + layout.height > HEIGHT - MARGIN / 2) return
            canvas.withTranslation(MARGIN, top) { layout.draw(this) }
            top += layout.height + gap
        }
        draw(alert.event, 84f, 2, true, 20f)
        AlertTiming.label(context, alert)?.let { draw(it, 46f, 1, true, 20f) }
        if (alert.headline != alert.event) draw(alert.headline, 38f, 2, false, 20f)
        return bitmap
    }

    fun badge(context: Context, alert: WeatherAlert): Bitmap {
        val bitmap = createBitmap(BADGE_SIZE, BADGE_SIZE)
        val canvas = Canvas(bitmap)
        val center = BADGE_SIZE / 2f
        canvas.drawCircle(center, center, center, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alert.level.color })
        drawSymbol(context, canvas, alert, alert.level.onColor, center, center, BADGE_SIZE * 0.62f)
        return bitmap
    }

    private fun drawSymbol(context: Context, canvas: Canvas, alert: WeatherAlert, tint: Int, x: Float, y: Float, size: Float) {
        val icon = ContextCompat.getDrawable(context, alert.kind.iconRes)?.mutate() ?: return
        val half = size / 2
        icon.setTint(tint)
        icon.setBounds((x - half).roundToInt(), (y - half).roundToInt(), (x + half).roundToInt(), (y + half).roundToInt())
        icon.draw(canvas)
    }
}
