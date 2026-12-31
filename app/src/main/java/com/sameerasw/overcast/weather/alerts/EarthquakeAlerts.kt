package com.sameerasw.overcast.weather.alerts

import android.content.Context
import android.location.Location
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DistanceUnit
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.AlertKind
import com.sameerasw.overcast.weather.model.AlertLevel
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.QuakePoints
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONObject

object EarthquakeAlerts {
    private const val BASE_URL = "https://earthquake.usgs.gov/fdsnws/event/1/query"
    private const val WINDOW_MS = 24 * 60 * 60_000L
    private const val MIN_MAGNITUDE = 3.0
    private const val MAX_ALERTS = 5
    private const val KM_PER_MILE = 1.609344

    suspend fun fetch(context: Context, location: WeatherLocation): List<WeatherAlert> {
        val now = System.currentTimeMillis()
        val url = "%s?format=geojson&orderby=time&minmagnitude=%.1f&latitude=%.2f&longitude=%.2f&maxradiuskm=%.0f&starttime=%s".format(
            Locale.US,
            BASE_URL,
            MIN_MAGNITUDE,
            location.latitude,
            location.longitude,
            reachKm(Double.MAX_VALUE),
            Instant.ofEpochMilli(now - WINDOW_MS).toString(),
        )
        val features = JSONObject(ProviderHttp.getUncached(url)).getJSONArray("features")
        val unit = WeatherUnits.from(SettingsRepository(context)).distance
        return (0 until features.length()).mapNotNull { index ->
            val feature = features.getJSONObject(index)
            val properties = feature.getJSONObject("properties")
            val point = feature.getJSONObject("geometry").getJSONArray("coordinates")
            val magnitude = properties.optDouble("mag")
            val result = FloatArray(1)
            Location.distanceBetween(location.latitude, location.longitude, point.getDouble(1), point.getDouble(0), result)
            val distanceKm = result[0] / 1000.0
            if (magnitude.isNaN() || distanceKm > reachKm(magnitude)) return@mapNotNull null
            val time = properties.getLong("time")
            val severity = severity(magnitude, distanceKm)
            val distance = length(context, distanceKm, unit)
            val place = properties.optString("place")
            WeatherAlert(
                id = "quake:${feature.getString("id")}",
                event = context.getString(R.string.earthquake_title, String.format(context.resources.configuration.locales[0], "%.1f", magnitude), distance),
                headline = place,
                severity = severity,
                description = context.getString(R.string.earthquake_depth, length(context, point.optDouble(2, 0.0), unit)),
                effectiveMillis = time,
                expiresMillis = time + WINDOW_MS,
                source = "USGS",
                knownKind = AlertKind.EARTHQUAKE,
                knownLevel = AlertLevel.of(severity),
                occurredMillis = time,
                quake = QuakePoints(point.getDouble(1), point.getDouble(0), location.latitude, location.longitude),
            )
        }.take(MAX_ALERTS)
    }

    private fun length(context: Context, km: Double, unit: DistanceUnit): String {
        val value = if (unit == DistanceUnit.MILES) km / KM_PER_MILE else km
        val symbol = WeatherFormat.unit(context, unit.symbol)
        return String.format(context.resources.configuration.locales[0], "%,d %s", value.roundToInt(), symbol)
    }

    internal fun reachKm(magnitude: Double): Double = when {
        magnitude >= 7.0 -> 8000.0
        magnitude >= 6.0 -> 5000.0
        magnitude >= 4.5 -> 1000.0
        else -> 300.0
    }

    internal fun severity(magnitude: Double, distanceKm: Double): AlertSeverity = when {
        magnitude >= 7.0 && distanceKm <= 500 -> AlertSeverity.EXTREME
        magnitude >= 6.0 && distanceKm <= 500 || magnitude >= 5.0 && distanceKm <= 150 -> AlertSeverity.SEVERE
        magnitude >= 5.0 && distanceKm <= 1000 || magnitude >= 4.0 && distanceKm <= 200 -> AlertSeverity.MODERATE
        else -> AlertSeverity.MINOR
    }
}
