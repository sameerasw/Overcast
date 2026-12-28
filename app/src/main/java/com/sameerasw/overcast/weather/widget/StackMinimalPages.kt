package com.sameerasw.overcast.weather.widget

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.model.WeatherSnapshot

private const val DAY_MS = 24 * 60 * 60_000L
private const val HEADLINE_SHARE = 0.34f
private val DETAIL_MIN_HEIGHT = 58.dp

internal class SunEvent(val timeMillis: Long, val isRise: Boolean)

// Not every provider has sun times for each day, so today's are repeated for tomorrow when they are all there is.
internal fun nextSunEvents(snapshot: WeatherSnapshot, now: Long): List<SunEvent> {
    val days = snapshot.upcomingDays(now)
    val rises = days.mapNotNull { it.sunriseMillis }.ifEmpty { snapshot.extras?.sunriseMillis?.let { listOf(it, it + DAY_MS) }.orEmpty() }
    val sets = days.mapNotNull { it.sunsetMillis }.ifEmpty { snapshot.extras?.sunsetMillis?.let { listOf(it, it + DAY_MS) }.orEmpty() }
    return (rises.map { SunEvent(it, isRise = true) } + sets.map { SunEvent(it, isRise = false) })
        .filter { it.timeMillis > now }
        .sortedBy { it.timeMillis }
        .take(2)
}

@Composable
internal fun SimplePage(weather: WidgetWeather, clock: ClockFont?, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    if (clock == null && isCompactSummary(LocalSize.current)) {
        TemperaturePage(weather, mode, spacing)
        return
    }
    val demo = DemoMode.enabled
    val data = remember(weather, demo) { summaryData(context, weather) }
    if (clock != null) {
        ClockWeatherPage(data, weather, clock, mode, spacing)
        return
    }
    DetailsBody(data, emptyList(), mode, spacing, showCondition = true, artMinWidth = SUMMARY_ART_MIN_WIDTH)
}

@Composable
internal fun TemperaturePage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val data = remember(weather) { weatherWidgetData(context, weather, WidgetForecast.OFF) }
    WeatherBody(data.temperature, data.subtitle, data.icon, mode, spacing, description = data.description)
}

@Composable
internal fun RainPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val data = remember(weather) { nowcastData(context, weather) }
    NowcastBody(data.slots, data.message, mode, spacing)
}

@Composable
internal fun NowPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val snapshot = weather.snapshot ?: return
    val data = remember(weather) { summaryData(context, weather) }
    val feelsLike = context.getString(R.string.weather_feels_like, WeatherFormat.temperature(snapshot.feelsLikeC, weather.units.temperature))
    Headline(
        icon = null,
        label = data.location,
        headline = "${data.temperature}  ${data.condition}",
        detail = "$feelsLike  ·  ${data.highLow}",
        mode = mode,
        spacing = spacing,
    )
}

@Composable
internal fun SunPage(weather: WidgetWeather, mode: WidgetBackground, spacing: Dp) {
    val context = LocalContext.current
    val snapshot = weather.snapshot ?: return
    val events = remember(weather) { nextSunEvents(snapshot, weather.now) }
    val next = events.firstOrNull() ?: return
    Headline(
        icon = if (next.isRise) R.drawable.rounded_sunrise_24 else R.drawable.rounded_sunset_24,
        label = sunLabel(context, next),
        headline = clockTime(context, next.timeMillis, weather),
        detail = events.getOrNull(1)?.let { "${sunLabel(context, it)} ${clockTime(context, it.timeMillis, weather)}" },
        mode = mode,
        spacing = spacing,
    )
}

private fun sunLabel(context: Context, event: SunEvent): String =
    context.getString(if (event.isRise) R.string.weather_detail_sunrise else R.string.weather_detail_sunset)

@Composable
private fun Headline(@DrawableRes icon: Int?, label: String, headline: String, detail: String?, mode: WidgetBackground, spacing: Dp) {
    val area = PageArea(LocalSize.current, spacing)
    val headlineSp = (area.height.value * HEADLINE_SHARE).coerceIn(18f, 44f)
    Column(
        modifier = GlanceModifier.fillMaxSize().padding(horizontal = area.side, vertical = area.padding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (area.height >= DETAIL_MIN_HEIGHT) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(
                        provider = ImageProvider(icon),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(widgetTextColor(mode)),
                        modifier = GlanceModifier.size(18.dp),
                    )
                    Spacer(GlanceModifier.width(6.dp))
                }
                PageText(label, 14f, area.width - if (icon != null) 24.dp else 0.dp, mode, muted = true)
            }
            Spacer(GlanceModifier.height(2.dp))
        }
        PageText(headline, headlineSp, area.width, mode)
        if (detail != null && area.height >= DETAIL_MIN_HEIGHT) {
            Spacer(GlanceModifier.height(2.dp))
            PageText(detail, 14f, area.width, mode, muted = true)
        }
    }
}
