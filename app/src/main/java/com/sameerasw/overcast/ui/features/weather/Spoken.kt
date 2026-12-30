package com.sameerasw.overcast.ui.features.weather

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.TemperatureUnit
import com.sameerasw.overcast.weather.extra.HistoryDay
import com.sameerasw.overcast.weather.localized
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import java.util.Date

internal fun Modifier.spoken(text: String): Modifier = clearAndSetSemantics { contentDescription = text }

internal fun Modifier.unspoken(): Modifier = clearAndSetSemantics {}

internal fun Modifier.spokenTogether(): Modifier = semantics(mergeDescendants = true) {}

// What screen readers say in place of charts and cards that are drawn or spread over several labels.
internal object Spoken {
    fun hour(context: Context, hour: HourlyForecast, label: String, unit: TemperatureUnit): String = listOf(
        label,
        conditionLabel(context, hour.condition),
        WeatherFormat.temperature(hour.tempC, unit),
        rainChance(context, hour.chanceOfRain),
    ).joinToString(", ")

    fun day(context: Context, day: DailyForecast, today: Boolean, unit: TemperatureUnit): String = listOf(
        if (today) context.getString(R.string.weather_detail_today) else WeatherTime.formatter("EEEE").format(Date(day.dayMillis)),
        conditionLabel(context, day.condition),
        highLow(context, day.highC, day.lowC, unit),
        rainChance(context, day.chanceOfRain),
    ).joinToString(", ")

    fun highLow(context: Context, highC: Double, lowC: Double, unit: TemperatureUnit): String =
        context.getString(R.string.spoken_high_low, WeatherFormat.temperature(highC, unit), WeatherFormat.temperature(lowC, unit))

    fun trend(context: Context, hours: List<HourlyForecast>, unit: TemperatureUnit): String {
        val warmest = hours.maxBy { it.tempC }
        val coolest = hours.minBy { it.tempC }
        val wettest = hours.maxBy { it.chanceOfRain }
        return listOfNotNull(
            context.getString(
                R.string.spoken_trend,
                WeatherFormat.temperature(warmest.tempC, unit),
                formatHour(context, warmest.timeMillis),
                WeatherFormat.temperature(coolest.tempC, unit),
                formatHour(context, coolest.timeMillis),
            ),
            if (wettest.chanceOfRain > 0) context.getString(R.string.spoken_trend_rain, wettest.chanceOfRain, formatHour(context, wettest.timeMillis)).localized() else null,
        ).joinToString(". ")
    }

    fun dayRange(context: Context, days: List<HistoryDay>, unit: TemperatureUnit): String {
        val date = WeatherTime.dateFormatter("dMMMM")
        fun entry(label: Int, day: HistoryDay) =
            "${context.getString(label)} ${WeatherFormat.temperature(day.highC, unit)}, ${date.format(Date(day.dayMillis))}"
        return listOf(entry(R.string.history_warmest, days.maxBy { it.highC }), entry(R.string.history_coolest, days.minBy { it.highC })).joinToString(". ")
    }

    fun historyDay(context: Context, day: HistoryDay, units: WeatherUnits): String = listOfNotNull(
        WeatherTime.dateFormatter("EEEEdMMMM").format(Date(day.dayMillis)),
        "${context.getString(R.string.history_actual)} ${WeatherFormat.temperature(day.highC, units.temperature)}",
        day.lowC?.let { "${context.getString(R.string.history_low)} ${WeatherFormat.temperature(it, units.temperature)}" },
        day.normalHighC?.let { "${context.getString(R.string.history_usual)} ${WeatherFormat.temperature(it, units.temperature)}" },
        day.precipitationMm?.takeIf { it > 0 }?.let { "${context.getString(R.string.weather_detail_precipitation)} ${WeatherFormat.precipitation(it, units.precipitation, context)}" },
    ).joinToString(", ")

    private fun rainChance(context: Context, chance: Int) = "${context.getString(R.string.weather_detail_rain_chance)} $chance%"
}
