package com.sameerasw.overcast.weather.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import kotlin.math.ceil

private const val CACHE_BYTES = 12 * 1024 * 1024

// Lights and lying snow as a picture to lay over a scene that doesn't move, such as a widget's or a card's.
internal object SceneStills {
    private data class Key(val scene: LocationScene, val width: Int, val moment: NightMoment?, val snow: Float, val snowColor: Int)

    private val cache = object : LruCache<Key, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.byteCount
    }

    // Slow the first time, so it belongs on a background thread. Null when the scene has neither.
    @Synchronized
    fun overlay(context: Context, scene: LocationScene, width: Int, moment: NightMoment?, snow: Float, snowColor: Int): Bitmap? {
        val place = (scene as? LocationScene.Place)?.place?.takeIf { place -> place.scene.any { it.hasMarks } }
        val night = moment?.takeIf { place != null && it.darkness > 0f }
        if (width <= 0 || (night == null && snow <= 0f)) return null
        val key = Key(scene, width, night, snow, if (snow > 0f) snowColor else 0)
        cache.get(key)?.let { return it }
        val height = ceil(width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val planes = scene.planes(context)
        planes.prepare(width, height)
        val whole = ScenePlace(0f, 0f, width.toFloat(), height.toFloat())
        if (snow > 0f) {
            planes.snow = snow
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = snowColor }
            planes.drawSnow(canvas, whole, paint)
        }
        if (night != null && place != null) SceneLights.of(place, width)?.drawStill(canvas, planes, whole, night)
        cache.put(key, bitmap)
        return bitmap
    }
}
