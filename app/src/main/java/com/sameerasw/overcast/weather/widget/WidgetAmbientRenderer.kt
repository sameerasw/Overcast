package com.sameerasw.overcast.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.drawMoonPhase
import com.sameerasw.overcast.ui.features.weather.sceneTint
import com.sameerasw.overcast.ui.features.weather.skyState
import com.sameerasw.overcast.weather.effects.SunAnchor
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.drawWeatherEffectsStill
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.moonPhaseAt
import com.sameerasw.overcast.weather.scene.PlaceScene
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

// The app's sky background (palette gradient plus the sun or moon glow), drawn for the widget.
object WidgetAmbientRenderer {
    private const val MAX_SIDE_PX = 600
    private const val REFERENCE_AREA_DP = 400f * 850f
    private const val EFFECT_STRENGTH = 1.7f
    private const val GLOW_SHARE = 0.55f
    private const val SCENE_ALPHA = 0.85f
    private const val SUN = 0xFFFFE2A8.toInt()
    private const val MOON = 0xFFE6ECFF.toInt()

    fun render(
        snapshot: WeatherSnapshot?,
        now: Long,
        timeOverride: String?,
        spec: WeatherEffectSpec,
        widthPx: Int,
        heightPx: Int,
        cornerPx: Float,
        density: Float,
        drawSky: Boolean = true,
        drawBody: Boolean = true,
        scene: Drawable? = null,
    ): Bitmap {
        val scale = min(1f, MAX_SIDE_PX.toFloat() / maxOf(widthPx, heightPx, 1))
        val w = (widthPx * scale).toInt().coerceAtLeast(1)
        val h = (heightPx * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = cornerPx * scale
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) })

        val palette = WeatherPalette.from(snapshot, now, timeOverride)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), palette.base.toArgb(), palette.base.toArgb()),
                floatArrayOf(0f, 0.4f, 0.8f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        if (drawSky) canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)

        val body = snapshot?.let { skyState(it, now) }?.let { (t, isSun) -> SkyPlace.at(w, h, t, isSun) }
        if (drawBody) body?.let { drawBody(canvas, w, h, it, snapshot.moonPhaseAt(now), density * scale) }
        scene?.let { drawScene(canvas, it, palette, w.toFloat(), h.toFloat()) }

        if (!spec.isEmpty) {
            val sun = body?.takeIf { it.isSun }?.let { SunAnchor(Offset(it.x, it.y), it.fade) }
            val areaDp = (widthPx / density) * (heightPx / density)
            val areaScale = (areaDp / REFERENCE_AREA_DP).coerceIn(0.2f, 1f)
            CanvasDrawScope().draw(
                Density(density * scale),
                LayoutDirection.Ltr,
                ComposeCanvas(canvas),
                Size(w.toFloat(), h.toFloat()),
            ) {
                drawWeatherEffectsStill(spec, EFFECT_STRENGTH, areaScale, sun)
            }
        }
        return bitmap
    }

    private fun drawScene(canvas: Canvas, scene: Drawable, palette: WeatherPalette, width: Float, height: Float) {
        val top = sceneTop(width, height)
        val sceneHeight = width * PlaceScene.SCENE_HEIGHT / PlaceScene.SCENE_WIDTH
        scene.setTint(sceneTint(palette).toArgb())
        scene.setBounds(0, top.toInt(), width.toInt(), (top + sceneHeight).toInt())
        val layer = canvas.saveLayer(0f, top, width, height, Paint().apply { alpha = (SCENE_ALPHA * 255).toInt() })
        scene.draw(canvas)
        val fade = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(
                0f, top, 0f, height,
                intArrayOf(android.graphics.Color.BLACK, android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, top, width, height, fade)
        canvas.restoreToCount(layer)
    }

    fun body(snapshot: WeatherSnapshot?, now: Long, widthPx: Int, heightPx: Int, density: Float): Pair<Bitmap, Offset>? {
        val current = snapshot ?: return null
        val (t, isSun) = skyState(current, now) ?: return null
        val place = SkyPlace.at(widthPx, heightPx, t, isSun)
        val radius = (min(widthPx, heightPx) * GLOW_SHARE).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(radius * 2, radius * 2, Bitmap.Config.ARGB_8888)
        val centred = SkyPlace(radius.toFloat(), radius.toFloat(), place.fade, isSun)
        drawBody(Canvas(bitmap), widthPx, heightPx, centred, current.moonPhaseAt(now), density)
        return bitmap to Offset(place.x, place.y)
    }

    private class SkyPlace(val x: Float, val y: Float, val fade: Float, val isSun: Boolean) {
        companion object {
            fun at(w: Int, h: Int, t: Float, isSun: Boolean) = SkyPlace(
                x = w * (0.9f - 0.8f * t),
                y = h * (0.66f - 0.4f * sin(PI.toFloat() * t)),
                fade = (min(t, 1f - t) / 0.1f).coerceIn(0f, 1f),
                isSun = isSun,
            )
        }
    }

    private fun drawBody(canvas: Canvas, w: Int, h: Int, body: SkyPlace, moonPhase: Double, density: Float) {
        val alpha = 0.5f * body.fade
        if (alpha <= 0f) return
        val color = if (body.isSun) SUN else MOON
        val glowRadius = min(w, h) * GLOW_SHARE
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(body.x, body.y, glowRadius, withAlpha(color, alpha * 0.55f), withAlpha(color, 0f), Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(body.x, body.y, glowRadius, glow)
        if (body.isSun) {
            val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = withAlpha(color, alpha * 0.7f) }
            canvas.drawCircle(body.x, body.y, min(w, h) * 0.09f, core)
        } else {
            CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, ComposeCanvas(canvas), Size(w.toFloat(), h.toFloat())) {
                drawMoonPhase(Offset(body.x, body.y), min(w, h) * 0.08f, moonPhase, Color(MOON), litAlpha = alpha * 0.8f, darkAlpha = alpha * 0.16f)
            }
        }
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24)
}
