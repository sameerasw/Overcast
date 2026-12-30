package com.sameerasw.overcast.weather.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.ui.features.weather.SCENE_ASPECT
import com.sameerasw.overcast.ui.features.weather.SCENE_FADE_START
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.drawSkyBody
import com.sameerasw.overcast.ui.features.weather.sceneTint
import com.sameerasw.overcast.ui.features.weather.snowTint
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.scene.LocationScene
import com.sameerasw.overcast.weather.scene.NightMoment
import com.sameerasw.overcast.weather.scene.ScenePlace
import com.sameerasw.overcast.weather.scene.SceneStills
import com.sameerasw.overcast.weather.scene.SceneWeather
import com.sameerasw.overcast.weather.scene.WATER_FADE_START
import com.sameerasw.overcast.weather.scene.planes
import kotlin.math.ceil

internal const val SKY_FRACTION = 0.42f
internal const val SCENE_BOTTOM = 0.62f
internal const val SCENE_ALPHA = 0.85f
internal const val PARALLAX = 0.06f

// The wallpaper at rest, for the settings preview. The mask is opaque wherever the scene leaves the sky open, for a clock behind it.
internal class WallpaperStill(val image: Bitmap, val mask: Bitmap?, val ink: Int) {
    companion object {
        // Slow, so it belongs on a background thread.
        fun render(context: Context, snapshot: WeatherSnapshot?, now: Long, timeOverride: String?, scene: LocationScene?, width: Int, height: Int, density: Float, light: Boolean): WallpaperStill {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            val palette = WeatherPalette.from(snapshot, now, timeOverride, light)
            val colors = intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), palette.base.toArgb(), palette.base.toArgb())
            val sky = Paint().apply { shader = LinearGradient(0f, 0f, 0f, height.toFloat(), colors, floatArrayOf(0f, 0.4f, 0.8f, 1f), Shader.TileMode.CLAMP) }
            canvas.drawPaint(sky)
            if (snapshot != null) {
                CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(width.toFloat(), height * SKY_FRACTION)) { drawSkyBody(snapshot, now) }
            }
            if (scene == null) return WallpaperStill(image, null, palette.onBase.toArgb())

            val bleed = width * PARALLAX
            val bottom = height * SCENE_BOTTOM
            val sceneHeight = width * SCENE_ASPECT
            val place = ScenePlace(left = -bleed, top = bottom - sceneHeight, width = width + 2 * bleed, height = sceneHeight)
            val planes = scene.planes(context)
            planes.prepare(ceil(place.width).toInt(), ceil(sceneHeight).toInt())
            val area = RectF(place.left, place.top, place.left + place.width, bottom)
            val layer = canvas.saveLayer(area, Paint().apply { alpha = (SCENE_ALPHA * 255).toInt() })
            planes.draw(canvas, place, Paint(Paint.FILTER_BITMAP_FLAG).apply { color = sceneTint(palette).toArgb() })
            val moment = snapshot?.let { NightMoment.of(it, now) }
            val snow = snapshot?.let { SceneWeather.of(it).snow } ?: 0f
            SceneStills.overlay(context, scene, ceil(place.width).toInt(), moment, snow, snowTint(palette).toArgb())
                ?.let { canvas.drawBitmap(it, null, area, Paint(Paint.FILTER_BITMAP_FLAG)) }
            val fadeStart = if ((scene as? LocationScene.Place)?.place?.hasWater == true) WATER_FADE_START else SCENE_FADE_START
            val fade = Paint().apply {
                shader = LinearGradient(0f, place.top + sceneHeight * fadeStart, 0f, bottom, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawRect(area, fade)
            canvas.restoreToCount(layer)

            val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
            planes.hide(Canvas(mask), place)
            return WallpaperStill(image, mask, palette.onBase.toArgb())
        }
    }
}
