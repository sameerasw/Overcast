package com.sameerasw.overcast.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceModifier
import androidx.glance.ColorFilter
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.unit.ColorProvider
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.activities.MainActivity
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.icons.WeatherIconPacks
import kotlin.math.roundToInt

internal val WIDGET_CORNER: Dp = 28.dp

// Glance draws snap scrolling with Remote Compose, which skips day/night backgrounds and keeps vector icons at their own size.
internal val LocalSnapScroll = staticCompositionLocalOf { false }

internal val LocalLifted = staticCompositionLocalOf { false }

// Set where text sits on the light sky of the app's full light mode, and needs to be dark.
internal val LocalLightSky = staticCompositionLocalOf { false }

internal val LocalAmbient = staticCompositionLocalOf<Bitmap?> { null }

// Glance's Single preview uses the minimum resize bounds, even for a 4x2 picker tile.
// Render common picker sizes with the same layout as the exact-size live widget.
internal val squarePreview = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(170.dp, 170.dp)))
internal val widePreview = SizeMode.Responsive(
    setOf(DpSize(250.dp, 110.dp), DpSize(320.dp, 140.dp), DpSize(360.dp, 170.dp)),
)

const val WIDGET_SPACING_MAX = 32f

private const val TEXT_DENSITY = 0.9f
private const val MIN_SIZE_SCALE = 0.82f
private const val MAX_FONT_SCALE = 1.1f

fun defaultWidgetSpacing(mode: WidgetBackground): Float = if (mode == WidgetBackground.NONE) 10f else 18f

internal fun DpSize.textScale(reference: DpSize): Float =
    minOf(width / reference.width, height / reference.height).coerceIn(MIN_SIZE_SCALE, 1f) * TEXT_DENSITY

internal val Context.widgetFontScale: Float
    get() = resources.configuration.fontScale.coerceAtMost(MAX_FONT_SCALE)

// Keep enough room for content when a saved spacing is reused after a resize.
internal fun DpSize.fitSpacing(requested: Dp): Dp =
    minOf(requested, width / 4, height / 5).coerceAtLeast(0.dp)

internal fun sidePadding(padding: Dp): Dp = padding * 1.25f

internal fun widgetPadding(mode: WidgetBackground): Dp = defaultWidgetSpacing(mode).dp

internal fun resolveSpacing(context: android.content.Context, appWidgetId: Int, mode: WidgetBackground): Dp =
    (WidgetConfigStore(context).spacing(appWidgetId) ?: defaultWidgetSpacing(mode)).dp

@Composable
internal fun widgetTextColor(mode: WidgetBackground): ColorProvider =
    if (mode.plated) GlanceTheme.colors.onSurface else ColorProvider(if (LocalLightSky.current) Color(BADGE_INK) else Color.White)

// Text is baked into bitmaps in white; Material mode tints them at render time so the launcher picks the
// light or dark onSurface itself instead of whatever theme the app process happened to resolve.
internal const val WIDGET_TEXT_ARGB = android.graphics.Color.WHITE
internal const val WIDGET_MUTED_ALPHA = 230

@Composable
internal fun widgetTextTint(mode: WidgetBackground): ColorFilter? =
    if (mode.plated || LocalLightSky.current) ColorFilter.tint(widgetTextColor(mode)) else null

internal const val EXTRA_WIDGET_LOCATION = "com.sameerasw.overcast.extra.WIDGET_LOCATION"

internal fun openAppIntent(context: Context, location: WidgetLocation?): Intent =
    Intent(context, MainActivity::class.java).apply {
        if (location != null && location != WidgetLocation.App) putExtra(EXTRA_WIDGET_LOCATION, location.key)
    }

@Composable
internal fun rememberWidgetWeather(): WidgetWeather? {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    val location = remember(revision) { widgetLocation(context, glanceId) }
    val current = weather[location.key]
    val showsScene = remember(revision) { showsScene(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    return remember(current, showsScene) { if (showsScene) current else current?.withScene(null) }
}

@Composable
internal fun WidgetSurface(
    mode: WidgetBackground,
    weather: WidgetWeather?,
    opensApp: Boolean = true,
    liftsContent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val ambient = if (mode == WidgetBackground.AMBIENT) {
        remember(weather?.snapshot, weather?.now, weather?.timeOverride, weather?.effectSpec, weather?.scene, weather?.light, size) {
            WidgetAmbientRenderer.render(
                weather?.snapshot,
                weather?.now ?: System.currentTimeMillis(),
                weather?.timeOverride,
                weather?.effectSpec ?: WeatherEffectSpec.None,
                (size.width.value * density).toInt(),
                (size.height.value * density).toInt(),
                WIDGET_CORNER.value * density,
                density,
                scene = weather?.solidScene(context),
                light = weather?.light == true,
            )
        }
    } else {
        null
    }
    val scene = weather?.scene?.takeIf { mode == WidgetBackground.MATERIAL }
    val silhouette = remember(scene, size, density) {
        scene?.let {
            WidgetAmbientRenderer.silhouette(
                it.solid(context), (size.width.value * density).toInt(), (size.height.value * density).toInt(), WIDGET_CORNER.value * density,
            )
        }
    }
    val sharesPlate = LocalPaged.current && mode.plated
    val plate = when (mode) {
        WidgetBackground.MATERIAL -> if (sharesPlate) {
            GlanceModifier
        } else {
            val color = GlanceTheme.colors.widgetBackground
            GlanceModifier.cornerRadius(WIDGET_CORNER).background(if (LocalSnapScroll.current) ColorProvider(color.getColor(context)) else color)
        }
        WidgetBackground.AMBIENT -> GlanceModifier.cornerRadius(WIDGET_CORNER)
        else -> GlanceModifier
    }
    val surface = plate.fillMaxSize()
    Box(modifier = if (opensApp) surface.clickable(actionStartActivity(openAppIntent(context, weather?.location))) else surface) {
        if (mode == WidgetBackground.BLUR && !sharesPlate) {
            // One UI Home reads the drawable tint on android.R.id.background.
            // Keep it separate from the clickable content and remove it with the blur style.
            AndroidRemoteViews(
                remoteViews = RemoteViews(context.packageName, R.layout.widget_blur_surface),
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        if (ambient != null) {
            Image(
                provider = ImageProvider(ambient),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        if (silhouette != null) {
            Image(
                provider = ImageProvider(silhouette),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        CompositionLocalProvider(LocalAmbient provides ambient, LocalLightSky provides (weather?.hasLightSky(mode) == true)) {
            LiftedContent(liftsContent && weather.hasScene(mode)) { NamedContent(mode, content) }
        }
    }
}

@Composable
internal fun LiftedContent(lifted: Boolean, content: @Composable () -> Unit) {
    if (!lifted) {
        content()
        return
    }
    val size = LocalSize.current
    val height = liftedHeight(size.height)
    CompositionLocalProvider(LocalSize provides DpSize(size.width, height), LocalLifted provides true) {
        Box(modifier = GlanceModifier.fillMaxWidth().height(height)) { content() }
    }
}

@Composable
internal fun contentAlignment(): Alignment.Vertical = if (LocalLifted.current) Alignment.Top else Alignment.CenterVertically

internal fun GlanceId.isHostedBy(context: Context, receiver: Class<*>): Boolean = runCatching {
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(this)
    AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className == receiver.name
}.getOrDefault(false)

// Sizes are rounded up so that near-identical slots share one bitmap in the RemoteViews.
@Composable
internal fun WeatherIconArt.imageProvider(size: Dp): ImageProvider = when (this) {
    is WeatherIconArt.Resource -> {
        val context = LocalContext.current
        val px = (size.value * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
        val bitmap = if (LocalSnapScroll.current) remember(res, px) { ContextCompat.getDrawable(context, res)?.toBitmap(px, px) } else null
        if (bitmap != null) ImageProvider(bitmap) else ImageProvider(res)
    }
    is WeatherIconArt.Picture -> {
        val px = size.value * LocalContext.current.resources.displayMetrics.density
        val bucket = ICON_BUCKETS_PX.firstOrNull { it >= px } ?: ICON_BUCKETS_PX.last()
        remember(this, bucket) { WeatherIconPacks.bitmap(this, bucket) }?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.rounded_cloud_24)
    }
}

private val ICON_BUCKETS_PX = listOf(64, 96, 128, 192, WeatherIconPacks.ICON_PX)
