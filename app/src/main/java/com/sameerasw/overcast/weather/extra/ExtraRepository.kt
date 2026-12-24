package com.sameerasw.overcast.weather.extra

import com.sameerasw.overcast.weather.WeatherTime
import android.content.Context
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.alerts.ConditionHour
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt
import org.json.JSONObject

data class MarineData(
    val waveHeightM: Double?,
    val waveDirectionDeg: Double?,
    val wavePeriodS: Double?,
    val swellHeightM: Double?,
    val seaTemperatureC: Double?,
)

data class RiverData(val todayM3s: Double, val peakM3s: Double, val peakDayMillis: Long)

enum class ForecastConfidence { HIGH, MEDIUM, LOW }

data class HistoryDay(
    val dayMillis: Long,
    val highC: Double,
    val normalHighC: Double?,
    val lowC: Double? = null,
    val precipitationMm: Double? = null,
)

data class InsightData(val normalHighC: Double?, val confidence: ForecastConfidence?)

object ExtraRepository {
    private const val CACHE_MS = 60 * 60_000L
    // Below this the "river" is usually a ditch in the model grid, so the card would be noise.
    private const val MIN_RIVER_M3S = 10.0
    private const val NORMAL_YEARS = 10
    private const val NORMAL_WINDOW_DAYS = 7
    private const val HISTORY_DAYS = 30
    private const val OUTLOOK_DAYS = 30
    private const val REGULAR_FORECAST_DAYS = 16
    private const val DAY_FIELDS = "temperature_2m_max,temperature_2m_min,precipitation_sum"

    private class Entry<T>(val key: String, val at: Long, val value: T)

    @Volatile private var marineCache: Entry<MarineData?>? = null
    @Volatile private var riverCache: Entry<RiverData?>? = null
    @Volatile private var confidenceCache: Entry<ForecastConfidence?>? = null
    @Volatile private var normalsCache: Entry<Map<Int, Double>>? = null
    @Volatile private var historyCache: Entry<List<HistoryDay>?>? = null
    @Volatile private var outlookCache: Entry<List<HistoryDay>?>? = null

    private fun key(loc: WeatherLocation) = "%.2f,%.2f".format(Locale.US, loc.latitude, loc.longitude)

    private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WeatherTime.timeZone }

    private inline fun <T> cached(entry: Entry<T>?, key: String, maxAge: Long): Entry<T>? =
        entry?.takeIf { it.key == key && System.currentTimeMillis() - it.at < maxAge }

    suspend fun marine(context: Context): MarineData? {
        val loc = WeatherRepository.lastKnownLocation(context) ?: return null
        val key = key(loc)
        cached(marineCache, key, CACHE_MS)?.let { return it.value }
        val current = JSONObject(
            ProviderHttp.get(
                "https://marine-api.open-meteo.com/v1/marine?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                    "&current=wave_height,wave_direction,wave_period,swell_wave_height,sea_surface_temperature",
            ),
        ).optJSONObject("current")
        fun number(name: String) = current?.optDouble(name)?.takeIf { !it.isNaN() }
        val data = MarineData(number("wave_height"), number("wave_direction"), number("wave_period"), number("swell_wave_height"), number("sea_surface_temperature"))
            .takeIf { it.waveHeightM != null || it.seaTemperatureC != null }
        marineCache = Entry(key, System.currentTimeMillis(), data)
        return data
    }

    suspend fun river(context: Context): RiverData? {
        val loc = WeatherRepository.lastKnownLocation(context) ?: return null
        val key = key(loc)
        cached(riverCache, key, CACHE_MS * 6)?.let { return it.value }
        val daily = JSONObject(
            ProviderHttp.get(
                "https://flood-api.open-meteo.com/v1/flood?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                    "&daily=river_discharge&forecast_days=7&timeformat=unixtime",
            ),
        ).optJSONObject("daily")
        val times = daily?.optJSONArray("time")
        val values = daily?.optJSONArray("river_discharge")
        val data = if (times == null || values == null || values.length() == 0 || values.isNull(0)) {
            null
        } else {
            val points = (0 until values.length()).filter { !values.isNull(it) }.map { times.getLong(it) * 1000L to values.getDouble(it) }
            val peak = points.maxBy { it.second }
            RiverData(points.first().second, peak.second, peak.first).takeIf { peak.second >= MIN_RIVER_M3S }
        }
        riverCache = Entry(key, System.currentTimeMillis(), data)
        return data
    }

    // For sources whose hourly forecast leaves wind or UV out.
    suspend fun windAndUv(location: WeatherLocation): List<ConditionHour> {
        val hourly = JSONObject(
            ProviderHttp.get(
                "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}" +
                    "&hourly=wind_gusts_10m,uv_index&forecast_hours=24&timeformat=unixtime&timezone=auto",
            ),
        ).optJSONObject("hourly")
        val times = hourly?.optJSONArray("time") ?: return emptyList()
        fun number(name: String, index: Int) = hourly.optJSONArray(name)?.takeIf { !it.isNull(index) }?.getDouble(index)
        return (0 until times.length()).map {
            ConditionHour(times.getLong(it) * 1000L, gustKph = number("wind_gusts_10m", it), uvIndex = number("uv_index", it))
        }
    }

    suspend fun insights(context: Context): InsightData? {
        val loc = WeatherRepository.lastKnownLocation(context) ?: return null
        val normal = runCatching { normalHigh(loc) }.getOrNull()
        val confidence = runCatching { confidence(loc) }.getOrNull()
        return InsightData(normal, confidence).takeIf { normal != null || confidence != null }
    }

    // Mean daily high for every day of the year over the last decade of ERA5 reanalysis, smoothed over a two-week window.
    private suspend fun normals(loc: WeatherLocation): Map<Int, Double> {
        val today = WeatherTime.calendar()
        val key = key(loc) + ":" + today.get(Calendar.DAY_OF_YEAR)
        cached(normalsCache, key, CACHE_MS * 24)?.let { return it.value }
        val format = dateFormat()
        val end = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -NORMAL_WINDOW_DAYS - 7) }
        val start = (today.clone() as Calendar).apply { add(Calendar.YEAR, -NORMAL_YEARS) }
        val daily = JSONObject(
            ProviderHttp.get(
                "https://archive-api.open-meteo.com/v1/archive?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                    "&start_date=${format.format(start.time)}&end_date=${format.format(end.time)}&daily=temperature_2m_max&timezone=auto",
            ),
        ).optJSONObject("daily")
        val dates = daily?.optJSONArray("time")
        val highs = daily?.optJSONArray("temperature_2m_max")
        val byDay = HashMap<Int, MutableList<Double>>()
        if (dates != null && highs != null) {
            val cal = WeatherTime.calendar()
            for (i in 0 until dates.length()) {
                if (highs.isNull(i)) continue
                cal.time = format.parse(dates.getString(i)) ?: continue
                byDay.getOrPut(cal.get(Calendar.DAY_OF_YEAR)) { mutableListOf() } += highs.getDouble(i)
            }
        }
        val result = (1..366).associateWith { day ->
            val values = (-NORMAL_WINDOW_DAYS..NORMAL_WINDOW_DAYS).flatMap { offset ->
                byDay[((day - 1 + offset + 366) % 366) + 1].orEmpty()
            }
            if (values.size >= NORMAL_YEARS) values.average() else Double.NaN
        }.filterValues { !it.isNaN() }
        normalsCache = Entry(key, System.currentTimeMillis(), result)
        return result
    }

    private suspend fun normalHigh(loc: WeatherLocation): Double? =
        normals(loc)[WeatherTime.calendar().get(Calendar.DAY_OF_YEAR)]

    suspend fun recentVsNormal(context: Context): List<HistoryDay>? {
        val loc = WeatherRepository.lastKnownLocation(context) ?: return null
        val key = key(loc)
        cached(historyCache, key, CACHE_MS * 6)?.let { return it.value }
        val normals = runCatching { normals(loc) }.getOrDefault(emptyMap())
        val daily = JSONObject(
            ProviderHttp.get(
                "https://api.open-meteo.com/v1/forecast?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                    "&daily=$DAY_FIELDS&past_days=$HISTORY_DAYS&forecast_days=1&timezone=auto",
            ),
        ).optJSONObject("daily")
        val result = parseDays(daily, normals).takeIf { it.size >= 7 }
        if (result != null) historyCache = Entry(key, System.currentTimeMillis(), result)
        return result
    }

    // Dates rather than unixtime: Open-Meteo applies today's UTC offset to every day, which lands on the wrong date across a DST change.
    private fun parseDays(daily: JSONObject?, normals: Map<Int, Double>): List<HistoryDay> {
        val dates = daily?.optJSONArray("time") ?: return emptyList()
        val highs = daily.optJSONArray("temperature_2m_max") ?: return emptyList()
        val lows = daily.optJSONArray("temperature_2m_min")
        val rains = daily.optJSONArray("precipitation_sum")
        val format = dateFormat()
        val cal = WeatherTime.calendar()
        return (0 until dates.length()).filter { !highs.isNull(it) }.mapNotNull { i ->
            val date = format.parse(dates.getString(i)) ?: return@mapNotNull null
            cal.time = date
            HistoryDay(
                dayMillis = date.time,
                highC = highs.getDouble(i),
                normalHighC = normals[cal.get(Calendar.DAY_OF_YEAR)],
                lowC = lows?.takeIf { !it.isNull(i) }?.getDouble(i),
                precipitationMm = rains?.takeIf { !it.isNull(i) }?.getDouble(i),
            )
        }
    }

    suspend fun outlook(context: Context): List<HistoryDay>? {
        val loc = WeatherRepository.lastKnownLocation(context) ?: return null
        val format = dateFormat()
        val provided = WeatherRepository.state.value.snapshot?.daily.orEmpty().associateBy { format.format(Date(it.dayMillis)) }
        return modelOutlook(loc)?.map { day ->
            val own = provided[format.format(Date(day.dayMillis))] ?: return@map day
            day.copy(highC = own.highC, lowC = own.lowC, precipitationMm = own.precipitationMm ?: day.precipitationMm)
        }
    }

    // The regular forecast ends at 16 days, so the ECMWF ensemble mean fills in the rest.
    private suspend fun modelOutlook(loc: WeatherLocation): List<HistoryDay>? {
        val key = key(loc) + ":" + WeatherTime.calendar().get(Calendar.DAY_OF_YEAR)
        cached(outlookCache, key, CACHE_MS * 6)?.let { return it.value }
        val normals = runCatching { normals(loc) }.getOrDefault(emptyMap())
        val query = "latitude=${loc.latitude}&longitude=${loc.longitude}&daily=$DAY_FIELDS&timezone=auto"
        val extended = JSONObject(
            ProviderHttp.get(
                "https://seasonal-api.open-meteo.com/v1/seasonal?$query" +
                    "&models=ecmwf_seasonal_ensemble_mean_seamless&forecast_days=$OUTLOOK_DAYS",
            ),
        ).optJSONObject("daily")
        val regular = runCatching {
            JSONObject(ProviderHttp.get("https://api.open-meteo.com/v1/forecast?$query&forecast_days=$REGULAR_FORECAST_DAYS")).optJSONObject("daily")
        }.getOrNull()
        val nearer = parseDays(regular, normals).associateBy { it.dayMillis }
        val result = parseDays(extended, normals).map { nearer[it.dayMillis] ?: it }.takeIf { it.size >= 7 }
        if (result != null && regular != null) outlookCache = Entry(key, System.currentTimeMillis(), result)
        return result
    }

    // Spread of tomorrow's high across the ICON ensemble members: tight agreement means a dependable forecast.
    private suspend fun confidence(loc: WeatherLocation): ForecastConfidence? {
        val key = key(loc)
        cached(confidenceCache, key, CACHE_MS * 3)?.let { return it.value }
        val daily = JSONObject(
            ProviderHttp.get(
                "https://ensemble-api.open-meteo.com/v1/ensemble?latitude=${loc.latitude}&longitude=${loc.longitude}" +
                    "&models=icon_seamless&daily=temperature_2m_max&forecast_days=3",
            ),
        ).optJSONObject("daily")
        val members = daily?.keys()?.asSequence()
            ?.filter { it.startsWith("temperature_2m_max") }
            ?.mapNotNull { daily.optJSONArray(it)?.takeIf { arr -> arr.length() > 1 && !arr.isNull(1) }?.getDouble(1) }
            ?.toList()
            .orEmpty()
        val result = if (members.size < 5) {
            null
        } else {
            val mean = members.average()
            val spread = sqrt(members.sumOf { (it - mean) * (it - mean) } / members.size)
            when {
                spread < 1.5 -> ForecastConfidence.HIGH
                spread < 3.0 -> ForecastConfidence.MEDIUM
                else -> ForecastConfidence.LOW
            }
        }
        confidenceCache = Entry(key, System.currentTimeMillis(), result)
        return result
    }
}
