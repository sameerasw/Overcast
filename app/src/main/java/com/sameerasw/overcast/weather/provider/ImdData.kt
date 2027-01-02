package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class ImdStation(val code: String, val latitude: Double, val longitude: Double) {
    // Only stations with a WMO number send current weather. India's start with 42 or 43.
    val reportsWeather: Boolean get() = code.length == 5 && (code.startsWith("42") || code.startsWith("43"))

    fun distanceKm(location: WeatherLocation): Double {
        val dLat = Math.toRadians(location.latitude - latitude)
        val dLon = Math.toRadians(location.longitude - longitude)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(latitude)) * cos(Math.toRadians(location.latitude)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
    }

    private companion object {
        const val EARTH_RADIUS_KM = 6371.0
    }
}

internal data class ImdDay(val date: LocalDate, val highC: Double, val lowC: Double, val condition: WeatherCondition)

internal data class ImdObservation(
    val tempC: Double,
    val humidity: Int?,
    val windKph: Double?,
    val windDirectionDeg: Double?,
    val pressureHpa: Double?,
    val condition: WeatherCondition?,
)

internal object ImdData {
    const val INVALID_RESPONSE = "Not JSON"
    private const val MAX_AGE_MS = 2 * 60 * 60_000L
    private const val CLOCK_SKEW_MS = 15 * 60_000L
    private val INDIA: ZoneId = ZoneId.of("Asia/Kolkata")

    fun errorIn(body: String): String? = try {
        if (body.trimStart().startsWith("[")) null else JSONObject(body).text("error")
    } catch (_: JSONException) {
        INVALID_RESPONSE
    }

    fun parseStations(body: String): List<ImdStation> = rows(body).mapNotNull { row ->
        ImdStation(
            code = row.text("Station_Code") ?: return@mapNotNull null,
            latitude = row.number("Latitude") ?: return@mapNotNull null,
            longitude = row.number("Longitude") ?: return@mapNotNull null,
        )
    }

    fun parseDays(body: String, code: String): List<ImdDay> {
        val row = rows(body).firstOrNull { it.text("Station_Code") == code } ?: return emptyList()
        val first = date(row.text("Date")) ?: return emptyList()
        return (0L..6L).mapNotNull { offset ->
            val prefix = if (offset == 0L) "Todays_Forecast" else "Day_${offset + 1}"
            val text = row.text(if (offset == 0L) prefix else "${prefix}_Forecast") ?: return@mapNotNull null
            val high = row.number("${prefix}_Max_Temp") ?: return@mapNotNull null
            val low = row.number("${prefix}_Min_temp") ?: return@mapNotNull null
            if (low > high) null else ImdDay(first.plusDays(offset), high, low, conditionFor(text))
        }
    }

    fun parseObservation(body: String, code: String, now: Long): ImdObservation? {
        val row = rows(body).firstOrNull { it.text("Station Id") == code } ?: return null
        val day = date(row.text("Date of Observation")) ?: return null
        val time = time(row.text("Time of Observation")) ?: return null
        val age = now - day.atTime(time).toInstant(ZoneOffset.UTC).toEpochMilli()
        if (age !in -CLOCK_SKEW_MS..MAX_AGE_MS) return null
        return ImdObservation(
            tempC = row.number("Temperature") ?: return null,
            humidity = row.number("Humidity")?.toInt()?.takeIf { it in 1..100 },
            windKph = row.number("Wind Speed"),
            windDirectionDeg = row.number("Wind Direction")?.takeIf { it > 0 },
            pressureHpa = row.number("M.S.L.P")?.takeIf { it > 0 },
            condition = conditionFor(row.number("Weather Code")?.toInt(), row.number("Nebulosity")?.toInt()),
        )
    }

    // Null when none of the days line up, such as when a station stopped updating.
    fun withDays(base: WeatherSnapshot, days: List<ImdDay>): WeatherSnapshot? {
        val byDate = days.associateBy { it.date }
        val today = byDate[dateOf(base.updatedAt)] ?: return null
        return base.copy(
            highC = maxOf(today.highC, base.tempC),
            lowC = minOf(today.lowC, base.tempC),
            daily = base.daily?.map { day ->
                val match = byDate[dateOf(day.dayMillis)] ?: return@map day
                day.copy(
                    highC = match.highC,
                    lowC = match.lowC,
                    condition = match.condition.takeIf { it != WeatherCondition.UNKNOWN } ?: day.condition,
                )
            },
        )
    }

    fun withObservation(base: WeatherSnapshot, observed: ImdObservation?, label: (WeatherCondition) -> String): WeatherSnapshot {
        if (observed == null) return base
        val extras = base.extras ?: WeatherExtras()
        val condition = observed.condition ?: base.condition
        return base.copy(
            tempC = observed.tempC,
            feelsLikeC = base.feelsLikeC + observed.tempC - base.tempC,
            condition = condition,
            conditionText = if (condition == base.condition) base.conditionText else label(condition),
            humidity = observed.humidity ?: base.humidity,
            windKph = observed.windKph ?: base.windKph,
            highC = maxOf(base.highC, observed.tempC),
            lowC = minOf(base.lowC, observed.tempC),
            extras = extras.copy(
                windDirectionDeg = observed.windDirectionDeg ?: extras.windDirectionDeg,
                pressureHpa = observed.pressureHpa ?: extras.pressureHpa,
            ),
        )
    }

    fun conditionFor(text: String): WeatherCondition {
        val s = text.lowercase(Locale.ROOT)
        // Most rain forecasts add "or thunderstorm", so only the ones that lead with it count.
        val possibleThunder = Regex("\\bor thunder").containsMatchIn(s)
        return when {
            "hail" in s && "rain" !in s -> WeatherCondition.HAIL
            "sleet" in s || "snow" in s && "rain" in s -> WeatherCondition.SLEET
            "snow" in s -> WeatherCondition.SNOW
            "heavy rain" in s -> WeatherCondition.HEAVY_RAIN
            "thunder" in s && !possibleThunder && "thundershower" !in s || Regex("\\bts\\b").containsMatchIn(s) -> WeatherCondition.THUNDERSTORM
            "drizzle" in s -> WeatherCondition.DRIZZLE
            "rain" in s || "shower" in s -> WeatherCondition.RAIN
            "thunder" in s -> WeatherCondition.THUNDERSTORM
            "fog" in s || "mist" in s || "haze" in s || "dust" in s || "smoke" in s -> WeatherCondition.FOG
            "partly" in s -> WeatherCondition.PARTLY_CLOUDY
            "cloudy" in s || "overcast" in s -> WeatherCondition.CLOUDY
            "clear" in s || "sunny" in s -> WeatherCondition.CLEAR
            else -> WeatherCondition.UNKNOWN
        }
    }

    // WMO present weather codes, then cloud cover in eighths when nothing is falling.
    fun conditionFor(code: Int?, cloudEighths: Int?): WeatherCondition? = when (code) {
        4, 5, 6, 7, 8, 9, 10, 11, 12, in 30..35, in 40..49 -> WeatherCondition.FOG
        17, 95, 97, 98 -> WeatherCondition.THUNDERSTORM
        in 50..55, 58 -> WeatherCondition.DRIZZLE
        56, 57, 66, 67, 68, 69, 79, 83, 84, 87, 88, 93, 94 -> WeatherCondition.SLEET
        59, 60, 61, 62, 63, 80, 81, 91, 92 -> WeatherCondition.RAIN
        64, 65, 82 -> WeatherCondition.HEAVY_RAIN
        in 36..39, in 70..78, 85, 86 -> WeatherCondition.SNOW
        89, 90, 96, 99 -> WeatherCondition.HAIL
        else -> when (cloudEighths) {
            0, 1 -> WeatherCondition.CLEAR
            in 2..5 -> WeatherCondition.PARTLY_CLOUDY
            in 6..8 -> WeatherCondition.CLOUDY
            else -> null
        }
    }

    private fun rows(body: String): List<JSONObject> = try {
        val array = if (body.trimStart().startsWith("[")) {
            JSONArray(body)
        } else {
            val json = JSONObject(body)
            json.optJSONArray("data") ?: JSONArray().put(json.optJSONObject("data") ?: json)
        }
        (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    } catch (e: JSONException) {
        throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
    }

    private fun JSONObject.text(name: String): String? =
        if (isNull(name)) null else optString(name).trim().takeUnless { it.isEmpty() || it.equals("NA", ignoreCase = true) }

    private fun JSONObject.number(name: String): Double? = text(name)?.toDoubleOrNull()?.takeIf { it.isFinite() }

    private fun date(value: String?): LocalDate? = try {
        value?.let { LocalDate.parse(it) }
    } catch (_: DateTimeParseException) {
        null
    }

    // The reference doesn't say how the hour is written, so "3", "03", "0300", "03:00" and "03:00:00" all work.
    private fun time(value: String?): LocalTime? {
        val text = value?.uppercase(Locale.ROOT)?.removeSuffix("UTC")?.trim() ?: return null
        val match = Regex("(\\d{1,2})(?::?(\\d{2}))?(?::\\d{2})?").matchEntire(text) ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
        return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    }

    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(INDIA).toLocalDate()
}
