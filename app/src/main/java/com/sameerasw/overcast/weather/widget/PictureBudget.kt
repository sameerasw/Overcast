package com.sameerasw.overcast.weather.widget

import android.graphics.Bitmap
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.scale
import java.util.IdentityHashMap
import kotlin.math.sqrt

private const val BYTES_PER_PIXEL = 4L

// Android 17 shows an error in place of a snapping widget whose pictures add up to more than 20 MB.
private const val SYSTEM_LIMIT_BYTES = 19L * 1024 * 1024

// No picture gets more than this much of what is left, so there is always room for the ones after it.
private const val LARGEST_SHARE = 0.6

internal class PictureBudget(private val limit: Long = SYSTEM_LIMIT_BYTES) {
    var used = 0L
        private set

    fun fit(width: Int, height: Int): IntSize {
        val bytes = width * height * BYTES_PER_PIXEL
        val allowed = (limit - used) * LARGEST_SHARE
        val scale = if (bytes <= allowed) 1.0 else sqrt(allowed / bytes)
        val size = IntSize((width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1))
        used += size.width * size.height * BYTES_PER_PIXEL
        return size
    }
}

// Pictures are stretched to the size they are shown at, so a smaller one only looks softer.
internal class FittedPictures {
    private val budget = PictureBudget()
    private val fitted = IdentityHashMap<Bitmap, Bitmap>()

    fun of(bitmap: Bitmap): Bitmap = fitted.getOrPut(bitmap) {
        val size = budget.fit(bitmap.width, bitmap.height)
        if (size.width == bitmap.width && size.height == bitmap.height) bitmap else bitmap.scale(size.width, size.height)
    }
}
