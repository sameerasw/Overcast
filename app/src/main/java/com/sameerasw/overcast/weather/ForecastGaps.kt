package com.sameerasw.overcast.weather

import android.content.Context
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.ImdProvider
import com.sameerasw.overcast.weather.provider.OpenMeteoModels
import com.sameerasw.overcast.weather.provider.OpenMeteoProvider
import com.sameerasw.overcast.weather.provider.WeatherProviders
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull

// Adds what a source leaves out, never replacing anything it sent. Rain is left alone, since two sources
// disagreeing about it would set off rain alerts the chosen forecast doesn't back up.
object ForecastGaps {
    private const val SOURCE_TIMEOUT_MS = 4_000L
    private const val TOTAL_TIMEOUT_MS = 10_000L
    private const val HOUR_MS = 60 * 60_000L
    private val OPEN_METEO_BASED = setOf("imgw", ImdProvider.ID)

    private val openMeteo = OpenMeteoProvider()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    suspend fun fill(context: Context, snapshot: WeatherSnapshot, location: WeatherLocation): WeatherSnapshot {
        val settings = SettingsRepository(context)
        // The name isn't used, and giving one skips looking it up.
        val spot = location.copy(name = "")
        val automatic: (suspend () -> WeatherSnapshot)? =
            if (snapshot.providerId == openMeteo.id && OpenMeteoModels.selected() == null) null else ({ openMeteo.fetchModel(spot, null) })
        // Free sources go before the user's own keys. IMGW and IMD fill theirs from Open-Meteo, and sources with a tight daily limit are spared.
        val backups = WeatherProviders.all
            .filter { it.id != snapshot.providerId && it.id != openMeteo.id && it.id !in OPEN_METEO_BASED && it.minRefreshMinutes == 0 && it.covers(location) }
            .sortedBy { it.requiresApiKey }
            .mapNotNull { provider ->
                val key = settings.getWeatherApiKey(provider.id)
                if (provider.requiresApiKey && key == null) null else suspend { provider.fetch(spot, key) }
            }
        return fillFrom(snapshot, automatic, backups)
    }

    internal suspend fun fillFrom(
        snapshot: WeatherSnapshot,
        first: (suspend () -> WeatherSnapshot)?,
        backups: List<suspend () -> WeatherSnapshot>,
    ): WeatherSnapshot {
        var filled = snapshot
        withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
            first?.let { source -> request(source)?.let { filled = merge(filled, it) } }
            for (source in backups) {
                if (!hasGaps(filled)) break
                request(source)?.let { filled = merge(filled, it) }
            }
        }
        return filled
    }

    // Requests can't be cancelled halfway, so they run on their own and a slow one is left behind.
    private suspend fun request(source: suspend () -> WeatherSnapshot): WeatherSnapshot? {
        val answer = scope.async { runCatching { source() }.getOrNull() }
        return withTimeoutOrNull(SOURCE_TIMEOUT_MS) { answer.await() }
    }

    // Only what most sources offer, so a rarer value never costs a request to every one of them.
    private fun hasGaps(snapshot: WeatherSnapshot): Boolean {
        val extras = snapshot.extras ?: return true
        return snapshot.humidity == null || snapshot.daily.isNullOrEmpty() ||
            listOf(
                extras.uvIndex,
                extras.pressureHpa,
                extras.visibilityKm,
                extras.dewPointC,
                extras.cloudCover,
                extras.windDirectionDeg,
                extras.sunriseMillis,
                extras.sunsetMillis,
            ).any { it == null }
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
        nightCondition = day.nightCondition ?: other.nightCondition,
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
            elevationM = extras.elevationM ?: other.elevationM,
        )
    }

    private fun <T> List<T>.nearest(time: Long, within: Long, timeOf: (T) -> Long): T? =
        minByOrNull { abs(timeOf(it) - time) }?.takeIf { abs(timeOf(it) - time) <= within }
}
