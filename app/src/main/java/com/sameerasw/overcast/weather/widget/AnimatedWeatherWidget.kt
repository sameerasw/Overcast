@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package com.sameerasw.overcast.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.remote.creation.CreationDisplayInfo
import androidx.compose.remote.creation.Rc
import androidx.compose.remote.creation.RemoteComposeWriter
import androidx.compose.remote.creation.actions.HostAction
import androidx.compose.remote.creation.modifiers.RecordingModifier
import androidx.compose.remote.creation.profile.RcPlatformProfiles
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.color.DynamicThemeColorProviders
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.drawDrop
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "AnimatedWidget"
private const val CLICK_ID = 1
private const val MIN_DOCUMENT_VERSION = 6L
private const val DURATION_S = 0.6f
private const val AMBIENT_SCALE = 0.5f
private const val BODY_DURATION_S = 1.3f
private const val DROP_AREA_DP = 700f
private const val DROP_VARIANTS = 4
private const val DROP_STRENGTH = 1.7f * 1.6f
private const val DROP_SPEED_DP = 260f
private const val DROP_SLOW_FACTOR = 0.055f
private const val DROP_SLOWDOWN_S = 0.5f

private enum class Entrance { RISE, POP }

private class Scenery(
    val sky: Bitmap,
    val glow: Bitmap?,
    val body: Bitmap?,
    val weather: Bitmap?,
    val bodyX: Float,
    val bodyY: Float,
)

private class Sprite(val bitmap: Bitmap, val left: Float, val top: Float, val delay: Float, val entrance: Entrance)

object AnimatedWeatherWidget {
    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 36 && RemoteViews.DrawInstructions.getSupportedVersion() >= MIN_DOCUMENT_VERSION

    internal fun isEnabled(context: Context, appWidgetId: Int): Boolean {
        if (!isSupported) return false
        val provider = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(appWidgetId)?.provider
        val store = WidgetConfigStore(context)
        return provider?.className == WeatherWidgetReceiver::class.java.name &&
            store.animate(appWidgetId) &&
            store.background(appWidgetId) != WidgetBackground.BLUR
    }

    internal suspend fun publish(context: Context, appWidgetId: Int): Boolean {
        if (Build.VERSION.SDK_INT < 36 || !isEnabled(context, appWidgetId)) return false
        return try {
            WidgetHub.ensureLoaded(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
            val location = WidgetConfigStore(context).location(appWidgetId)
            val weather = WidgetHub.weather.value[location.key] ?: return false
            val manager = AppWidgetManager.getInstance(context)
            val sizes = sizes(manager, appWidgetId)
            val click = PendingIntent.getActivity(
                context,
                appWidgetId,
                openAppIntent(context, weather.location),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val views = sizes.associateWith { size ->
                val document = document(context, appWidgetId, weather, DpSize(size.width.dp, size.height.dp))
                RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(document)).build())
                    .apply { setOnClickPendingIntent(CLICK_ID, click) }
            }
            manager.updateAppWidget(appWidgetId, views.values.singleOrNull() ?: RemoteViews(views))
            Log.d(TAG, "Sent animated widget $appWidgetId, player version ${RemoteViews.DrawInstructions.getSupportedVersion()}")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to the static widget", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun sizes(manager: AppWidgetManager, appWidgetId: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(appWidgetId)
        val exact = if (Build.VERSION.SDK_INT >= 31) {
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        } else null
        return exact?.takeIf { it.isNotEmpty() }?.distinct() ?: listOf(
            SizeF(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).coerceAtLeast(110).toFloat(),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).coerceAtLeast(70).toFloat(),
            ),
        )
    }

    private fun document(context: Context, appWidgetId: Int, weather: WidgetWeather, size: DpSize): ByteArray {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val store = WidgetConfigStore(context)
        val mode = store.background(appWidgetId)
        val width = (size.width.value * density).roundToInt().coerceAtLeast(1)
        val height = (size.height.value * density).roundToInt().coerceAtLeast(1)
        val sprites = sprites(context, appWidgetId, weather, size, mode)
        val rain = weather.effectSpec.layers.filterIsInstance<WeatherEffectLayer.Rain>().firstOrNull()
        val dropColor = if (mode.plated) DynamicThemeColorProviders.onSurface.getColor(context).toArgb() else WIDGET_TEXT_ARGB
        val scenery = if (mode == WidgetBackground.AMBIENT) scenery(context, weather, width, height) else null
        val writer = RcPlatformProfiles.WIDGETS_V6.create(CreationDisplayInfo(width, height, metrics.densityDpi), null)
        writer.root {
            writer.startCanvas(RecordingModifier().fillMaxSize().onClick(HostAction(CLICK_ID)))
            if (mode == WidgetBackground.MATERIAL) {
                val corner = WIDGET_CORNER.value * density
                writer.rcPaint.setColor(DynamicThemeColorProviders.widgetBackground.getColor(context).toArgb()).commit()
                writer.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner)
            }
            writer.rcPaint.setColor(android.graphics.Color.WHITE).commit()
            scenery?.let { writer.drawScenery(it, width.toFloat(), height.toFloat()) }
            rain?.let { writer.drawRain(it, width.toFloat(), height.toFloat(), density, dropColor, appWidgetId) }
            sprites.forEach { writer.draw(it, density) }
            writer.endCanvas()
        }
        return writer.encodeToByteArray()
    }

    private fun scenery(context: Context, weather: WidgetWeather, width: Int, height: Int): Scenery {
        val density = context.resources.displayMetrics.density
        val layers = weather.effectSpec.layers.filterNot { it is WeatherEffectLayer.Rain }
        val (glow, others) = layers.partition { it is WeatherEffectLayer.SunGlow }
        val scaledWidth = (width * AMBIENT_SCALE).toInt().coerceAtLeast(1)
        val scaledHeight = (height * AMBIENT_SCALE).toInt().coerceAtLeast(1)
        fun render(effects: List<WeatherEffectLayer>, sky: Boolean) = WidgetAmbientRenderer.render(
            weather.snapshot,
            weather.now,
            weather.timeOverride,
            WeatherEffectSpec(effects),
            scaledWidth,
            scaledHeight,
            if (sky) WIDGET_CORNER.value * density * AMBIENT_SCALE else 0f,
            density * AMBIENT_SCALE,
            drawSky = sky,
            drawBody = false,
        )
        val body = WidgetAmbientRenderer.body(weather.snapshot, weather.now, scaledWidth, scaledHeight, density * AMBIENT_SCALE)
        return Scenery(
            sky = render(emptyList(), sky = true),
            glow = glow.takeIf { it.isNotEmpty() }?.let { render(it, sky = false) },
            body = body?.first,
            weather = others.takeIf { it.isNotEmpty() }?.let { render(it, sky = false) },
            bodyX = (body?.second?.x ?: 0f) / AMBIENT_SCALE,
            bodyY = (body?.second?.y ?: 0f) / AMBIENT_SCALE,
        )
    }

    private fun RemoteComposeWriter.drawScenery(scenery: Scenery, width: Float, height: Float) {
        drawBitmap(scenery.sky, 0f, 0f, width, height, "")
        val progress = progress(0f, BODY_DURATION_S)
        val remaining = floatExpression(1f, progress, Rc.FloatExpression.SUB)
        scenery.glow?.let {
            rcPaint.setAlpha(progress).commit()
            drawBitmap(it, 0f, 0f, width, height, "")
        }
        scenery.body?.let {
            val radius = it.width / 2f / AMBIENT_SCALE
            save()
            translate(
                floatExpression(remaining, width * 0.3f, Rc.FloatExpression.MUL),
                floatExpression(remaining, remaining, Rc.FloatExpression.MUL, height * 0.7f, Rc.FloatExpression.MUL),
            )
            rcPaint.setAlpha(progress).commit()
            drawBitmap(
                it,
                scenery.bodyX - radius,
                scenery.bodyY - radius,
                scenery.bodyX + radius,
                scenery.bodyY + radius,
                "",
            )
            restore()
        }
        rcPaint.setAlpha(1f).commit()
        scenery.weather?.let { drawBitmap(it, 0f, 0f, width, height, "") }
    }

    private fun RemoteComposeWriter.progress(delay: Float, duration: Float = DURATION_S): Float = floatExpression(
        1f,
        1f, Rc.Time.ANIMATION_TIME, delay, Rc.FloatExpression.SUB, duration, Rc.FloatExpression.DIV,
        0f, Rc.FloatExpression.MAX, 1f, Rc.FloatExpression.MIN,
        Rc.FloatExpression.SUB, 3f, Rc.FloatExpression.POW,
        Rc.FloatExpression.SUB,
        Rc.Time.CONTINUOUS_SEC, 0f, Rc.FloatExpression.MUL, Rc.FloatExpression.ADD,
    )

    private fun RemoteComposeWriter.drawRain(
        rain: WeatherEffectLayer.Rain,
        width: Float,
        height: Float,
        density: Float,
        color: Int,
        seed: Int,
    ) {
        val count = (width * height / (density * density) / DROP_AREA_DP * rain.intensity).toInt().coerceIn(8, 60)
        val drops = List(DROP_VARIANTS) { dropBitmap(rain, it / (DROP_VARIANTS - 1f), density, color) }
        val span = height + drops.maxOf { it.height }
        val drift = rain.slant * span
        val random = Random(seed)
        rcPaint.setColor(android.graphics.Color.WHITE).setAlpha(1f).commit()
        val travel = floatExpression(
            Rc.Time.ANIMATION_TIME, DROP_SLOW_FACTOR, Rc.FloatExpression.MUL,
            (1f - DROP_SLOW_FACTOR) * DROP_SLOWDOWN_S,
            1f, 0f, Rc.Time.ANIMATION_TIME, Rc.FloatExpression.SUB, DROP_SLOWDOWN_S, Rc.FloatExpression.DIV,
            Rc.FloatExpression.EXP, Rc.FloatExpression.SUB,
            Rc.FloatExpression.MUL, Rc.FloatExpression.ADD,
        )
        repeat(count) {
            val drop = drops.random(random)
            val x = random.nextFloat() * (width + drift) - drift
            val phase = random.nextFloat() * span
            val speed = DROP_SPEED_DP * density * (0.85f + random.nextFloat() * 0.3f)
            val fall = floatExpression(
                travel, speed, Rc.FloatExpression.MUL, phase, Rc.FloatExpression.ADD,
                span, Rc.FloatExpression.MOD,
            )
            save()
            translate(floatExpression(fall, rain.slant, Rc.FloatExpression.MUL), fall)
            drawBitmap(drop, x, -drop.height.toFloat(), x + drop.width, 0f, "")
            restore()
        }
    }

    private fun dropBitmap(rain: WeatherEffectLayer.Rain, size: Float, density: Float, color: Int): Bitmap {
        val length = (8f + 10f * rain.intensity) * (0.6f + 0.4f * size) * density
        val radius = 1.5f * (0.75f + 0.5f * size) * density
        val lean = rain.slant * length
        val width = ceil(lean + radius * 2).toInt() + 2
        val height = ceil(length + radius).toInt() + 2
        val alpha = ((0.12f + 0.2f * rain.intensity) * (0.6f + 0.4f * size) * DROP_STRENGTH).coerceAtMost(1f)
        val bitmap = createBitmap(width, height)
        CanvasDrawScope().draw(
            Density(density),
            LayoutDirection.Ltr,
            ComposeCanvas(Canvas(bitmap)),
            Size(width.toFloat(), height.toFloat()),
        ) {
            val tail = radius + 1f
            drawDrop(Path(), tail, 1f, tail + lean, 1f + length, radius, alpha)
        }
        val tinted = createBitmap(width, height)
        val paint = Paint().apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }
        Canvas(tinted).drawBitmap(bitmap, 0f, 0f, paint)
        return tinted
    }

    private fun RemoteComposeWriter.draw(sprite: Sprite, density: Float) {
        val progress = progress(sprite.delay)
        val right = sprite.left + sprite.bitmap.width
        val bottom = sprite.top + sprite.bitmap.height
        save()
        when (sprite.entrance) {
            Entrance.RISE -> translate(0f, floatExpression(1f, progress, Rc.FloatExpression.SUB, 16f * density, Rc.FloatExpression.MUL))
            Entrance.POP -> {
                val zoom = floatExpression(progress, 0.4f, Rc.FloatExpression.MUL, 0.6f, Rc.FloatExpression.ADD)
                scale(zoom, zoom, (sprite.left + right) / 2, (sprite.top + bottom) / 2)
            }
        }
        rcPaint.setAlpha(progress).commit()
        drawBitmap(sprite.bitmap, sprite.left, sprite.top, right, bottom, "")
        restore()
    }

    private fun sprites(
        context: Context,
        appWidgetId: Int,
        weather: WidgetWeather,
        size: DpSize,
        mode: WidgetBackground,
    ): List<Sprite> {
        val density = context.resources.displayMetrics.density
        val fontScale = context.widgetFontScale
        val shadow = mode == WidgetBackground.NONE
        val color = if (mode.plated) DynamicThemeColorProviders.onSurface.getColor(context).toArgb() else WIDGET_TEXT_ARGB
        val muted = ColorUtils.setAlphaComponent(color, 170)
        val data = weatherWidgetData(context, weather, WidgetConfigStore(context).forecast(appWidgetId))
        val padding = size.fitSpacing(resolveSpacing(context, appWidgetId, mode))
        val innerWidth = size.width - padding * 2
        val sectionGap = padding * 0.5f
        val showForecast = data.forecast.isNotEmpty() && size.height - padding * 2 - sectionGap >= 88.dp
        val forecastHeight = if (showForecast) (size.height * 0.36f).coerceIn(56.dp, 120.dp) else 0.dp
        val topHeight = size.height - padding * 2 - forecastHeight - if (showForecast) sectionGap else 0.dp
        val textScale = size.textScale(DpSize(220.dp, 180.dp))
        val left = padding.value * density
        val top = padding.value * density
        val innerPx = innerWidth.value * density
        val topPx = topHeight.value * density
        val gapPx = 8f * density
        val sprites = mutableListOf<Sprite>()

        fun text(value: String, sizeDp: Float, maxWidth: Float, argb: Int) = WidgetTemperatureRenderer.renderText(
            context, value, sizeDp * density, maxWidth.toInt().coerceAtLeast(1), argb, shadow = shadow,
        )

        if (useInlineWeather(innerWidth, topHeight)) {
            val digits = WidgetTemperatureRenderer.render(
                context, data.temperature, (innerPx * 0.36f * textScale).toInt(),
                (minOf(topHeight * 0.86f, innerWidth * 0.26f).value * textScale * density).toInt(), color, shadow = shadow,
            )
            val iconPx = if (innerWidth >= 190.dp) ((topHeight * 0.4f).coerceIn(18.dp, 40.dp).value * textScale * density).toInt() else 0
            val labelSize = minOf((innerWidth.value * 0.085f).coerceIn(12f, 22f) * textScale * fontScale, topHeight.value * 0.45f)
            val label = text(data.subtitle, labelSize, innerPx - digits.width - iconPx - gapPx * 3, color)
            val total = digits.width + gapPx + (if (iconPx > 0) iconPx + gapPx else 0f) + label.width
            var x = left + (innerPx - total) / 2
            fun centred(bitmap: Bitmap) = top + (topPx - bitmap.height) / 2
            sprites += Sprite(digits, x, centred(digits), 0f, Entrance.RISE)
            x += digits.width + gapPx
            if (iconPx > 0) {
                val icon = iconBitmap(context, data.icon, iconPx, color)
                sprites += Sprite(icon, x, centred(icon), 0.15f, Entrance.POP)
                x += iconPx + gapPx
            }
            sprites += Sprite(label, x, centred(label), 0.25f, Entrance.RISE)
        } else {
            val showSubtitle = topHeight >= 72.dp
            val subtitleHeight = if (showSubtitle) (topHeight * 0.2f).coerceIn(24.dp, 34.dp) * textScale else 0.dp
            val subtitlePx = subtitleHeight.value * density
            val areaPx = topPx - subtitlePx - if (showSubtitle) sectionGap.value * density else 0f
            val digits = WidgetTemperatureRenderer.render(
                context, data.temperature, (innerPx * 0.9f).toInt(), (areaPx * 0.92f).toInt(), color, shadow = shadow,
            )
            sprites += Sprite(digits, left + (innerPx - digits.width) / 2, top + (areaPx - digits.height) / 2, 0f, Entrance.RISE)
            if (showSubtitle) {
                val iconPx = (subtitlePx * 0.7f).toInt().coerceAtLeast(1)
                val icon = iconBitmap(context, data.icon, iconPx, color)
                val label = text(data.subtitle, (subtitleHeight.value * 0.5f).coerceIn(10f, 15f) * fontScale, innerPx - iconPx - gapPx, color)
                val x = left + (innerPx - iconPx - gapPx - label.width) / 2
                val rowTop = top + topPx - subtitlePx
                sprites += Sprite(icon, x, rowTop + (subtitlePx - iconPx) / 2, 0.15f, Entrance.POP)
                sprites += Sprite(label, x + iconPx + gapPx, rowTop + (subtitlePx - label.height) / 2, 0.25f, Entrance.RISE)
            }
        }

        if (showForecast) {
            val hasSecondary = data.forecast.any { it.secondary != null }
            val rowScale = DpSize(innerWidth, forecastHeight).textScale(DpSize(320.dp, 120.dp))
            val count = (innerWidth.value / 56f).toInt().coerceAtLeast(2).coerceAtMost(data.forecast.size)
            val columnPx = innerPx / count
            val iconPx = ((forecastHeight * if (hasSecondary) 0.28f else 0.32f).coerceIn(18.dp, 40.dp).value * rowScale * density).toInt()
            val tempPx = (forecastHeight * 0.2f).coerceIn(16.dp, 34.dp).value * rowScale * density
            val labelSize = ((forecastHeight.value * 0.13f).coerceIn(10f, 14f) * rowScale).coerceAtLeast(9f) * fontScale
            val rowTop = top + topPx + sectionGap.value * density
            val rowPx = forecastHeight.value * density

            fun temperature(value: String, heightPx: Float, argb: Int) = WidgetTemperatureRenderer.render(
                context, value, (columnPx * 0.8f).toInt(), heightPx.toInt().coerceAtLeast(1), argb,
                widthAxis = 60, weightAxis = 300, shadow = shadow,
            )

            data.forecast.take(count).forEachIndexed { index, item ->
                val stack = listOfNotNull(
                    text(item.label, labelSize, columnPx, color),
                    iconBitmap(context, item.icon, iconPx.coerceAtLeast(1), color),
                    temperature(item.primary, tempPx, color),
                    item.secondary?.let { temperature(it, tempPx * 0.8f, muted) },
                )
                val spacing = 3f * density
                val needed = stack.sumOf { it.height }.toFloat()
                val shrink = ((rowPx - spacing * (stack.size - 1)) / needed).coerceAtMost(1f)
                var y = rowTop + (rowPx - needed * shrink - spacing * (stack.size - 1)) / 2
                stack.forEach { original ->
                    val bitmap = if (shrink < 1f) {
                        Bitmap.createScaledBitmap(
                            original,
                            (original.width * shrink).toInt().coerceAtLeast(1),
                            (original.height * shrink).toInt().coerceAtLeast(1),
                            true,
                        )
                    } else original
                    val x = left + columnPx * index + (columnPx - bitmap.width) / 2
                    sprites += Sprite(bitmap, x, y, 0.35f + index * 0.07f, Entrance.RISE)
                    y += bitmap.height + spacing
                }
            }
        }
        return sprites
    }

    private fun iconBitmap(context: Context, art: WeatherIconArt, sizePx: Int, color: Int): Bitmap {
        val source = when (art) {
            is WeatherIconArt.Resource -> ContextCompat.getDrawable(context, art.res)?.toBitmap(sizePx, sizePx)
            is WeatherIconArt.Picture -> WeatherIconPacks.bitmap(art, WeatherIconPacks.ICON_PX)
        } ?: ContextCompat.getDrawable(context, R.drawable.rounded_cloud_24)!!.toBitmap(sizePx, sizePx)
        val result = createBitmap(sizePx, sizePx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (art.tintable) paint.colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        Canvas(result).drawBitmap(source, null, Rect(0, 0, sizePx, sizePx), paint)
        return result
    }
}
