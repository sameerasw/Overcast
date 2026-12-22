package com.sameerasw.overcast.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ColorFilter
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.unit.ColorProvider
import com.sameerasw.overcast.ui.activities.WeatherActivity
import com.sameerasw.overcast.weather.effects.WeatherEffectSpec

internal val WIDGET_CORNER: Dp = 28.dp

private val BLUR_TINT = DayNightColorProvider(day = Color(0x80FFFFFF), night = Color(0x66000000))

const val WIDGET_SPACING_MAX = 32f


fun defaultWidgetSpacing(mode: WidgetBackground): Float = if (mode == WidgetBackground.NONE) 8f else 14f

internal fun widgetPadding(mode: WidgetBackground): Dp = defaultWidgetSpacing(mode).dp

internal fun resolveSpacing(context: android.content.Context, appWidgetId: Int, mode: WidgetBackground): Dp =
    (WidgetConfigStore(context).spacing(appWidgetId) ?: defaultWidgetSpacing(mode)).dp

@Composable
internal fun widgetTextColor(mode: WidgetBackground): ColorProvider =
    if (mode.plated) GlanceTheme.colors.onSurface else ColorProvider(Color.White)

// Text is baked into bitmaps in white; Material mode tints them at render time so the launcher picks the
// light or dark onSurface itself instead of whatever theme the app process happened to resolve.
internal const val WIDGET_TEXT_ARGB = android.graphics.Color.WHITE

@Composable
internal fun widgetTextTint(mode: WidgetBackground): ColorFilter? =
    if (mode.plated) ColorFilter.tint(GlanceTheme.colors.onSurface) else null

@Composable
internal fun WidgetSurface(
    mode: WidgetBackground,
    weather: WidgetWeather?,
    background: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val ambient = if (mode == WidgetBackground.AMBIENT) {
        remember(weather?.snapshot, weather?.now, weather?.timeOverride, weather?.effectSpec, size) {
            WidgetAmbientRenderer.render(
                weather?.snapshot,
                weather?.now ?: System.currentTimeMillis(),
                weather?.timeOverride,
                weather?.effectSpec ?: WeatherEffectSpec.None,
                (size.width.value * density).toInt(),
                (size.height.value * density).toInt(),
                WIDGET_CORNER.value * density,
                density,
            )
        }
    } else {
        null
    }
    val plate = when (mode) {
        WidgetBackground.MATERIAL -> background.background(GlanceTheme.colors.widgetBackground).cornerRadius(WIDGET_CORNER)
        // One UI looks for the background id and a see-through colour, then blurs the wallpaper underneath.
        WidgetBackground.BLUR -> background.appWidgetBackground().background(BLUR_TINT).cornerRadius(WIDGET_CORNER)
        else -> background
    }
    Box(modifier = plate.fillMaxSize().clickable(actionStartActivity(Intent(context, WeatherActivity::class.java)))) {
        if (ambient != null) {
            Image(
                provider = ImageProvider(ambient),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        content()
    }
}

internal fun GlanceId.isHostedBy(context: Context, receiver: Class<*>): Boolean = runCatching {
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(this)
    AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className == receiver.name
}.getOrDefault(false)
