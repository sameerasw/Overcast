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
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.remote.core.operations.Utils
import androidx.compose.remote.core.operations.layout.managers.BoxLayout
import androidx.compose.remote.core.operations.layout.modifiers.DimensionModifierOperation
import androidx.compose.remote.creation.CreationDisplayInfo
import androidx.compose.remote.creation.Rc
import androidx.compose.remote.creation.RemoteComposeWriter
import androidx.compose.remote.creation.actions.HostAction
import androidx.compose.remote.creation.modifiers.RecordingModifier
import androidx.compose.remote.creation.modifiers.WidthModifier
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
import androidx.core.graphics.createBitmap
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.color.DynamicThemeColorProviders
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.effects.drawDrop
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
private const val TAP_SLOP_DP = 10f
private const val DRAG_LIMIT_PX = 1e6f
private const val MAX_STAGGER = 0.6f

internal enum class Entrance { RISE, POP, GROW }

private class Scenery(
    val sky: Bitmap,
    val glow: Bitmap?,
    val body: Bitmap?,
    val weather: Bitmap?,
    val bodyX: Float,
    val bodyY: Float,
)

internal class Sprite(val bitmap: Bitmap, val left: Float, val top: Float, val delay: Float, val entrance: Entrance)

private const val REFRESH_ID = 2

private class Pager(val scroll: Float, val tapWidth: Float)

object AnimatedWeatherWidget {
    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 36 && RemoteViews.DrawInstructions.getSupportedVersion() >= MIN_DOCUMENT_VERSION

    fun supports(providerClass: String?): Boolean = AnimatedKind.of(providerClass) != null

    private fun kind(context: Context, appWidgetId: Int): AnimatedKind? =
        AnimatedKind.of(AppWidgetManager.getInstance(context)?.getAppWidgetInfo(appWidgetId)?.provider?.className)

    internal fun isEnabled(context: Context, appWidgetId: Int): Boolean {
        if (!isSupported) return false
        val kind = kind(context, appWidgetId) ?: return false
        val store = WidgetConfigStore(context)
        return store.animate(appWidgetId, kind.defaultAnimate) &&
            (kind == AnimatedKind.PILL || store.background(appWidgetId, kind.defaultBackground) != WidgetBackground.BLUR)
    }

    internal suspend fun publish(context: Context, id: GlanceId): Boolean =
        publish(context, GlanceAppWidgetManager(context).getAppWidgetId(id))

    internal suspend fun publish(context: Context, appWidgetId: Int): Boolean {
        if (Build.VERSION.SDK_INT < 36 || !isEnabled(context, appWidgetId)) return false
        return try {
            WidgetHub.ensureLoaded(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
            val location = WidgetConfigStore(context).location(appWidgetId)
            val weather = WidgetHub.weather.value[location.key] ?: return false
            val manager = AppWidgetManager.getInstance(context)
            val kind = kind(context, appWidgetId) ?: return false
            val sizes = sizes(manager, appWidgetId)
            val click = PendingIntent.getActivity(
                context,
                appWidgetId,
                openAppIntent(context, weather.location),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            var bytes = 0
            val views = sizes.associateWith { size ->
                val dpSize = DpSize(size.width.dp, size.height.dp)
                val scene = animatedScene(context, appWidgetId, kind, weather, dpSize)
                val document = document(context, appWidgetId, weather, dpSize, scene)
                bytes += document.size
                RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(document)).build()).apply {
                    setOnClickPendingIntent(CLICK_ID, click)
                    if (scene.refresh != null) setOnClickPendingIntent(REFRESH_ID, WidgetRedraw.refreshIntent(context, appWidgetId))
                }
            }
            manager.updateAppWidget(appWidgetId, views.values.singleOrNull() ?: RemoteViews(views))
            Log.d(TAG, "Sent animated widget $appWidgetId, ${bytes / 1024} KB, player version ${RemoteViews.DrawInstructions.getSupportedVersion()}")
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

    private fun document(context: Context, appWidgetId: Int, weather: WidgetWeather, size: DpSize, scene: AnimatedScene): ByteArray {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val mode = scene.mode
        val width = (size.width.value * density).roundToInt().coerceAtLeast(1)
        val height = (size.height.value * density).roundToInt().coerceAtLeast(1)
        val rain = weather.effectSpec.layers.filterIsInstance<WeatherEffectLayer.Rain>().firstOrNull().takeIf { scene.effects }
        val dropColor = if (mode.plated) DynamicThemeColorProviders.onSurface.getColor(context).toArgb() else WIDGET_TEXT_ARGB
        val scenery = if (mode == WidgetBackground.AMBIENT) scenery(context, weather, width, height) else null
        val writer = RcPlatformProfiles.WIDGETS_V6.create(CreationDisplayInfo(width, height, metrics.densityDpi), null)
        writer.root {
            writer.startBox(RecordingModifier().fillMaxSize())
            val paged = scene.pages.size > 1
            val fill = RecordingModifier().fillMaxSize()
            writer.startCanvas(if (paged) fill else fill.onClick(HostAction(CLICK_ID)))
            val pager = if (paged) writer.pager(scene.pages.size, size.width.value, height.toFloat(), density) else null
            if (mode == WidgetBackground.MATERIAL) {
                val corner = WIDGET_CORNER.value * density
                writer.rcPaint.setColor(DynamicThemeColorProviders.widgetBackground.getColor(context).toArgb()).commit()
                writer.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner)
            }
            writer.rcPaint.setColor(android.graphics.Color.WHITE).commit()
            scenery?.let { writer.drawScenery(it, width.toFloat(), height.toFloat()) }
            rain?.let { writer.drawRain(it, width.toFloat(), height.toFloat(), density, dropColor, appWidgetId) }
            scene.pages.forEachIndexed { index, sprites -> writer.drawPage(sprites, index, pager, height.toFloat(), density) }
            writer.endCanvas()
            pager?.let { writer.pageTapTarget(it) }
            scene.refresh?.let { writer.tapTarget(it, REFRESH_ID) }
            writer.endBox()
        }
        return writer.encodeToByteArray()
    }

    private fun RemoteComposeWriter.pager(count: Int, widthDp: Float, height: Float, density: Float): Pager {
        val first = reserveFloatVariable()
        val last = reserveFloatVariable()
        val scroll = addTouch(
            0f, first, last, Rc.Touch.STOP_NOTCHES_ABSOLUTE, 0f, 0,
            FloatArray(count) { it * height }, easing(3f, height * 30f, height * 3f),
            Rc.Touch.POSITION_Y, -1f, Rc.FloatExpression.MUL,
        )
        val dragY = dragDistance(Rc.Touch.POSITION_Y)
        val dragX = dragDistance(Rc.Touch.POSITION_X)
        val start = floatExpression(
            scroll, dragY, Rc.FloatExpression.ADD, height, Rc.FloatExpression.DIV,
            0.5f, Rc.FloatExpression.ADD, Rc.FloatExpression.FLOOR,
        )
        buffer.addAnimatedFloat(
            Utils.idFromNan(first),
            start, 1f, Rc.FloatExpression.SUB, height, Rc.FloatExpression.MUL, 0f, Rc.FloatExpression.MAX,
        )
        buffer.addAnimatedFloat(
            Utils.idFromNan(last),
            start, 1f, Rc.FloatExpression.ADD, height, Rc.FloatExpression.MUL, (count - 1) * height, Rc.FloatExpression.MIN,
        )
        val tapWidth = floatExpression(
            widthDp,
            dragX, Rc.FloatExpression.ABS, dragY, Rc.FloatExpression.ABS, Rc.FloatExpression.ADD,
            TAP_SLOP_DP * density, Rc.FloatExpression.DIV, Rc.FloatExpression.FLOOR, 1f, Rc.FloatExpression.MIN,
            widthDp, Rc.FloatExpression.MUL, Rc.FloatExpression.SUB,
        )
        return Pager(scroll, tapWidth)
    }

    private fun RemoteComposeWriter.dragDistance(axis: Float): Float = addTouch(
        0f, -DRAG_LIMIT_PX, DRAG_LIMIT_PX, Rc.Touch.STOP_NOTCHES_ABSOLUTE, 0f, 0,
        floatArrayOf(0f), easing(0.1f, DRAG_LIMIT_PX, DRAG_LIMIT_PX), axis,
    )

    // Android 16 sends a click even when a swipe ends. Only a dp width is laid out again when it changes.
    private fun RemoteComposeWriter.pageTapTarget(pager: Pager) {
        startBox(
            RecordingModifier()
                .then(WidthModifier(DimensionModifierOperation.Type.EXACT_DP, pager.tapWidth))
                .fillMaxHeight()
                .animationSpec(0)
                .onClick(HostAction(CLICK_ID)),
        )
        endBox()
    }

    private fun RemoteComposeWriter.drawPage(sprites: List<Sprite>, index: Int, pager: Pager?, height: Float, density: Float) {
        if (pager == null) {
            sprites.forEach { draw(it, density, progress(it.delay)) }
            return
        }
        val offset = floatExpression(index * height, pager.scroll, Rc.FloatExpression.SUB)
        val shown = floatExpression(
            1f, offset, Rc.FloatExpression.ABS, height, Rc.FloatExpression.DIV, Rc.FloatExpression.SUB,
            0f, Rc.FloatExpression.MAX,
        )
        val steps = sprites.map { it.delay }.distinct().associateWith { delay ->
            val lag = delay.coerceAtMost(MAX_STAGGER)
            val revealed = floatExpression(
                shown, lag, Rc.FloatExpression.SUB, 1f - lag, Rc.FloatExpression.DIV, 0f, Rc.FloatExpression.MAX,
            )
            floatExpression(progress(delay), revealed, Rc.FloatExpression.MIN)
        }
        save()
        translate(0f, offset)
        sprites.forEach { draw(it, density, steps.getValue(it.delay)) }
        restore()
    }

    private fun RemoteComposeWriter.tapTarget(target: TapTarget, id: Int) {
        startBox(RecordingModifier().fillMaxSize().padding(0f, target.top, target.right, 0f), BoxLayout.END, BoxLayout.TOP)
        startBox(RecordingModifier().size(target.size).onClick(HostAction(id)))
        endBox()
        endBox()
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

    private fun RemoteComposeWriter.draw(sprite: Sprite, density: Float, progress: Float) {
        val right = sprite.left + sprite.bitmap.width
        val bottom = sprite.top + sprite.bitmap.height
        save()
        when (sprite.entrance) {
            Entrance.RISE -> translate(0f, floatExpression(1f, progress, Rc.FloatExpression.SUB, 16f * density, Rc.FloatExpression.MUL))
            Entrance.POP -> {
                val zoom = floatExpression(progress, 0.4f, Rc.FloatExpression.MUL, 0.6f, Rc.FloatExpression.ADD)
                scale(zoom, zoom, (sprite.left + right) / 2, (sprite.top + bottom) / 2)
            }
            Entrance.GROW -> scale(1f, progress, (sprite.left + right) / 2, bottom)
        }
        rcPaint.setAlpha(progress).commit()
        drawBitmap(sprite.bitmap, sprite.left, sprite.top, right, bottom, "")
        restore()
    }
}
