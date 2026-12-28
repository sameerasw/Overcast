package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.ui.theme.SystemFontState
import com.sameerasw.overcast.weather.WeatherTime
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.icons.WeatherIconArt
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val MIN_ITEM_DP = 56f
private const val MIN_COLUMNS = 2
private const val MAX_ITEMS = 14

// One column of a forecast row: a label, an icon, a temperature and optionally a muted second temperature.
internal class ForecastItem(val label: String, val icon: WeatherIconArt, val primary: String, val secondary: String? = null)

internal fun hourFormat(context: Context, weather: WidgetWeather): (Long) -> String {
    val locale = context.resources.configuration.locales[0]
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "ha"
    val format = SimpleDateFormat(pattern, locale).apply { timeZone = java.util.TimeZone.getTimeZone(WeatherTime.zoneOf(weather.snapshot)) }
    return { millis -> format.format(Date(millis)).lowercase(locale) }
}

internal fun hourlyItems(context: Context, weather: WidgetWeather): List<ForecastItem> {
    val now = weather.now
    val format = hourFormat(context, weather)
    return weather.snapshot?.upcomingHours(now).orEmpty()
        .take(MAX_ITEMS)
        .map {
            ForecastItem(
                label = if (it.timeMillis <= now) {
                    context.getString(R.string.widget_hourly_now)
                } else {
                    format(it.timeMillis)
                },
                icon = weather.style.art(it.condition, it.isDay),
                primary = com.sameerasw.overcast.weather.WeatherFormat.temperature(it.tempC, weather.units.temperature),
            )
        }
}

internal fun dailyItems(context: Context, weather: WidgetWeather): List<ForecastItem> {
    val format = SimpleDateFormat("EEE", context.resources.configuration.locales[0]).apply { timeZone = java.util.TimeZone.getTimeZone(WeatherTime.zoneOf(weather.snapshot)) }
    return weather.snapshot?.upcomingDays(weather.now).orEmpty().take(MAX_ITEMS).mapIndexed { index, day ->
        ForecastItem(
            label = if (index == 0) context.getString(R.string.weather_detail_today) else format.format(Date(day.dayMillis)),
            icon = weather.style.art(day.condition, true),
            primary = com.sameerasw.overcast.weather.WeatherFormat.temperature(day.highC, weather.units.temperature),
            secondary = com.sameerasw.overcast.weather.WeatherFormat.temperature(day.lowC, weather.units.temperature),
        )
    }
}

// Shows as many columns as fit the width, sharing the space evenly, and scales its contents to the height it's given.
@Composable
internal fun ForecastRow(
    items: List<ForecastItem>,
    mode: WidgetBackground,
    width: Dp,
    height: Dp,
    modifier: GlanceModifier = GlanceModifier,
    gap: Dp = 3.dp,
) {
    val context = LocalContext.current
    val resources = context.resources
    val density = resources.displayMetrics.density
    val fontScale = context.widgetFontScale
    val textScale = DpSize(width, height).textScale(DpSize(320.dp, 120.dp))
    val textColor = widgetTextColor(mode)
    val textArgb = WIDGET_TEXT_ARGB
    val textTint = widgetTextTint(mode)
    val shadow = mode == WidgetBackground.NONE
    val hasSecondary = items.any { it.secondary != null }

    val count = (width.value / MIN_ITEM_DP).toInt().coerceAtLeast(MIN_COLUMNS).coerceIn(1, items.size.coerceAtLeast(1))
    val itemWidth = width / count
    val iconSize = (height * if (hasSecondary) 0.28f else 0.32f).coerceIn(18.dp, 40.dp) * textScale
    val tempHeight = (height * 0.2f).coerceIn(16.dp, 34.dp) * textScale
    val lowHeight = tempHeight * 0.8f
    val labelSp = ((height.value * 0.13f).coerceIn(10f, 14f) * textScale).coerceAtLeast(9f)
    // Scale the whole stack together when the minimum icon and text sizes would clip.
    val labelHeight = (labelSp * fontScale * 1.5f).dp
    val stackHeight = labelHeight + gap * 2 + iconSize + tempHeight + (if (hasSecondary) lowHeight else 0.dp)
    val scale = (height / stackHeight).coerceIn(0f, 1f)
    val tempWidthPx = (itemWidth.value * 0.8f * density).toInt()
    val labelWidthPx = (itemWidth.value * density).toInt()
    val mutedArgb = ColorUtils.setAlphaComponent(textArgb, WIDGET_MUTED_ALPHA)

    Row(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.take(count).forEach { item ->
            val labelBitmap = remember(item.label, labelSp, labelWidthPx, textArgb, shadow, SystemFontState.enabled) {
                WidgetTemperatureRenderer.renderText(context, item.label, labelSp * density * fontScale, labelWidthPx, textArgb, shadow = shadow)
            }
            val primaryBitmap = remember(item.primary, tempWidthPx, tempHeight, textArgb, shadow, SystemFontState.enabled) {
                WidgetTemperatureRenderer.render(context, item.primary, tempWidthPx, (tempHeight.value * density).toInt(), textArgb, widthAxis = 60, weightAxis = 300, shadow = shadow)
            }
            val secondaryBitmap = item.secondary?.let { low ->
                remember(low, tempWidthPx, lowHeight, mutedArgb, shadow, SystemFontState.enabled) {
                    WidgetTemperatureRenderer.render(context, low, tempWidthPx, (lowHeight.value * density).toInt(), mutedArgb, widthAxis = 60, weightAxis = 300, shadow = shadow)
                }
            }
            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = contentAlignment(),
            ) {
                Image(
                    provider = ImageProvider(labelBitmap),
                    contentDescription = item.label,
                    colorFilter = textTint,
                    modifier = GlanceModifier.fillMaxWidth().height(labelHeight * scale),
                )
                Spacer(GlanceModifier.height(gap * scale))
                Image(
                    provider = item.icon.imageProvider(iconSize),
                    contentDescription = null,
                    colorFilter = if (item.icon.tintable) ColorFilter.tint(textColor) else null,
                    modifier = GlanceModifier.size(iconSize * scale),
                )
                Spacer(GlanceModifier.height(gap * scale))
                Image(
                    provider = ImageProvider(primaryBitmap),
                    contentDescription = item.primary,
                    contentScale = ContentScale.Fit,
                    colorFilter = textTint,
                    modifier = GlanceModifier.fillMaxWidth().height(tempHeight * scale),
                )
                if (secondaryBitmap != null) {
                    Image(
                        provider = ImageProvider(secondaryBitmap),
                        contentDescription = item.secondary,
                        contentScale = ContentScale.Fit,
                        colorFilter = textTint,
                        modifier = GlanceModifier.fillMaxWidth().height(lowHeight * scale),
                    )
                }
            }
        }
    }
}

internal fun widgetPreviewHour(context: Context, hour: Int): String {
    val sample = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return DateFormat.getTimeFormat(context).format(sample.time)
}

internal fun widgetPreviewDay(context: Context, dayOfWeek: Int): String {
    val sample = Calendar.getInstance().apply { set(Calendar.DAY_OF_WEEK, dayOfWeek) }
    return SimpleDateFormat("EEE", context.resources.configuration.locales[0]).format(sample.time)
}
