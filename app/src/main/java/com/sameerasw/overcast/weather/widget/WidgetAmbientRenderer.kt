package com.sameerasw.overcast.weather.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.sameerasw.overcast.ui.features.weather.WeatherPalette
import com.sameerasw.overcast.ui.features.weather.drawMoonPhase
import com.sameerasw.overcast.ui.features.weather.sceneTint
import com.sameerasw.overcast.ui.features.weather.snowTint
import com.sameerasw.overcast.weather.effects.LIGHT_EFFECT_INK
import com.sameerasw.overcast.weather.effects.SunAnchor
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.drawWeatherEffectsStill
import com.sameerasw.overcast.weather.effects.withoutStars
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.moonPhaseAt
import com.sameerasw.overcast.ui.features.weather.BodyInSky
import com.sameerasw.overcast.ui.features.weather.bodyInSky
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

// The app's sky background (palette gradient plus the sun or moon glow), drawn for the widget.
internal object WidgetAmbientRenderer {
    private const val MAX_SIDE_PX = 600
    private const val REFERENCE_AREA_DP = 400f * 850f
    private const val EFFECT_STRENGTH = 1.7f
    private const val GLOW_SHARE = 0.55f
    private const val HORIZON_SHADE = 0.45f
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
        scene: SolidScene? = null,
        horizon: Boolean = scene != null,
        light: Boolean = false,
    ): Bitmap {
        val scale = min(1f, MAX_SIDE_PX.toFloat() / maxOf(widthPx, heightPx, 1))
        val w = (widthPx * scale).toInt().coerceAtLeast(1)
        val h = (heightPx * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = cornerPx * scale
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) })

        val palette = WeatherPalette.from(snapshot, now, timeOverride, light)
        // The sky usually ends in black, which would hide a scene standing at the bottom.
        val colors = if (horizon) {
            intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), lerp(palette.glowSecondary, palette.base, HORIZON_SHADE).toArgb())
        } else {
            intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), palette.base.toArgb(), palette.base.toArgb())
        }
        val stops = if (horizon) floatArrayOf(0f, 0.55f, 1f) else floatArrayOf(0f, 0.4f, 0.8f, 1f)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                colors,
                stops,
                Shader.TileMode.CLAMP,
            )
        }
        if (drawSky) canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), sky)

        val body = snapshot?.let { bodyInSky(it, now) }?.let { SkyPlace.at(w, h, it) }
        if (drawBody) body?.let { drawBody(canvas, w, h, it, snapshot.moonPhaseAt(now), density * scale) }
        scene?.let {
            val top = sceneTop(w.toFloat(), h.toFloat())
            canvas.drawBitmap(it.draw(w, palette.glowSecondary.toArgb(), sceneTint(palette).toArgb()), 0f, top, null)
            it.overlay(w, snowTint(palette).toArgb())?.let { overlay -> canvas.drawBitmap(overlay, 0f, top, null) }
        }

        val effects = if (light) spec.withoutStars() else spec
        if (!effects.isEmpty) {
            val sun = body?.takeIf { it.isSun }?.let { SunAnchor(Offset(it.x, it.y), it.fade) }
            val areaDp = (widthPx / density) * (heightPx / density)
            val areaScale = (areaDp / REFERENCE_AREA_DP).coerceIn(0.2f, 1f)
            CanvasDrawScope().draw(
                Density(density * scale),
                LayoutDirection.Ltr,
                ComposeCanvas(canvas),
                Size(w.toFloat(), h.toFloat()),
            ) {
                drawWeatherEffectsStill(effects, EFFECT_STRENGTH, areaScale, sun, ink = if (light) LIGHT_EFFECT_INK else Color.White)
            }
        }
        return bitmap
    }

    // Only the scene, for a Material surface to show through. White unless it can't be tinted where it's shown.
    fun silhouette(scene: SolidScene, widthPx: Int, heightPx: Int, cornerPx: Float, tint: Int? = null): Bitmap {
        val scale = min(1f, MAX_SIDE_PX.toFloat() / maxOf(widthPx, heightPx, 1))
        val w = (widthPx * scale).toInt().coerceAtLeast(1)
        val h = (heightPx * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val radius = cornerPx * scale
        canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) })
        val paint = tint?.let { Paint().apply { colorFilter = PorterDuffColorFilter(it, PorterDuff.Mode.SRC_IN) } }
        canvas.drawBitmap(scene.silhouette(w), 0f, sceneTop(w.toFloat(), h.toFloat()), paint)
        return bitmap
    }

    // The part of a finished background that the scene covers, to lay over something standing behind it.
    fun sceneInFront(ambient: Bitmap, scene: SolidScene): Bitmap {
        val black = Color.Black.toArgb()
        val bitmap = Bitmap.createBitmap(ambient.width, ambient.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawBitmap(scene.draw(ambient.width, black, black), 0f, sceneTop(ambient.width.toFloat(), ambient.height.toFloat()), null)
        canvas.drawBitmap(ambient, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
        return bitmap
    }

    fun body(snapshot: WeatherSnapshot?, now: Long, widthPx: Int, heightPx: Int, density: Float): Pair<Bitmap, Offset>? {
        val current = snapshot ?: return null
        val place = SkyPlace.at(widthPx, heightPx, bodyInSky(current, now) ?: return null)
        val radius = (min(widthPx, heightPx) * GLOW_SHARE).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(radius * 2, radius * 2, Bitmap.Config.ARGB_8888)
        val centred = SkyPlace(radius.toFloat(), radius.toFloat(), place.fade, place.isSun)
        drawBody(Canvas(bitmap), widthPx, heightPx, centred, current.moonPhaseAt(now), density)
        return bitmap to Offset(place.x, place.y)
    }

    private class SkyPlace(val x: Float, val y: Float, val fade: Float, val isSun: Boolean) {
        companion object {
            fun at(w: Int, h: Int, body: BodyInSky): SkyPlace {
                val t = body.progress
                return SkyPlace(
                    x = w * (0.1f + 0.8f * t),
                    y = h * (0.66f - 0.4f * sin(PI.toFloat() * t)),
                    fade = (min(t, 1f - t) / 0.1f).coerceIn(0f, 1f) * body.fade,
                    isSun = body.isSun,
                )
            }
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
