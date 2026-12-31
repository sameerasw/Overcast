package com.sameerasw.overcast.weather.model

import com.sameerasw.overcast.weather.alerts.AlertMerge
import androidx.annotation.Keep
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@Keep
enum class WeatherCondition {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    SLEET,
    SNOW,
    HAIL,
    THUNDERSTORM,
    UNKNOWN,
}

@Keep
enum class AlertSeverity {
    MINOR,
    MODERATE,
    SEVERE,
    EXTREME,
    UNKNOWN,
    ;

    val isSevere: Boolean get() = this == SEVERE || this == EXTREME
}

@Keep
data class WeatherLocation(
    val latitude: Double,
    val longitude: Double,
    val name: String? = null,
) {
    // ~1km precision is plenty for weather and keeps the exact position off the wire.
    val query: String get() = "%.2f,%.2f".format(Locale.US, latitude, longitude)
}

data class CityResult(
    val name: String,
    val region: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val countryCode: String = "",
) {
    val label: String get() = listOf(name, region, country).filter { it.isNotBlank() }.distinct().joinToString(", ")
}

@Keep
data class HourlyForecast(
    val timeMillis: Long,
    val tempC: Double,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val chanceOfRain: Int,
    val precipitationMm: Double? = null,
    val snowfallCm: Double? = null,
    val feelsLikeC: Double? = null,
    val humidity: Int? = null,
    val windKph: Double? = null,
    val windGustKph: Double? = null,
    val windDirectionDeg: Double? = null,
    val uvIndex: Double? = null,
    val cloudCover: Int? = null,
    val cape: Double? = null,
    val lightningPotential: Double? = null,
)

@Keep
data class DailyForecast(
    val dayMillis: Long,
    val highC: Double,
    val lowC: Double,
    val condition: WeatherCondition,
    val chanceOfRain: Int,
    val precipitationMm: Double? = null,
    val precipitationHours: Double? = null,
    val snowfallCm: Double? = null,
    val sunshineSeconds: Double? = null,
    val daylightSeconds: Double? = null,
    val windMaxKph: Double? = null,
    val windGustMaxKph: Double? = null,
    val windDirectionDeg: Double? = null,
    val uvIndex: Double? = null,
    val sunriseMillis: Long? = null,
    val sunsetMillis: Long? = null,
    val nightCondition: WeatherCondition? = null,
)

@Keep
data class MinutelyPrecipitation(val timeMillis: Long, val mm: Double)

// Optional extras; providers fill what they offer and the detail sheet hides the rest.
@Keep
data class WeatherExtras(
    val pressureHpa: Double? = null,
    val visibilityKm: Double? = null,
    val dewPointC: Double? = null,
    val cloudCover: Int? = null,
    val uvIndex: Double? = null,
    val windGustKph: Double? = null,
    val windDirectionDeg: Double? = null,
    val precipitationMm: Double? = null,
    val sunriseMillis: Long? = null,
    val sunsetMillis: Long? = null,
    val moonPhase: Double? = null,
    val snowDepthCm: Double? = null,
    val freezingLevelM: Double? = null,
    val elevationM: Double? = null,
    val minutely: List<MinutelyPrecipitation>? = null,
)

@Keep
data class QuakePoints(
    val latitude: Double,
    val longitude: Double,
    val fromLatitude: Double,
    val fromLongitude: Double,
)

@Keep
data class TsunamiBulletin(
    val evaluation: String,
    val issued: String,
)

@Keep
data class WeatherAlert(
    val id: String,
    val event: String,
    val headline: String,
    val severity: AlertSeverity,
    val description: String,
    val effectiveMillis: Long?,
    val expiresMillis: Long?,
    val source: String? = null,
    private val knownKind: AlertKind? = null,
    private val knownLevel: AlertLevel? = null,
    val occurredMillis: Long? = null,
    val quake: QuakePoints? = null,
    val tsunami: TsunamiBulletin? = null,
    val linked: List<WeatherAlert>? = null,
) {
    val kind: AlertKind
        get() = knownKind ?: AlertKind.fromText(event).takeIf { it != AlertKind.OTHER } ?: AlertKind.fromText(headline)

    val level: AlertLevel
        get() = knownLevel ?: AlertLevel.fromText(headline) ?: AlertLevel.fromText(event) ?: AlertLevel.of(severity)

    val isUrgent: Boolean
        get() = severity.isSevere || level >= AlertLevel.ORANGE

    fun isActive(now: Long): Boolean = expiresMillis == null || expiresMillis > now
}

@Keep
data class WeatherSnapshot(
    val locationName: String,
    val region: String,
    val tempC: Double,
    val feelsLikeC: Double,
    val condition: WeatherCondition,
    val conditionText: String,
    val isDay: Boolean,
    val humidity: Int?,
    val windKph: Double,
    val chanceOfRain: Int?,
    val highC: Double,
    val lowC: Double,
    val hourly: List<HourlyForecast>,
    val alerts: List<WeatherAlert>,
    val updatedAt: Long,
    val providerId: String,
    val extras: WeatherExtras? = null,
    val daily: List<DailyForecast>? = null,
    val zoneId: String? = null,
    // Language of provider wording, persisted with the forecast for offline display.
    val conditionTextLanguage: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val earthquakes: List<WeatherAlert>? = null,
) {
    fun activeAlerts(now: Long = System.currentTimeMillis()): List<WeatherAlert> = alerts.filter { it.isActive(now) }

    fun recentEarthquakes(now: Long = System.currentTimeMillis()): List<WeatherAlert> = earthquakes.orEmpty().filter { it.isActive(now) }

    fun mergedAlerts(hidden: Set<String> = emptySet(), now: Long = System.currentTimeMillis()): List<WeatherAlert> =
        AlertMerge.merge(activeAlerts(now), recentEarthquakes(now).filterNot { it.id in hidden })

    fun upcomingHours(now: Long = System.currentTimeMillis()): List<HourlyForecast> = hourly.filter { it.timeMillis + HOUR_MS > now }

    // Some providers forecast in steps of three hours or more, so an entry lasts until the next one starts.
    private fun forecastIndexAt(now: Long): Int? {
        val index = hourly.indexOfLast { it.timeMillis <= now }.takeIf { it >= 0 } ?: return null
        val start = hourly[index].timeMillis
        val length = when {
            index < hourly.lastIndex -> hourly[index + 1].timeMillis - start
            index > 0 -> start - hourly[index - 1].timeMillis
            else -> HOUR_MS
        }
        return index.takeIf { now < start + length.coerceIn(HOUR_MS, MAX_FORECAST_STEP_MS) }
    }

    private fun forecastAt(now: Long, value: (HourlyForecast) -> Double?): Double? {
        val index = forecastIndexAt(now) ?: return null
        val from = value(hourly[index]) ?: return null
        val next = hourly.getOrNull(index + 1) ?: return from
        val to = value(next) ?: return from
        val progress = (now - hourly[index].timeMillis).toDouble() / (next.timeMillis - hourly[index].timeMillis)
        return from + (to - from) * progress.coerceIn(0.0, 1.0)
    }

    // Starts from the measured value and eases onto the forecast, so an early miss never shows up as a jump.
    private fun projected(now: Long, measured: Double, value: (HourlyForecast) -> Double?): Double? {
        val forecast = forecastAt(now, value) ?: return null
        val miss = forecastAt(updatedAt, value)?.let { measured - it } ?: 0.0
        val remaining = 1.0 - abs(now - updatedAt).toDouble() / BLEND_MS
        return forecast + miss * remaining.coerceIn(0.0, 1.0)
    }

    fun todayHighC(now: Long = System.currentTimeMillis()): Double = todayEntry(now)?.highC ?: highC

    fun todayLowC(now: Long = System.currentTimeMillis()): Double = todayEntry(now)?.lowC ?: lowC

    private fun todayEntry(now: Long): DailyForecast? =
        upcomingDays(now).firstOrNull()?.takeIf { it.dayMillis <= now && updatedAt < it.dayMillis }

    fun upcomingDays(now: Long = System.currentTimeMillis()): List<DailyForecast> = daily.orEmpty().filter { it.dayMillis + DAY_MS > now }

    fun isDayAt(now: Long = System.currentTimeMillis()): Boolean {
        val todayDaily = daily?.firstOrNull { it.dayMillis <= now && it.dayMillis + DAY_MS > now }
        val sunrise = todayDaily?.sunriseMillis ?: extras?.sunriseMillis
        val sunset = todayDaily?.sunsetMillis ?: extras?.sunsetMillis
        if (sunrise != null && sunset != null) {
            val shift = Math.floorDiv(now - sunrise, DAY_MS) * DAY_MS
            val r = sunrise + shift
            val s = sunset + shift
            return now in r..s
        }
        forecastIndexAt(now)?.let { return hourly[it].isDay }
        val zone = zoneId?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()
        val hour = Calendar.getInstance(zone).apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
        return hour in 6..18
    }

    // The last fetched weather moved along its own forecast to another time, or kept as it is where the forecast has no entry.
    fun atTime(now: Long, conditionLabel: (WeatherCondition) -> String): WeatherSnapshot {
        val base = copy(isDay = isDayAt(now), highC = todayHighC(now), lowC = todayLowC(now))
        val entry = forecastIndexAt(now)?.let { hourly[it] } ?: return base
        val temp = projected(now, tempC) { it.tempC } ?: tempC
        val moved = base.copy(
            tempC = temp,
            feelsLikeC = projected(now, feelsLikeC) { it.feelsLikeC } ?: (temp + feelsLikeC - tempC),
        )
        if (abs(now - updatedAt) < MEASURED_FRESH_MS) return moved
        val wind = entry.windKph ?: windKph
        return moved.copy(
            condition = entry.condition,
            conditionText = if (entry.condition == condition) conditionText else conditionLabel(entry.condition),
            humidity = entry.humidity ?: humidity,
            windKph = wind,
            chanceOfRain = entry.chanceOfRain,
            extras = extras?.copy(
                windGustKph = entry.windGustKph ?: extras.windGustKph?.takeIf { it >= wind },
                windDirectionDeg = entry.windDirectionDeg ?: extras.windDirectionDeg,
            ),
        )
    }
}

sealed interface WeatherError {
    data object MissingApiKey : WeatherError
    data object InvalidApiKey : WeatherError
    data object NoLocation : WeatherError
    data object LocationPermission : WeatherError
    data object Network : WeatherError
    data object RateLimited : WeatherError
    data class Unknown(val message: String?) : WeatherError
}

data class WeatherState(
    val snapshot: WeatherSnapshot? = null,
    val loading: Boolean = false,
    val error: WeatherError? = null,
)

private const val HOUR_MS = 60 * 60_000L
private const val DAY_MS = 24 * HOUR_MS
private const val MEASURED_FRESH_MS = 30 * 60_000L
private const val BLEND_MS = 2 * HOUR_MS
private const val MAX_FORECAST_STEP_MS = 6 * HOUR_MS
