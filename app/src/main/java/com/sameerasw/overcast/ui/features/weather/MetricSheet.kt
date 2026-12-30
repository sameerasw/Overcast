package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.ui.components.WeatherDetailIcon
import com.sameerasw.overcast.ui.core.sheets.sheetSharedBounds
import com.sameerasw.overcast.ui.core.sheets.sheetSharedText
import com.sameerasw.overcast.ui.modifiers.bleed
import com.sameerasw.overcast.ui.modifiers.scrollEdges
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import kotlin.math.roundToInt

private const val CHART_HOURS = 24
private val BAR_HEIGHT = 112.dp
private val SHEET_INSET = 24.dp

internal fun metricKey(label: Int) = "metric_$label"

@Composable
internal fun MetricSource(detail: Detail, shape: Shape, content: @Composable (Modifier) -> Unit) {
    val host = LocalForecastSheetHost.current
    if (host == null) {
        content(Modifier)
        return
    }
    val key = metricKey(detail.label)
    val view = LocalView.current
    val current by rememberUpdatedState(detail)
    val open = {
        HapticUtil.performVirtualKeyHaptic(view)
        host.open(ForecastSheetTarget.Metric(current, key, shape))
    }
    MorphSource(host, key, shape, isOpen = { it?.key == key }) { shared ->
        content(
            shared
                .semantics {
                    role = Role.Button
                    onClick { open(); true }
                }
                // Leaves the long press to the reordering around it.
                .pointerInput(key) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var timedOut = true
                        val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            waitForUpOrCancellation().also { timedOut = false }
                        }
                        if (!timedOut && up != null) {
                            up.consume()
                            open()
                        }
                    }
                },
        )
    }
}

internal class Bar(val time: String, val value: Double, val text: String, val color: Color? = null)

internal class Chart(val title: Int, val bars: List<Bar>, val max: Double)

private fun chart(title: Int, bars: List<Bar>, max: Double? = null): Chart? {
    if (bars.size < 2) return null
    val top = max ?: bars.maxOf { it.value }
    return Chart(title, bars, top.coerceAtLeast(0.0001))
}

internal fun charts(context: Context, label: Int, snapshot: WeatherSnapshot, units: WeatherUnits): List<Chart> {
    val now = System.currentTimeMillis()
    val hours = snapshot.upcomingHours(now).take(CHART_HOURS)
    val days = snapshot.upcomingDays(now)
    fun hourly(max: Double? = null, value: (HourlyForecast) -> Double?, text: (Double) -> String) = chart(
        R.string.detail_chart_hourly,
        hours.mapNotNull { hour -> value(hour)?.let { Bar(formatHour(context, hour.timeMillis), it, text(it)) } },
        max,
    )
    fun daily(max: Double? = null, value: (DailyForecast) -> Double?, text: (Double) -> String) = chart(
        R.string.detail_chart_daily,
        days.mapNotNull { day -> value(day)?.let { Bar(dayName(day.dayMillis), it, text(it)) } },
        max,
    )
    val percent = { value: Double -> "${value.roundToInt()}%".localized() }
    val rain = { value: Double -> WeatherFormat.precipitation(value, units.precipitation, context) }
    val snow = { value: Double -> WeatherFormat.snow(value, units.precipitation, context) }
    val wind = { value: Double -> WeatherFormat.wind(value, units.wind, context) }
    val temperature = { value: Double -> WeatherFormat.temperature(value, units.temperature) }
    val whole = { value: Double -> "${value.roundToInt()}".localized() }
    val duration = { value: Double -> formatDuration(context, value) }
    return listOfNotNull(
        *when (label) {
            R.string.weather_detail_precipitation -> arrayOf(
                hourly(value = { it.precipitationMm }, text = rain),
                daily(value = { it.precipitationMm }, text = rain),
            )
            R.string.weather_detail_rain_chance -> arrayOf(
                hourly(100.0, { it.chanceOfRain.toDouble() }, percent),
                daily(100.0, { it.chanceOfRain.toDouble() }, percent),
            )
            R.string.weather_detail_wind -> arrayOf(hourly(value = { it.windKph }, text = wind), daily(value = { it.windMaxKph }, text = wind))
            R.string.weather_detail_humidity -> arrayOf(hourly(100.0, { it.humidity?.toDouble() }, percent))
            R.string.weather_detail_cloud_cover -> arrayOf(hourly(100.0, { it.cloudCover?.toDouble() }, percent))
            R.string.weather_detail_uv, R.string.uv_protection -> arrayOf(
                hourly(value = { it.uvIndex }, text = whole),
                daily(value = { it.uvIndex }, text = whole),
            )
            R.string.insight_vs_usual -> arrayOf(daily(value = { it.highC }, text = temperature))
            R.string.weather_detail_sunshine -> arrayOf(daily(value = { it.sunshineSeconds }, text = duration))
            R.string.weather_detail_daylight -> arrayOf(daily(value = { it.daylightSeconds }, text = duration))
            R.string.weather_detail_snow_depth -> arrayOf(
                hourly(value = { it.snowfallCm }, text = snow),
                daily(value = { it.snowfallCm }, text = snow),
            )
            R.string.weather_detail_storm_risk -> arrayOf(hourly(value = { it.cape }, text = whole))
            else -> emptyArray()
        },
    )
}

private fun explanation(label: Int): Int? = when (label) {
    R.string.weather_detail_humidity -> R.string.detail_about_humidity
    R.string.insight_vs_usual -> R.string.detail_about_vs_usual
    R.string.weather_detail_rain_chance -> R.string.detail_about_rain_chance
    R.string.weather_detail_uv -> R.string.detail_about_uv
    R.string.weather_detail_wind -> R.string.detail_about_wind
    R.string.weather_detail_precipitation -> R.string.detail_about_precipitation
    R.string.weather_detail_pressure -> R.string.detail_about_pressure
    R.string.weather_detail_visibility -> R.string.detail_about_visibility
    R.string.weather_detail_dew_point -> R.string.detail_about_dew_point
    R.string.weather_detail_cloud_cover -> R.string.detail_about_cloud_cover
    R.string.weather_detail_sunshine -> R.string.detail_about_sunshine
    R.string.weather_detail_daylight -> R.string.detail_about_daylight
    R.string.uv_protection -> R.string.detail_about_uv_protection
    R.string.weather_detail_altitude -> R.string.detail_about_altitude
    R.string.weather_detail_snow_depth -> R.string.detail_about_snow_depth
    R.string.weather_detail_freezing_level -> R.string.detail_about_freezing_level
    R.string.weather_detail_storm_risk -> R.string.detail_about_storm_risk
    else -> null
}

@Composable
internal fun MetricSheetContent(detail: Detail, snapshot: WeatherSnapshot?, units: WeatherUnits, palette: WeatherPalette) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeatherDetailIcon(detail.slot, palette.accent, Modifier.size(32.dp).sheetSharedBounds("metric_icon_${detail.label}"))
            Text(
                stringResource(detail.label),
                color = palette.onBase,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f).sheetSharedText("metric_title_${detail.label}").semantics { heading() },
            )
        }
        Text(detail.value, color = palette.onBase, style = MaterialTheme.typography.displaySmall)
        explanation(detail.label)?.let {
            Text(stringResource(it), color = palette.onBaseMuted, style = MaterialTheme.typography.bodyLarge)
        }
        if (snapshot != null) {
            if (detail.label == R.string.weather_detail_humidity) {
                snapshot.extras?.dewPointC?.let {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${stringResource(R.string.weather_detail_dew_point)} · ${WeatherFormat.temperature(it, units.temperature)}",
                            color = palette.onBase,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(stringResource(R.string.detail_about_dew_point), color = palette.onBaseMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            charts(context, detail.label, snapshot, units).forEach { BarChart(it, palette) }
        }
    }
}

@Composable
internal fun BarChart(chart: Chart, palette: WeatherPalette) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(chart.title), color = palette.onBase, style = MaterialTheme.typography.titleMedium)
        LazyRow(
            modifier = Modifier.bleed(SHEET_INSET).scrollEdges(SHEET_INSET),
            contentPadding = PaddingValues(horizontal = SHEET_INSET),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(chart.bars) { bar ->
                Column(Modifier.width(56.dp).spokenTogether(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(bar.text, color = palette.onBase, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    Box(Modifier.padding(vertical = 6.dp).height(BAR_HEIGHT), contentAlignment = Alignment.BottomCenter) {
                        val fraction = (bar.value / chart.max).toFloat().coerceIn(0f, 1f)
                        Spacer(Modifier.width(10.dp).height(BAR_HEIGHT).clip(CircleShape).background(palette.onBase.copy(alpha = 0.12f)))
                        if (fraction > 0f) {
                            Spacer(Modifier.width(10.dp).height((BAR_HEIGHT * fraction).coerceAtLeast(10.dp)).clip(CircleShape).background(bar.color ?: palette.accent))
                        }
                    }
                    Text(bar.time, color = palette.onBaseMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
