package com.sameerasw.overcast.weather.wallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.text.format.DateFormat
import android.view.animation.PathInterpolator
import androidx.annotation.StringRes
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val CHANGE_MS = 650f
private const val CHANGE_RISE = 0.45f
private const val ENTER_RISE_DP = 48f

internal enum class WallpaperClockControl(
    val key: String,
    @StringRes val titleRes: Int,
    val range: ClosedFloatingPointRange<Float>,
    val default: Float,
) {
    SIZE("wallpaper_clock_size", R.string.wallpaper_clock_size, 24f..400f, 96f),
    VERTICAL("wallpaper_clock_vertical", R.string.wallpaper_clock_vertical, 0.05f..0.95f, 0.22f),
    HORIZONTAL("wallpaper_clock_horizontal", R.string.wallpaper_clock_horizontal, 0.05f..0.95f, 0.5f),
    WEIGHT("wallpaper_clock_weight", R.string.wallpaper_clock_weight, 1f..1000f, 700f),
    WIDTH("wallpaper_clock_width", R.string.wallpaper_clock_width, 25f..151f, 100f),
    STRETCH("wallpaper_clock_stretch", R.string.wallpaper_clock_stretch, 0.5f..2f, 1f),
    LETTER_SPACING("wallpaper_clock_letter_spacing", R.string.wallpaper_clock_letter_spacing, -0.2f..0.5f, 0f),
    ROUND("wallpaper_clock_round", R.string.wallpaper_clock_round, 0f..100f, 100f),
    SLANT("wallpaper_clock_slant", R.string.wallpaper_clock_slant, -10f..0f, 0f),
    GRADE("wallpaper_clock_grade", R.string.wallpaper_clock_grade, 0f..100f, 0f),
    OPACITY("wallpaper_clock_opacity", R.string.wallpaper_clock_opacity, 0.1f..1f, 0.9f),
}

internal data class WallpaperClockStyle(
    val is24h: Boolean,
    val behindScene: Boolean,
    private val values: Map<WallpaperClockControl, Float> = emptyMap(),
) {
    operator fun get(control: WallpaperClockControl): Float = values[control] ?: control.default

    fun with(control: WallpaperClockControl, value: Float) = copy(values = values + (control to value))

    val variation: String
        get() = "'wght' ${this[WallpaperClockControl.WEIGHT]}, 'wdth' ${this[WallpaperClockControl.WIDTH]}, " +
            "'ROND' ${this[WallpaperClockControl.ROUND]}, 'GRAD' ${this[WallpaperClockControl.GRADE]}, 'slnt' ${this[WallpaperClockControl.SLANT]}"

    companion object {
        fun load(context: Context, settings: SettingsRepository) = WallpaperClockStyle(
            is24h = settings.getBoolean(SettingsRepository.KEY_WALLPAPER_CLOCK_24H, DateFormat.is24HourFormat(context)),
            behindScene = settings.isWallpaperClockBehindScene(),
            values = WallpaperClockControl.entries.associateWith { settings.getFloat(it.key, it.default).coerceIn(it.range) },
        )
    }
}

internal class WallpaperClock(context: Context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.resources.getFont(R.font.google_sans_flex)
        fontFeatureSettings = "'tnum'"
    }
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val easing = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val whole = Path()
    private val part = Path()
    private val moved = Path()
    private val bounds = RectF()
    private var wholeKey: List<Any>? = null
    private var textKey: Pair<Long, Boolean>? = null
    private var text = ""
    private var previous: String? = null
    private var changedAt = 0L

    // The scale turns the style's dp into this canvas' pixels. Whatever hide draws is cut out of the clock, from coverTop down.
    fun draw(
        canvas: Canvas,
        style: WallpaperClockStyle,
        width: Float,
        height: Float,
        scale: Float,
        now: Long,
        reveal: Float = 1f,
        coverTop: Float = 0f,
        ink: Int = Color.WHITE,
        hide: ((Canvas) -> Unit)? = null,
    ) {
        if (reveal <= 0f) return
        inkPaint.color = ink
        updateText(now, style.is24h)
        val size = style[WallpaperClockControl.SIZE] * scale
        val key = listOf(text, style, width, height, scale)
        if (key != wholeKey) {
            val origin = prepare(style, size, width, height)
            whole.reset()
            paint.getTextPath(text, 0, text.length, origin.x, origin.y, whole)
            whole.computeBounds(bounds, true)
            wholeKey = key
        }
        val shown = easing.getInterpolation(reveal.coerceIn(0f, 1f))
        val drop = (1f - shown) * ENTER_RISE_DP * scale
        val rise = size * CHANGE_RISE
        val alpha = shown * style[WallpaperClockControl.OPACITY]
        val isCovered = hide != null && bounds.bottom + drop + rise > coverTop
        val layer = if (isCovered) canvas.saveLayer(0f, bounds.top - rise, width, bounds.bottom + drop + rise, null) else canvas.save()
        drawText(canvas, style, size, width, height, drop, rise, alpha, now)
        if (isCovered) hide?.invoke(canvas)
        canvas.restoreToCount(layer)
    }

    private fun drawText(canvas: Canvas, style: WallpaperClockStyle, size: Float, width: Float, height: Float, drop: Float, rise: Float, alpha: Float, now: Long) {
        val old = previous
        val progress = (now - changedAt) / CHANGE_MS
        if (old == null || progress !in 0f..1f) {
            previous = null
            drawPath(canvas, whole, drop, alpha)
            return
        }
        val t = easing.getInterpolation(progress)
        val origin = prepare(style, size, width, height)
        for (index in text.indices) {
            if (old.getOrNull(index) == text[index]) {
                drawDigit(canvas, text, index, origin, drop, alpha)
                continue
            }
            if (index < old.length) drawDigit(canvas, old, index, origin, drop - rise * t, alpha * (1f - t))
            drawDigit(canvas, text, index, origin, drop + rise * (1f - t), alpha * t)
        }
    }

    private fun drawDigit(canvas: Canvas, text: String, index: Int, origin: PointF, dy: Float, alpha: Float) {
        part.reset()
        paint.getTextPath(text, index, index + 1, origin.x + paint.measureText(text, 0, index), origin.y, part)
        drawPath(canvas, part, dy, alpha)
    }

    private fun drawPath(canvas: Canvas, path: Path, dy: Float, alpha: Float) {
        inkPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        if (dy == 0f) return canvas.drawPath(path, inkPaint)
        path.offset(0f, dy, moved)
        canvas.drawPath(moved, inkPaint)
    }

    // Centred on zeros, so the clock doesn't shift when the digits change.
    private fun prepare(style: WallpaperClockStyle, size: Float, width: Float, height: Float): PointF {
        paint.textSize = size
        paint.fontVariationSettings = style.variation
        paint.textScaleX = style[WallpaperClockControl.STRETCH]
        paint.letterSpacing = style[WallpaperClockControl.LETTER_SPACING]
        val reference = text.map { if (it.isDigit()) '0' else it }.joinToString("")
        val box = Rect().also { paint.getTextBounds(reference, 0, reference.length, it) }
        return PointF(
            width * style[WallpaperClockControl.HORIZONTAL] - box.exactCenterX(),
            height * style[WallpaperClockControl.VERTICAL] - box.exactCenterY(),
        )
    }

    private fun updateText(now: Long, is24h: Boolean) {
        val key = now / 60_000L to is24h
        val last = textKey
        if (key == last) return
        val next = clockText(now, is24h)
        // Only a minute passing by is animated, not a new format or waking up later.
        previous = text.takeIf { last != null && last.second == is24h && key.first == last.first + 1 && it.length == next.length }
        changedAt = now
        text = next
        textKey = key
    }
}

internal fun clockText(now: Long, is24h: Boolean): String = SimpleDateFormat(if (is24h) "HH:mm" else "hh:mm", Locale.getDefault()).format(Date(now))
