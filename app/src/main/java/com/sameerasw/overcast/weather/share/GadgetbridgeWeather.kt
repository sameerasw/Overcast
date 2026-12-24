/*
 * Copyright (c) 2026 sameerasw.com
 * License: MIT License
 *
 * Feature Module: Weather Sharing
 * File: GadgetbridgeWeather.kt
 * Description: Weather in the format of Gadgetbridge's generic weather broadcast.
 */

package com.sameerasw.overcast.weather.share

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.moonPhaseAt
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.GZIPOutputStream
import kotlin.math.roundToInt

// Field names and units: https://gadgetbridge.org/internals/development/weather-support/
internal object GadgetbridgeWeather {
    const val ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER"
    const val EXTRA_GZ = "WeatherGz"

    fun payload(snapshot: WeatherSnapshot, location: String, isCurrentLocation: Boolean, now: Long, zone: ZoneId): ByteArray {
        val places = JsonArray().apply { add(place(snapshot, location, isCurrentLocation, now, zone)) }
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(places.toString().toByteArray()) }
        return bytes.toByteArray()
    }

    fun place(snapshot: WeatherSnapshot, location: String, isCurrentLocation: Boolean, now: Long, zone: ZoneId): JsonObject {
        val extras = snapshot.extras
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val days = snapshot.daily.orEmpty()
        val todayEntry = days.firstOrNull { it.date(zone) == today }
        return JsonObject().apply {
            put("timestamp", snapshot.updatedAt.seconds)
            addProperty("location", location)
            put("currentTemp", snapshot.tempC.kelvin)
            put("todayMinTemp", snapshot.lowC.kelvin)
            put("todayMaxTemp", snapshot.highC.kelvin)
            put("feelsLikeTemp", snapshot.feelsLikeC.kelvin)
            addProperty("currentCondition", snapshot.conditionText)
            put("currentConditionCode", snapshot.condition.code)
            put("currentHumidity", snapshot.humidity)
            put("windSpeed", snapshot.windKph)
            put("windDirection", extras?.windDirectionDeg?.degrees)
            put("uvIndex", extras?.uvIndex)
            put("precipProbability", snapshot.chanceOfRain)
            put("dewPoint", extras?.dewPointC?.kelvin)
            put("pressure", extras?.pressureHpa)
            put("cloudCover", extras?.cloudCover)
            put("visibility", extras?.visibilityKm?.let { it * 1000 })
            put("sunRise", (todayEntry?.sunriseMillis ?: extras?.sunriseMillis)?.seconds)
            put("sunSet", (todayEntry?.sunsetMillis ?: extras?.sunsetMillis)?.seconds)
            put("moonPhase", (snapshot.moonPhaseAt(now) * 360).degrees)
            put("isCurrentLocation", if (isCurrentLocation) 1 else 0)
            // Gadgetbridge expects these to start tomorrow.
            add("forecasts", days.filter { it.date(zone) > today }.json { day ->
                put("conditionCode", day.condition.code)
                put("maxTemp", day.highC.kelvin)
                put("minTemp", day.lowC.kelvin)
                put("windSpeed", day.windMaxKph)
                put("windDirection", day.windDirectionDeg?.degrees)
                put("uvIndex", day.uvIndex)
                put("precipProbability", day.chanceOfRain)
                put("sunRise", day.sunriseMillis?.seconds)
                put("sunSet", day.sunsetMillis?.seconds)
            })
            add("hourly", snapshot.upcomingHours(now).json { hour ->
                put("timestamp", hour.timeMillis.seconds)
                put("temp", hour.tempC.kelvin)
                put("conditionCode", hour.condition.code)
                put("humidity", hour.humidity)
                put("windSpeed", hour.windKph)
                put("windDirection", hour.windDirectionDeg?.degrees)
                put("uvIndex", hour.uvIndex)
                put("precipProbability", hour.chanceOfRain)
                put("cloudCover", hour.cloudCover)
            })
        }
    }

    private fun <T> List<T>.json(fill: JsonObject.(T) -> Unit): JsonArray =
        JsonArray().also { array -> forEach { item -> array.add(JsonObject().apply { fill(item) }) } }

    private fun JsonObject.put(name: String, value: Number?) {
        if (value != null) addProperty(name, value)
    }

    private val Long.seconds: Int get() = (this / 1000).toInt()
    private val Double.kelvin: Int get() = (this + 273.15).roundToInt()
    private val Double.degrees: Int get() = Math.floorMod(roundToInt(), 360)

    // OpenWeatherMap condition codes.
    private val WeatherCondition.code: Int
        get() = when (this) {
            WeatherCondition.CLEAR -> 800
            WeatherCondition.PARTLY_CLOUDY -> 802
            WeatherCondition.CLOUDY -> 804
            WeatherCondition.FOG -> 741
            WeatherCondition.DRIZZLE -> 300
            WeatherCondition.RAIN -> 501
            WeatherCondition.HEAVY_RAIN -> 502
            WeatherCondition.SLEET -> 611
            WeatherCondition.SNOW -> 601
            WeatherCondition.HAIL -> 906
            WeatherCondition.THUNDERSTORM -> 211
            WeatherCondition.UNKNOWN -> 3200
        }
}
