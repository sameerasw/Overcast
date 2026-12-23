package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.model.WeatherCondition
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import com.sameerasw.overcast.R

class DailyWidget : GlanceAppWidget() {
    // The visible days are worked out from the live width, so widening the widget reveals more of them.
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, DailyWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context)
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                DailyRoot()
            }
        }
    }

    // Android 15+ asks for this when it shows the widget picker.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.PARTLY_CLOUDY, hour = 6.25f)
        val items = sample.days(
            Triple(23.0, 15.0, WeatherCondition.PARTLY_CLOUDY),
            Triple(24.0, 16.0, WeatherCondition.CLEAR),
            Triple(21.0, 14.0, WeatherCondition.CLOUDY),
            Triple(18.0, 12.0, WeatherCondition.RAIN),
            Triple(19.0, 11.0, WeatherCondition.THUNDERSTORM),
            Triple(22.0, 13.0, WeatherCondition.PARTLY_CLOUDY),
            Triple(24.0, 15.0, WeatherCondition.CLEAR),
        )
        provideContent {
            GlanceTheme {
                ForecastWidgetContent(
                    items = items,
                    tintable = sample.style.tintable,
                    emptyText = "",
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                )
            }
        }
    }
}

class DailyWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = DailyWidget()
}

@Composable
private fun DailyRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    val mode = remember(revision) { WidgetConfigStore(context).background(GlanceAppWidgetManager(context).getAppWidgetId(glanceId)) }
    val spacing = remember(revision, mode) { resolveSpacing(context, GlanceAppWidgetManager(context).getAppWidgetId(glanceId), mode) }
    val current = weather ?: return
    val items = remember(current) { dailyItems(context, current) }
    ForecastWidgetContent(items, current.style.tintable, context.getString(R.string.widget_weather_empty), mode, current, spacing)
}
