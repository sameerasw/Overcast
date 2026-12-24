/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Weather Sharing
 * File: SharedWeather.kt
 * Description: The tables other apps read through WeatherContentProvider. Documented in docs/WEATHER_API.md.
 */

package com.sameerasw.overcast.weather.share

import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

class SharedTable(val columns: List<String>, val rows: List<List<Any?>>)

// Column names are public. Add new ones freely, but never rename or remove one.
class SharedWeather(
    private val now: Long,
    private val zone: ZoneId,
    private val label: (WeatherCondition) -> String,
    private val iconUri: (WeatherCondition, Boolean) -> String,
    private val iconTintable: (WeatherCondition, Boolean) -> Boolean,
) {
    private class Column<T>(val name: String, val value: (T) -> Any?)

    fun current(snapshot: WeatherSnapshot?, location: String, source: String, units: WeatherUnits): SharedTable {
        val extras = snapshot?.extras
        val today = snapshot?.daily?.firstOrNull { it.date(zone) == today() }
        return table(
            listOfNotNull(snapshot),
            Column("location") { location },
            Column("time_zone") { zone.id },
            Column("updated_at") { it.updatedAt },
            Column("condition") { it.condition.key },
            Column("condition_text") { it.conditionText },
            Column("is_day") { it.isDay.flag },
            Column("icon_uri") { iconUri(it.condition, it.isDay) },
            Column("icon_tintable") { iconTintable(it.condition, it.isDay).flag },
            Column("temperature_c") { it.tempC.rounded() },
            Column("feels_like_c") { it.feelsLikeC.rounded() },
            Column("high_c") { it.highC.rounded() },
            Column("low_c") { it.lowC.rounded() },
            Column("humidity") { it.humidity },
            Column("dew_point_c") { extras?.dewPointC?.rounded() },
            Column("precipitation_chance") { it.chanceOfRain },
            Column("precipitation_mm") { extras?.precipitationMm },
            Column("wind_kph") { it.windKph.rounded() },
            Column("wind_gust_kph") { extras?.windGustKph?.rounded() },
            Column("wind_direction") { extras?.windDirectionDeg },
            Column("uv_index") { extras?.uvIndex },
            Column("pressure_hpa") { extras?.pressureHpa?.rounded() },
            Column("visibility_km") { extras?.visibilityKm },
            Column("cloud_cover") { extras?.cloudCover },
            Column("sunrise") { today?.sunriseMillis ?: extras?.sunriseMillis },
            Column("sunset") { today?.sunsetMillis ?: extras?.sunsetMillis },
            Column("source") { source },
            Column("temperature_unit") { units.temperature.id },
            Column("wind_unit") { units.wind.id },
            Column("pressure_unit") { units.pressure.id },
            Column("distance_unit") { units.distance.id },
            Column("precipitation_unit") { units.precipitation.id },
        )
    }

    fun hourly(snapshot: WeatherSnapshot?): SharedTable = table(
        snapshot?.upcomingHours(now).orEmpty(),
        Column("time") { it.timeMillis },
        Column("condition") { it.condition.key },
        Column("condition_text") { label(it.condition) },
        Column("is_day") { it.isDay.flag },
        Column("icon_uri") { iconUri(it.condition, it.isDay) },
        Column("icon_tintable") { iconTintable(it.condition, it.isDay).flag },
        Column("temperature_c") { it.tempC.rounded() },
        Column("feels_like_c") { it.feelsLikeC?.rounded() },
        Column("humidity") { it.humidity },
        Column("precipitation_chance") { it.chanceOfRain },
        Column("precipitation_mm") { it.precipitationMm },
        Column("snowfall_cm") { it.snowfallCm },
        Column("wind_kph") { it.windKph?.rounded() },
        Column("wind_gust_kph") { it.windGustKph?.rounded() },
        Column("wind_direction") { it.windDirectionDeg },
        Column("uv_index") { it.uvIndex },
        Column("cloud_cover") { it.cloudCover },
    )

    fun daily(snapshot: WeatherSnapshot?): SharedTable = table(
        snapshot?.daily.orEmpty().filter { it.date(zone) >= today() },
        Column("date") { it.date(zone).toString() },
        Column("condition") { it.condition.key },
        Column("condition_text") { label(it.condition) },
        Column("icon_uri") { iconUri(it.condition, true) },
        Column("icon_tintable") { iconTintable(it.condition, true).flag },
        Column("high_c") { it.highC.rounded() },
        Column("low_c") { it.lowC.rounded() },
        Column("precipitation_chance") { it.chanceOfRain },
        Column("precipitation_mm") { it.precipitationMm },
        Column("snowfall_cm") { it.snowfallCm },
        Column("wind_kph") { it.windMaxKph?.rounded() },
        Column("wind_gust_kph") { it.windGustMaxKph?.rounded() },
        Column("wind_direction") { it.windDirectionDeg },
        Column("uv_index") { it.uvIndex },
        Column("sunrise") { it.sunriseMillis },
        Column("sunset") { it.sunsetMillis },
    )

    fun alerts(snapshot: WeatherSnapshot?): SharedTable = table<WeatherAlert>(
        snapshot?.activeAlerts(now).orEmpty(),
        Column("id") { it.id },
        Column("event") { it.event },
        Column("headline") { it.headline },
        Column("description") { it.description },
        Column("severity") { it.severity.name.lowercase(Locale.ROOT) },
        Column("type") { it.kind.name.lowercase(Locale.ROOT) },
        Column("starts") { it.effectiveMillis },
        Column("ends") { it.expiresMillis },
        Column("source") { it.source },
    )

    private fun today(): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    private fun <T> table(items: List<T>, vararg columns: Column<T>) =
        SharedTable(columns.map { it.name }, items.map { item -> columns.map { it.value(item) } })
}

internal val WeatherCondition.key: String get() = name.lowercase(Locale.ROOT)

// Noon is inside the day whichever way a source rounds its midnight.
internal fun DailyForecast.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(dayMillis + 12 * 60 * 60_000L).atZone(zone).toLocalDate()

private val Boolean.flag: Int get() = if (this) 1 else 0

private fun Double.rounded(): Double = (this * 10).roundToInt() / 10.0
