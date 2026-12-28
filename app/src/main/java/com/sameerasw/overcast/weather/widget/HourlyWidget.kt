package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.ui.theme.SystemFontState
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import com.sameerasw.overcast.R

class HourlyWidget : GlanceAppWidget() {
    // The visible hours are worked out from the live width, so widening the widget reveals more of them.
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, HourlyWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                HourlyRoot()
            }
        }
    }

    // Android 15+ asks for this when it shows the widget picker.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.CLEAR, hour = 14.65f, tempC = 23.0)
        val items = sample.hours(
            23.0 to WeatherCondition.CLEAR,
            24.0 to WeatherCondition.CLEAR,
            23.0 to WeatherCondition.PARTLY_CLOUDY,
            22.0 to WeatherCondition.CLOUDY,
            20.0 to WeatherCondition.RAIN,
            19.0 to WeatherCondition.PARTLY_CLOUDY,
            18.0 to WeatherCondition.CLEAR,
        )
        provideContent {
            GlanceTheme {
                ForecastWidgetContent(
                    items = items,
                    emptyText = "",
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                    liftsContent = true,
                )
            }
        }
    }
}

class HourlyWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = HourlyWidget()
}

@Composable
private fun HourlyRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather = rememberWidgetWeather()
    val revision by WidgetHub.revision.collectAsState()
    val mode = remember(revision) { WidgetConfigStore(context).background(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    val spacing = remember(revision, mode) { resolveSpacing(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId), mode) }
    val current = weather ?: return
    val items = remember(current) { hourlyItems(context, current) }
    ForecastWidgetContent(items, context.getString(R.string.widget_weather_empty), mode, current, spacing, liftsContent = true)
}

@Composable
internal fun ForecastWidgetContent(
    items: List<ForecastItem>,
    emptyText: String,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    spacing: Dp = widgetPadding(mode),
    liftsContent: Boolean = false,
) {
    WidgetSurface(mode, weather, liftsContent = liftsContent) { ForecastBody(items, emptyText, mode, spacing) }
}

@Composable
internal fun ForecastBody(items: List<ForecastItem>, emptyText: String, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val padding = size.fitSpacing(spacing)
    val shadow = mode == WidgetBackground.NONE

    if (items.isEmpty()) {
        val textArgb = WIDGET_TEXT_ARGB
        val textSize = 14f * size.textScale(DpSize(250.dp, 110.dp)) * context.widgetFontScale
        val message = remember(emptyText, textSize, textArgb, shadow, SystemFontState.enabled) {
            WidgetTemperatureRenderer.renderText(
                context, emptyText.ifEmpty { " " }, textSize * density,
                (size.width.value * density).toInt(), textArgb, shadow = shadow,
            )
        }
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(provider = ImageProvider(message), contentDescription = emptyText, colorFilter = widgetTextTint(mode))
        }
    } else {
        ForecastRow(
            items = items,
            mode = mode,
            width = size.width - padding * 2,
            height = size.height - padding * 2,
            gap = padding * 0.35f,
            modifier = GlanceModifier.fillMaxSize().padding(padding),
        )
    }
}
