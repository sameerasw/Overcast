package com.sameerasw.overcast.ui.components

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.core.graphics.drawable.toBitmap
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow

private const val SAMPLE_PX = 32
private const val MIN_ALPHA = 0.05f
private const val PALE_CONTRAST = 1.6f
private const val PALE_SATURATION = 0.25f
private const val TARGET_LUMINANCE = 0.2f
private const val MAX_ALPHA_BOOST = 3f
private const val GAMMA = 2.2f
private val LIGHT_TILE = Color(0xFFE1E5EA)

internal data class IconTone(val brightness: Float, val alpha: Float) {
    companion object {
        val Unchanged = IconTone(1f, 1f)
    }
}

// Coloured icons are mostly drawn for dark backgrounds. A pale grey one all but disappears on a light tile.
internal fun toneOnLight(pixels: IntArray): IconTone {
    var weight = 0f
    var contrast = 0f
    var saturation = 0f
    var luminance = 0f
    var strongest = 0f
    val tile = LIGHT_TILE.luminance() + 0.05f
    pixels.forEach { pixel ->
        val color = Color(pixel)
        if (color.alpha < MIN_ALPHA) return@forEach
        val shown = color.compositeOver(LIGHT_TILE).luminance() + 0.05f
        val brightest = maxOf(color.red, color.green, color.blue)
        val darkest = minOf(color.red, color.green, color.blue)
        weight += color.alpha
        contrast += color.alpha * maxOf(shown, tile) / minOf(shown, tile)
        saturation += color.alpha * if (brightest > 0f) (brightest - darkest) / brightest else 0f
        luminance += color.alpha * color.copy(alpha = 1f).luminance()
        strongest = maxOf(strongest, color.alpha)
    }
    if (weight == 0f || contrast / weight >= PALE_CONTRAST || saturation / weight >= PALE_SATURATION) return IconTone.Unchanged
    return IconTone(
        brightness = (TARGET_LUMINANCE / (luminance / weight).coerceAtLeast(0.01f)).pow(1 / GAMMA).coerceAtMost(1f),
        alpha = (1f / strongest).coerceIn(1f, MAX_ALPHA_BOOST),
    )
}

private val tones = ConcurrentHashMap<String, IconTone>()

internal fun lightTileFilter(context: Context, art: WeatherIconArt): ColorFilter? {
    val tone = tones.getOrPut(art.key) {
        val bitmap = WeatherIconPacks.drawable(context, art)?.toBitmap(SAMPLE_PX, SAMPLE_PX) ?: return null
        toneOnLight(IntArray(SAMPLE_PX * SAMPLE_PX).also { bitmap.getPixels(it, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX) })
    }
    if (tone == IconTone.Unchanged) return null
    return ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(tone.brightness, tone.brightness, tone.brightness, tone.alpha) })
}
