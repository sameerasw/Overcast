package com.sameerasw.overcast.weather

import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.OpenMeteoModels
import com.sameerasw.overcast.weather.provider.OpenMeteoProvider
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

// Adds what a source leaves out, never replacing anything it sent. Rain is left alone, since two sources
// disagreeing about it would set off rain alerts the chosen forecast doesn't back up.
object ForecastGaps {
    private const val TIMEOUT_MS = 6_000L
    private const val HOUR_MS = 60 * 60_000L

    private val filler = OpenMeteoProvider()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    suspend fun fill(snapshot: WeatherSnapshot, location: WeatherLocation): WeatherSnapshot {
        if (snapshot.providerId == filler.id && OpenMeteoModels.selected() == null) return snapshot
        // Requests can't be cancelled halfway, so this one runs on its own and a slow one is left behind.
        // The name isn't used, and giving one skips looking it up.
        val request = scope.async { runCatching { filler.fetchModel(location.copy(name = ""), null) }.getOrNull() }
        val other = withTimeoutOrNull(TIMEOUT_MS) { request.await() } ?: return snapshot
        return merge(snapshot, other)
    }

    internal fun merge(snapshot: WeatherSnapshot, other: WeatherSnapshot): WeatherSnapshot {
        val now = snapshot.updatedAt
        val currentHour = snapshot.upcomingHours(now).firstOrNull()?.timeMillis
        val extras = snapshot.extras ?: WeatherExtras()
        return snapshot.copy(
            humidity = snapshot.humidity ?: other.humidity,
            hourly = snapshot.hourly.map { hour ->
                val match = other.hourly.nearest(hour.timeMillis, HOUR_MS / 2) { it.timeMillis }
                // The app prefers the hour's UV over the current one, so a measured value has to win here too.
                val measuredUv = extras.uvIndex.takeIf { hour.timeMillis == currentHour }
                fillHour(hour, match, measuredUv)
            },
            daily = snapshot.daily?.takeIf { it.isNotEmpty() }?.map { day ->
                other.daily.orEmpty().nearest(day.dayMillis, 12 * HOUR_MS - 1) { it.dayMillis }?.let { fillDay(day, it) } ?: day
            } ?: other.daily,
            extras = fillExtras(extras, other, snapshot.windKph, now),
        )
    }

    private fun fillHour(hour: HourlyForecast, other: HourlyForecast?, measuredUv: Double?) = hour.copy(
        feelsLikeC = hour.feelsLikeC ?: other?.feelsLikeC,
        humidity = hour.humidity ?: other?.humidity,
        windKph = hour.windKph ?: other?.windKph,
        windGustKph = hour.windGustKph ?: other?.windGustKph?.takeIf { it >= (hour.windKph ?: 0.0) },
        windDirectionDeg = hour.windDirectionDeg ?: other?.windDirectionDeg,
        uvIndex = hour.uvIndex ?: measuredUv ?: other?.uvIndex,
        cloudCover = hour.cloudCover ?: other?.cloudCover,
    )

    private fun fillDay(day: DailyForecast, other: DailyForecast) = day.copy(
        sunshineSeconds = day.sunshineSeconds ?: other.sunshineSeconds,
        daylightSeconds = day.daylightSeconds ?: other.daylightSeconds,
        windMaxKph = day.windMaxKph ?: other.windMaxKph,
        windGustMaxKph = day.windGustMaxKph ?: other.windGustMaxKph?.takeIf { it >= (day.windMaxKph ?: 0.0) },
        windDirectionDeg = day.windDirectionDeg ?: other.windDirectionDeg,
        uvIndex = day.uvIndex ?: other.uvIndex,
        sunriseMillis = day.sunriseMillis ?: other.sunriseMillis,
        sunsetMillis = day.sunsetMillis ?: other.sunsetMillis,
    )

    private fun fillExtras(extras: WeatherExtras, snapshot: WeatherSnapshot, windKph: Double, now: Long): WeatherExtras {
        val other = snapshot.extras ?: return extras
        return extras.copy(
            pressureHpa = extras.pressureHpa ?: other.pressureHpa,
            visibilityKm = extras.visibilityKm ?: other.visibilityKm,
            dewPointC = extras.dewPointC ?: other.dewPointC,
            cloudCover = extras.cloudCover ?: other.cloudCover,
            uvIndex = extras.uvIndex ?: snapshot.upcomingHours(now).firstOrNull()?.uvIndex ?: other.uvIndex,
            windGustKph = extras.windGustKph ?: other.windGustKph?.takeIf { it >= windKph },
            windDirectionDeg = extras.windDirectionDeg ?: other.windDirectionDeg,
            sunriseMillis = extras.sunriseMillis ?: other.sunriseMillis,
            sunsetMillis = extras.sunsetMillis ?: other.sunsetMillis,
            moonPhase = extras.moonPhase ?: other.moonPhase,
            snowDepthCm = extras.snowDepthCm ?: other.snowDepthCm,
            freezingLevelM = extras.freezingLevelM ?: other.freezingLevelM,
        )
    }

    private fun <T> List<T>.nearest(time: Long, within: Long, timeOf: (T) -> Long): T? =
        minByOrNull { abs(timeOf(it) - time) }?.takeIf { abs(timeOf(it) - time) <= within }
}
