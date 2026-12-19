package com.sameerasw.overcast.weather.widget

import android.content.Context
import android.graphics.Bitmap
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
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.WeatherIconStyle
import com.sameerasw.overcast.weather.WeatherRepository
import androidx.core.graphics.ColorUtils

private const val HOURLY_MIN_HEIGHT_DP = 110f
private const val SIDE_ART_MIN_WIDTH_DP = 210f
private const val HOUR_MIN_WIDTH_DP = 46f
private const val MAX_HOURS = 8

val CARD_DEFAULT_BACKGROUND = WidgetBackground.MATERIAL

class CardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, CardWidgetReceiver::class.java)) return
        WidgetHub.refresh(context)
        provideContent {
            GlanceTheme {
                CardRoot()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val style = WeatherIconStyle.fromId(SettingsRepository(context).getWeatherIconStyle())
        val hours = listOf("11 AM" to "32°", "12 PM" to "32°", "1 PM" to "31°", "2 PM" to "31°", "3 PM" to "31°", "4 PM" to "31°")
            .map { ForecastItem(it.first, style.icon(WeatherIconSlot.PARTLY_CLOUDY_DAY), it.second) }
        provideContent {
            GlanceTheme {
                CardContent(
                    data = CardData(
                        location = "New York, NY",
                        temperature = "32°",
                        highLow = context.getString(R.string.weather_high_low, "32°", "26°"),
                        condition = "Mostly cloudy",
                        icon = style.icon(WeatherIconSlot.PARTLY_CLOUDY_DAY),
                        tintable = style.tintable,
                        hours = hours,
                    ),
                    mode = CARD_DEFAULT_BACKGROUND,
                    weather = null,
                    spacing = defaultWidgetSpacing(CARD_DEFAULT_BACKGROUND).dp,
                )
            }
        }
    }
}

class CardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CardWidget()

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

class RefreshWeatherCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WeatherRepository.refresh(context, force = true)
        WeatherWidgetUpdater.updateAll(context)
    }
}

private class CardData(
    val location: String,
    val temperature: String,
    val highLow: String,
    val condition: String,
    val icon: Int,
    val tintable: Boolean,
    val hours: List<ForecastItem>,
)

@Composable
private fun CardRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    val appWidgetId = remember(glanceId) { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
    val mode = remember(revision) { WidgetConfigStore(context).background(appWidgetId, CARD_DEFAULT_BACKGROUND) }
    val spacing = remember(revision, mode) { resolveSpacing(context, appWidgetId, mode) }
    val current = weather ?: return
    val snapshot = current.snapshot
    val data = remember(current) {
        CardData(
            location = snapshot?.locationName?.takeIf { it.isNotBlank() }?.let { name ->
                listOf(name, snapshot.region).filter { it.isNotBlank() }.joinToString(", ")
            } ?: context.getString(R.string.widget_weather_empty),
            temperature = snapshot?.let { WeatherFormat.temperature(it.tempC, current.units.temperature) } ?: "--°",
            highLow = snapshot?.let {
                context.getString(
                    R.string.weather_high_low,
                    WeatherFormat.temperature(it.todayHighC(current.now), current.units.temperature),
                    WeatherFormat.temperature(it.todayLowC(current.now), current.units.temperature),
                )
            }.orEmpty(),
            condition = snapshot?.conditionText.orEmpty(),
            icon = snapshot?.let { current.style.icon(it.condition, it.isDay) } ?: current.style.icon(WeatherIconSlot.CLOUDY),
            tintable = current.style.tintable,
            hours = hourlyItems(context, current).take(MAX_HOURS),
        )
    }
    CardContent(data, mode, current, spacing)
}

@Composable
private fun mutedTint(mode: WidgetBackground): ColorFilter? =
    if (mode == WidgetBackground.MATERIAL) ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant) else null

@Composable
private fun BitmapImage(bitmap: Bitmap, description: String?, tint: ColorFilter?, density: Float, modifier: GlanceModifier = GlanceModifier) {
    Image(
        provider = ImageProvider(bitmap),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        colorFilter = tint,
        modifier = modifier.size((bitmap.width / density).dp, (bitmap.height / density).dp),
    )
}

@Composable
private fun CardContent(
    data: CardData,
    mode: WidgetBackground,
    weather: WidgetWeather?,
    spacing: Dp,
    background: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val fontScale = resources.configuration.fontScale
    val shadow = mode == WidgetBackground.NONE
    val textArgb = WIDGET_TEXT_ARGB
    val mutedArgb = ColorUtils.setAlphaComponent(textArgb, 190)
    val textTint = widgetTextTint(mode)
    val muted = mutedTint(mode)
    val textColor = widgetTextColor(mode)

    val padding = spacing
    val innerWidth = size.width - padding * 2
    val innerHeight = size.height - padding * 2
    val showHourly = size.height.value >= HOURLY_MIN_HEIGHT_DP && data.hours.isNotEmpty()
    val showSideArt = size.width.value >= SIDE_ART_MIN_WIDTH_DP
    val headerHeight = (innerHeight * 0.15f).coerceIn(18.dp, 28.dp)
    val hourlyHeight = if (showHourly) (innerHeight * 0.38f).coerceIn(44.dp, 100.dp) else 0.dp
    val gap = (innerHeight * 0.03f).coerceIn(2.dp, 8.dp)
    val hourlyGap = if (showHourly) gap + 6.dp else 0.dp
    val midHeight = (innerHeight - headerHeight - hourlyHeight - gap - hourlyGap).coerceAtLeast(24.dp)

    val locationSp = (headerHeight.value * 0.66f).coerceIn(12f, 18f)
    val locationBitmap = remember(data.location, locationSp, innerWidth, textArgb, mutedArgb, shadow) {
        WidgetTemperatureRenderer.renderText(
            context, data.location, locationSp * density * fontScale,
            ((innerWidth - headerHeight - 8.dp).value * density).toInt(), mutedArgb, shadow = shadow,
        )
    }

    val tempHeight = (midHeight * if (data.highLow.isNotEmpty()) 0.64f else 0.9f).coerceAtLeast(20.dp)
    val tempMaxWidth = (innerWidth * if (showSideArt) 0.52f else 0.9f)
    val tempBitmap = remember(data.temperature, tempMaxWidth, tempHeight, textArgb, shadow) {
        WidgetTemperatureRenderer.render(
            context, data.temperature, (tempMaxWidth.value * density).toInt(), (tempHeight.value * density).toInt(),
            textArgb, widthAxis = 100, weightAxis = 400, shadow = shadow,
        )
    }
    val subSp = (midHeight.value * 0.2f).coerceIn(11f, 15f)
    val highLowBitmap = remember(data.highLow, subSp, tempMaxWidth, mutedArgb, shadow) {
        WidgetTemperatureRenderer.renderText(context, data.highLow, subSp * density * fontScale, (tempMaxWidth.value * density).toInt(), mutedArgb, shadow = shadow)
    }
    val conditionBitmap = remember(data.condition, subSp, innerWidth, mutedArgb, shadow) {
        WidgetTemperatureRenderer.renderText(
            context, data.condition.ifEmpty { " " }, subSp * density * fontScale,
            ((innerWidth * 0.4f).value * density).toInt(), mutedArgb, shadow = shadow,
        )
    }
    val artSize = (midHeight - (subSp + 6).dp).coerceIn(28.dp, 76.dp)

    WidgetSurface(mode, weather, background) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(padding),
            horizontalAlignment = Alignment.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(headerHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BitmapImage(locationBitmap, data.location, muted, density)
                Spacer(GlanceModifier.defaultWeight())
                Image(
                    provider = ImageProvider(R.drawable.rounded_refresh_24),
                    contentDescription = context.getString(R.string.widget_refresh),
                    colorFilter = if (mode == WidgetBackground.MATERIAL) ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant) else ColorFilter.tint(widgetTextColor(mode)),
                    modifier = GlanceModifier.size(headerHeight).padding(2.dp).clickable(actionRunCallback<RefreshWeatherCallback>()),
                )
            }
            Spacer(GlanceModifier.height(gap))
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(midHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.Start) {
                    BitmapImage(tempBitmap, data.temperature, textTint, density)
                    if (data.highLow.isNotEmpty()) {
                        Spacer(GlanceModifier.height(2.dp))
                        BitmapImage(highLowBitmap, data.highLow, muted, density)
                    }
                }
                if (showSideArt) {
                    Spacer(GlanceModifier.defaultWeight())
                    Column(verticalAlignment = Alignment.CenterVertically, horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(
                            provider = ImageProvider(data.icon),
                            contentDescription = data.condition,
                            colorFilter = if (data.tintable) ColorFilter.tint(textColor) else null,
                            modifier = GlanceModifier.size(artSize),
                        )
                        if (data.condition.isNotEmpty()) {
                            Spacer(GlanceModifier.height(2.dp))
                            BitmapImage(conditionBitmap, data.condition, muted, density)
                        }
                    }
                }
            }
            if (showHourly) {
                Spacer(GlanceModifier.height(hourlyGap))
                HourlyStrip(
                    items = data.hours,
                    tintable = data.tintable,
                    mode = mode,
                    width = innerWidth,
                    height = hourlyHeight,
                    shadow = shadow,
                )
            }
        }
    }
}

@Composable
private fun HourlyStrip(
    items: List<ForecastItem>,
    tintable: Boolean,
    mode: WidgetBackground,
    width: Dp,
    height: Dp,
    shadow: Boolean,
) {
    val context = LocalContext.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val fontScale = resources.configuration.fontScale
    val textArgb = WIDGET_TEXT_ARGB
    val mutedArgb = ColorUtils.setAlphaComponent(textArgb, 190)
    val textTint = widgetTextTint(mode)
    val muted = mutedTint(mode)
    val textColor = widgetTextColor(mode)

    val count = (width.value / HOUR_MIN_WIDTH_DP).toInt().coerceIn(1, items.size)
    val itemWidth = width / count
    val tempHeight = (height * 0.22f).coerceIn(10.dp, 18.dp)
    val iconSize = (height * 0.34f).coerceIn(16.dp, 34.dp)
    val labelSp = (height.value * 0.2f).coerceIn(9f, 13f)
    val tempWidthPx = (itemWidth.value * 0.9f * density).toInt()
    val labelWidthPx = (itemWidth.value * density).toInt()

    Row(
        modifier = GlanceModifier.fillMaxWidth().height(height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(count).forEach { item ->
            val tempBitmap = remember(item.primary, tempWidthPx, tempHeight, textArgb, shadow) {
                WidgetTemperatureRenderer.render(
                    context, item.primary, tempWidthPx, (tempHeight.value * density).toInt(),
                    textArgb, widthAxis = 100, weightAxis = 400, shadow = shadow,
                )
            }
            val labelBitmap = remember(item.label, labelSp, labelWidthPx, mutedArgb, shadow) {
                WidgetTemperatureRenderer.renderText(context, item.label, labelSp * density * fontScale, labelWidthPx, mutedArgb, shadow = shadow)
            }
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BitmapImage(tempBitmap, item.primary, textTint, density)
                Spacer(GlanceModifier.height(2.dp))
                Image(
                    provider = ImageProvider(item.icon),
                    contentDescription = null,
                    colorFilter = if (tintable) ColorFilter.tint(textColor) else null,
                    modifier = GlanceModifier.size(iconSize),
                )
                Spacer(GlanceModifier.height(2.dp))
                BitmapImage(labelBitmap, item.label, muted, density)
            }
        }
    }
}
