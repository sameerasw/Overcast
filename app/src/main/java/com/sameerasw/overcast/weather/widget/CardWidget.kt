package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.localizedConditionText
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.ui.theme.SystemFontState
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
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
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherIconSlot
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import com.sameerasw.overcast.weather.WeatherRepository
import androidx.core.graphics.ColorUtils

internal const val HOURLY_MIN_HEIGHT_DP = 120f
internal val SIDE_ART_MIN_WIDTH = 210.dp
private const val HOUR_MIN_WIDTH_DP = 50f
private const val MAX_HOURS = 8
internal val CARD_REFERENCE_SIZE = DpSize(360.dp, 210.dp)

val CARD_DEFAULT_BACKGROUND = WidgetBackground.MATERIAL

class CardWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = widePreview

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, CardWidgetReceiver::class.java)) return
        WidgetHub.ensureLoaded(context, id)
        if (AnimatedWeatherWidget.publish(context, id)) return
        provideContent {
            GlanceTheme {
                WeatherWidgetUpdater.ConfirmResize()
                CardRoot()
            }
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = WidgetSample(context, WeatherCondition.PARTLY_CLOUDY, hour = 18.15f, tempC = 26.0)
        provideContent {
            GlanceTheme {
                CardContent(
                    data = CardData(
                        location = context.getString(R.string.widget_preview_city),
                        temperature = sample.temperature,
                        highLow = context.getString(R.string.weather_high_low, sample.temperature(28.0), sample.temperature(19.0)),
                        condition = context.getString(R.string.condition_partly_cloudy),
                        icon = sample.icon,
                        hours = sample.hours(
                            26.0 to WeatherCondition.PARTLY_CLOUDY,
                            25.0 to WeatherCondition.CLEAR,
                            23.0 to WeatherCondition.CLEAR,
                            22.0 to WeatherCondition.PARTLY_CLOUDY,
                            21.0 to WeatherCondition.CLOUDY,
                            20.0 to WeatherCondition.RAIN,
                            20.0 to WeatherCondition.RAIN,
                        ),
                    ),
                    mode = WidgetBackground.AMBIENT,
                    weather = sample.weather,
                    spacing = widgetPadding(WidgetBackground.AMBIENT),
                )
            }
        }
    }
}

class CardWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = CardWidget()
}

class RefreshWeatherCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        refreshWidgetWeather(context, widgetLocation(context, glanceId))
    }
}

internal suspend fun refreshWidgetWeather(context: Context, location: WidgetLocation) {
    if (!WidgetPlaces.followsApp(context, location)) {
        WeatherWidgetUpdater.refreshPlaces(context.applicationContext, 0L, listOf(location))
        return
    }
    WeatherRepository.refresh(context, force = true)
    WeatherWidgetUpdater.updateAll(context)
}

internal class CardData(
    val location: String,
    val temperature: String,
    val highLow: String,
    val condition: String,
    val icon: WeatherIconArt,
    val hours: List<ForecastItem>,
)

internal fun cardData(context: Context, weather: WidgetWeather): CardData {
    val snapshot = weather.snapshot
    return CardData(
        location = snapshot?.locationName?.takeIf { it.isNotBlank() }?.let { name ->
            listOf(DemoMode.name(name), DemoMode.region(snapshot.region)).filter { it.isNotBlank() }.joinToString(", ")
        } ?: context.getString(R.string.widget_weather_empty),
        temperature = snapshot?.let { WeatherFormat.temperature(it.tempC, weather.units.temperature) } ?: "--°",
        highLow = snapshot?.let {
            context.getString(
                R.string.weather_high_low,
                WeatherFormat.temperature(it.todayHighC(weather.now), weather.units.temperature),
                WeatherFormat.temperature(it.todayLowC(weather.now), weather.units.temperature),
            )
        }.orEmpty(),
        condition = snapshot?.let { localizedConditionText(context, it) }.orEmpty(),
        icon = snapshot?.let { weather.style.art(it.condition, it.isDay) } ?: weather.style.art(WeatherIconSlot.CLOUDY),
        hours = hourlyItems(context, weather).take(MAX_HOURS),
    )
}

@Composable
private fun CardRoot() {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val revision by WidgetHub.revision.collectAsState()
    val appWidgetId = remember(glanceId) { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }
    val mode = remember(revision) { WidgetConfigStore(context).background(appWidgetId, CARD_DEFAULT_BACKGROUND) }
    val spacing = remember(revision, mode) { resolveSpacing(context, appWidgetId, mode) }
    val demo = DemoMode.enabled
    WidgetPages(mode) { weather ->
        val data = remember(weather, demo) { cardData(context, weather) }
        CardContent(data, mode, weather, spacing)
    }
}

@Composable
internal fun mutedTint(mode: WidgetBackground): ColorFilter? =
    if (mode.plated) ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant) else widgetTextTint(mode)

@Composable
internal fun BitmapImage(bitmap: Bitmap, description: String?, tint: ColorFilter?, density: Float, modifier: GlanceModifier = GlanceModifier) {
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
) {
    WidgetSurface(mode, weather) {
        val size = LocalSize.current
        val padding = size.fitSpacing(spacing)
        CardColumn(
            data, mode, size, padding, sidePadding(padding), size.textScale(CARD_REFERENCE_SIZE), GlanceModifier.fillMaxSize(),
            showRefresh = !LocalPaged.current,
        )
    }
}

// The details widget shows this column beside its panel, without the refresh button and current condition.
@Composable
internal fun CardColumn(
    data: CardData,
    mode: WidgetBackground,
    area: DpSize,
    padding: Dp,
    side: Dp,
    textScale: Float,
    modifier: GlanceModifier,
    showCondition: Boolean = true,
    hourCount: Int? = null,
    showRefresh: Boolean = showCondition,
    artMinWidth: Dp = SIDE_ART_MIN_WIDTH,
) {
    val context = LocalContext.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val fontScale = context.widgetFontScale
    val shadow = mode == WidgetBackground.NONE
    val textArgb = WIDGET_TEXT_ARGB
    val mutedArgb = ColorUtils.setAlphaComponent(textArgb, WIDGET_MUTED_ALPHA)
    val textTint = widgetTextTint(mode)
    val muted = mutedTint(mode)
    val textColor = widgetTextColor(mode)

    val innerWidth = area.width - side * 2
    val innerHeight = area.height - padding * 2
    val showHourly = innerHeight.value >= HOURLY_MIN_HEIGHT_DP && data.hours.isNotEmpty()
    val showSideArt = showCondition && innerWidth >= artMinWidth
    val headerHeight = (innerHeight * 0.15f).coerceIn(18.dp, 28.dp)
    val hourlyHeight = if (showHourly) (innerHeight * 0.38f).coerceIn(44.dp, 100.dp) else 0.dp
    val gap = (innerHeight * 0.03f).coerceIn(2.dp, 8.dp)
    val hourlyGap = if (showHourly) gap + 6.dp else 0.dp
    val midHeight = (innerHeight - headerHeight - hourlyHeight - gap - hourlyGap).coerceAtLeast(24.dp)

    val locationSp = ((headerHeight.value * 0.66f) * textScale).coerceIn(11f, 16f)
    val locationWidth = if (showRefresh) innerWidth - headerHeight - 8.dp else innerWidth
    val locationBitmap = remember(data.location, locationSp, locationWidth, textArgb, mutedArgb, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(
            context, data.location, locationSp * density * fontScale,
            (locationWidth.value * density).toInt(), mutedArgb, shadow = shadow,
        )
    }

    val tempHeight = (midHeight * (if (data.highLow.isNotEmpty()) 0.64f else 0.9f) * textScale).coerceAtLeast(20.dp)
    val tempMaxWidth = (innerWidth * if (showSideArt) 0.52f else 0.9f)
    val tempBitmap = remember(data.temperature, tempMaxWidth, tempHeight, textArgb, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(
            context, data.temperature, (tempMaxWidth.value * density).toInt(), (tempHeight.value * density).toInt(),
            textArgb, widthAxis = 100, weightAxis = 400, shadow = shadow, balanceDegree = false,
        )
    }
    val subSp = (midHeight.value * 0.2f * textScale).coerceIn(10f, 14f)
    val highLowBitmap = remember(data.highLow, subSp, tempMaxWidth, mutedArgb, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(context, data.highLow, subSp * density * fontScale, (tempMaxWidth.value * density).toInt(), mutedArgb, shadow = shadow)
    }
    val conditionBitmap = remember(data.condition, subSp, innerWidth, mutedArgb, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.renderText(
            context, data.condition.ifEmpty { " " }, subSp * density * fontScale,
            ((innerWidth * 0.4f).value * density).toInt(), mutedArgb, shadow = shadow,
        )
    }
    val artSize = ((midHeight - (subSp + 6).dp) * textScale).coerceIn(24.dp, 64.dp)

    Column(
        modifier = modifier.padding(vertical = padding),
        horizontalAlignment = Alignment.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().height(headerHeight).padding(horizontal = side),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BitmapImage(locationBitmap, data.location, muted, density)
            if (showRefresh) {
                Spacer(GlanceModifier.defaultWeight())
                Image(
                    provider = ImageProvider(R.drawable.rounded_refresh_24),
                    contentDescription = context.getString(R.string.widget_refresh),
                    colorFilter = if (mode.plated) ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant) else ColorFilter.tint(widgetTextColor(mode)),
                    modifier = GlanceModifier.size(headerHeight).padding(2.dp).clickable(actionRunCallback<RefreshWeatherCallback>()),
                )
            }
        }
        Spacer(GlanceModifier.height(gap))
        Row(
            modifier = GlanceModifier.fillMaxWidth().height(midHeight).padding(horizontal = side),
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
                        provider = data.icon.imageProvider(artSize),
                        contentDescription = data.condition,
                        colorFilter = if (data.icon.tintable) ColorFilter.tint(textColor) else null,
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
                mode = mode,
                width = innerWidth,
                height = hourlyHeight,
                side = side,
                shadow = shadow,
                textScale = textScale,
                count = hourCount ?: (innerWidth.value / HOUR_MIN_WIDTH_DP).toInt(),
            )
        }
    }
}

@Composable
private fun HourlyStrip(
    items: List<ForecastItem>,
    mode: WidgetBackground,
    width: Dp,
    height: Dp,
    side: Dp,
    shadow: Boolean,
    textScale: Float,
    count: Int,
) {
    val context = LocalContext.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val fontScale = context.widgetFontScale
    val textArgb = WIDGET_TEXT_ARGB
    val mutedArgb = ColorUtils.setAlphaComponent(textArgb, WIDGET_MUTED_ALPHA)
    val textTint = widgetTextTint(mode)
    val muted = mutedTint(mode)
    val textColor = widgetTextColor(mode)

    val shown = count.coerceIn(1, items.size)
    val fittedWidth = width / shown
    val tempHeight = (height * 0.22f * textScale).coerceIn(9.dp, 16.dp)
    val iconSize = (height * 0.34f * textScale).coerceIn(14.dp, 30.dp)
    val labelSp = (height.value * 0.2f * textScale).coerceIn(9f, 12f)
    val tempWidthPx = (fittedWidth.value * 0.9f * density).toInt()
    val labelWidthPx = (fittedWidth.value * density).toInt()

    val bitmaps = items.take(shown).map { item ->
        val tempBitmap = remember(item.primary, tempWidthPx, tempHeight, textArgb, shadow, SystemFontState.enabled) {
            WidgetTemperatureRenderer.render(
                context, item.primary, tempWidthPx, (tempHeight.value * density).toInt(),
                textArgb, widthAxis = 100, weightAxis = 400, shadow = shadow,
            )
        }
        val labelBitmap = remember(item.label, labelSp, labelWidthPx, mutedArgb, shadow, SystemFontState.enabled) {
            WidgetTemperatureRenderer.renderText(context, item.label, labelSp * density * fontScale, labelWidthPx, mutedArgb, shadow = shadow)
        }
        tempBitmap to labelBitmap
    }
    val content = (bitmaps.maxOf { maxOf(it.first.width, it.second.width) } / density).dp.coerceAtLeast(iconSize)
    val bleed = if (shown > 1) (((width - content) / (shown - 1) - content) / 2).coerceIn(0.dp, side) else 0.dp

    Row(
        modifier = GlanceModifier.fillMaxWidth().height(height).padding(horizontal = side - bleed),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(shown).forEachIndexed { index, item ->
            val (tempBitmap, labelBitmap) = bitmaps[index]
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BitmapImage(tempBitmap, item.primary, textTint, density)
                Spacer(GlanceModifier.height(4.dp))
                Image(
                    provider = item.icon.imageProvider(iconSize),
                    contentDescription = null,
                    colorFilter = if (item.icon.tintable) ColorFilter.tint(textColor) else null,
                    modifier = GlanceModifier.size(iconSize),
                )
                Spacer(GlanceModifier.height(4.dp))
                BitmapImage(labelBitmap, item.label, muted, density)
            }
        }
    }
}
