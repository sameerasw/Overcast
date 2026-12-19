package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.ui.activities.WeatherActivity
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherIconStyle
import kotlin.math.min

private const val CAPSULE_LENGTH = 1.11f
private const val CAPSULE_WIDTH = 0.73f

class PillWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, PillWidgetReceiver::class.java)) return
        WidgetHub.refresh(context)
        provideContent {
            GlanceTheme {
                PillRoot()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val style = WeatherIconStyle.fromId(SettingsRepository(context).getWeatherIconStyle())
        provideContent {
            GlanceTheme {
                PillContent("11°", style.icon(WeatherIconSlot.PARTLY_CLOUDY_NIGHT), style.tintable, WidgetTheme.SYSTEM)
            }
        }
    }
}

class PillWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PillWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetAlarmScheduler.scheduleNext(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (!hasActiveWidgets(context)) WidgetAlarmScheduler.cancel(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val store = WidgetConfigStore(context)
        appWidgetIds.forEach { store.remove(it) }
    }
}

@Composable
private fun PillRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    val theme = remember(revision) { WidgetConfigStore(context).theme(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    val current = weather ?: return
    val snapshot = current.snapshot
    val temperature = snapshot?.let { WeatherFormat.temperature(it.tempC, current.units.temperature) } ?: "--°"
    val icon = snapshot?.let { current.style.icon(it.condition, it.isDay) } ?: current.style.icon(WeatherIconSlot.CLOUDY)
    PillContent(temperature, icon, current.style.tintable, theme)
}

private class PillColors(val container: ColorProvider, val content: ColorProvider)

@Composable
private fun pillColors(theme: WidgetTheme): PillColors {
    val context = LocalContext.current
    if (theme == WidgetTheme.SYSTEM) {
        return PillColors(GlanceTheme.colors.primaryContainer, GlanceTheme.colors.onPrimaryContainer)
    }
    val scheme = remember(theme) { forcedScheme(context, theme == WidgetTheme.DARK) }
    return PillColors(ColorProvider(scheme.primaryContainer), ColorProvider(scheme.onPrimaryContainer))
}

private fun forcedScheme(context: Context, dark: Boolean): ColorScheme = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    dark -> darkColorScheme()
    else -> lightColorScheme()
}

private fun capsule(sidePx: Int): Bitmap {
    val side = sidePx.coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
    val centre = side / 2f
    val length = side * CAPSULE_LENGTH
    val width = side * CAPSULE_WIDTH
    canvas.rotate(-45f, centre, centre)
    canvas.drawRoundRect(RectF(centre - length / 2, centre - width / 2, centre + length / 2, centre + width / 2), width / 2, width / 2, paint)
    return bitmap
}

@Composable
private fun PillContent(temperature: String, icon: Int, tintable: Boolean, theme: WidgetTheme) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val colors = pillColors(theme)
    val side: Dp = min(size.width.value, size.height.value).dp
    val sidePx = (side.value * density).toInt()
    val tempHeight = side * 0.265f
    val iconSize = side * 0.38f

    val shape = remember(sidePx) { capsule(sidePx) }
    val tempBitmap = remember(temperature, sidePx) {
        WidgetTemperatureRenderer.render(
            context, temperature, (side.value * 0.48f * density).toInt(), (tempHeight.value * density).toInt(),
            WIDGET_TEXT_ARGB, widthAxis = 100, weightAxis = 300, shadow = false,
        )
    }
    val tempWidth = (tempBitmap.width / density).dp
    val tempBitmapHeight = (tempBitmap.height / density).dp

    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(Intent(context, WeatherActivity::class.java))),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = GlanceModifier.size(side)) {
            Image(
                provider = ImageProvider(shape),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(colors.container),
                modifier = GlanceModifier.fillMaxSize(),
            )
            Box(modifier = GlanceModifier.fillMaxSize().padding(start = side * 0.6f - tempWidth / 2, top = side * 0.424f - tempBitmapHeight / 2)) {
                Image(
                    provider = ImageProvider(tempBitmap),
                    contentDescription = temperature,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(colors.content),
                    modifier = GlanceModifier.size(tempWidth, tempBitmapHeight),
                )
            }
            Box(modifier = GlanceModifier.fillMaxSize().padding(start = side * 0.12f, top = side * 0.5f)) {
                Image(
                    provider = ImageProvider(icon),
                    contentDescription = null,
                    colorFilter = if (tintable) ColorFilter.tint(colors.content) else null,
                    modifier = GlanceModifier.size(iconSize),
                )
            }
        }
    }
}
