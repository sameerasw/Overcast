package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.MoonPhase
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

class WeatherChannelProvider : WeatherProvider {
    override val id = "twc"
    override val displayName = "The Weather Channel"
    override val requiresApiKey = true
    override val signupUrl = "https://www.wunderground.com/member/api-keys"
    override val descriptionRes = R.string.provider_about_twc

    override suspend fun fetch(location: WeatherLocation, apiKey: String?): WeatherSnapshot {
        val key = requireKey(apiKey)
        return try {
            val daily = JSONObject(get("v3/wx/forecast/daily/5day", location, key))
            // Station-owner keys only cover the daily forecast, so the rest is filled from it when refused.
            val current = optional { JSONObject(get("v3/wx/observations/current", location, key)) }
            val hourly = optional { JSONObject(get("v3/wx/forecast/hourly/2day", location, key)) }
            val place = location.name?.let { it to "" } ?: ProviderHttp.reverseGeocode(location.latitude, location.longitude)
            parse(place, current, hourly, daily)
        } catch (e: JSONException) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
        }
    }

    override suspend fun searchCities(query: String, apiKey: String?): List<CityResult> = ProviderHttp.searchCities(query)

    private suspend fun get(path: String, location: WeatherLocation, key: String): String =
        ProviderHttp.get("$BASE_URL/$path?geocode=${location.query}&units=m&language=en-US&format=json&apiKey=${ProviderHttp.encode(key)}")

    private inline fun <T> optional(block: () -> T): T? = try {
        block()
    } catch (e: WeatherProviderException) {
        if (e.reason == WeatherProviderException.Reason.NETWORK || e.reason == WeatherProviderException.Reason.RATE_LIMITED) throw e
        null
    } catch (_: JSONException) {
        null
    }

    private fun requireKey(apiKey: String?): String {
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty()) throw WeatherProviderException(WeatherProviderException.Reason.INVALID_KEY)
        return key
    }

    private fun parse(place: Pair<String, String>?, current: JSONObject?, hourlyJson: JSONObject?, dailyJson: JSONObject): WeatherSnapshot {
        val now = System.currentTimeMillis()
        val days = parseDaily(dailyJson)
        if (days.isEmpty()) throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, "No daily forecast")
        val parts = dailyJson.optJSONArray("daypart")?.optJSONObject(0)
        val hourly = hourlyJson?.let(::parseHourly).orEmpty()
        val nextHour = hourly.firstOrNull { it.timeMillis + HOUR_MS > now }
        val part = firstPart(parts)

        val tempC = current.num("temperature") ?: nextHour?.tempC ?: parts?.optJSONArray("temperature").num(part) ?: days.first().highC
        val condition = current.int("iconCode")?.let(::conditionFor)
            ?: nextHour?.condition
            ?: conditionFor(parts?.optJSONArray("iconCode").int(part))
        val isDay = (current?.optString("dayOrNight") ?: parts?.optJSONArray("dayOrNight")?.optString(part))?.let { it != "N" } ?: nextHour?.isDay ?: true
        val phrase = current?.optString("wxPhraseLong")?.takeIf { it.isNotBlank() }
            ?: parts?.optJSONArray("wxPhraseLong")?.optString(part)?.takeIf { it.isNotBlank() && it != "null" }
            .orEmpty()

        return WeatherSnapshot(
            locationName = place?.first.orEmpty(),
            region = place?.second.orEmpty(),
            tempC = tempC,
            feelsLikeC = current.num("temperatureFeelsLike") ?: nextHour?.feelsLikeC ?: tempC,
            condition = condition,
            conditionText = phrase,
            isDay = isDay,
            humidity = current.int("relativeHumidity") ?: nextHour?.humidity ?: parts?.optJSONArray("relativeHumidity").int(part),
            windKph = current.num("windSpeed") ?: nextHour?.windKph ?: parts?.optJSONArray("windSpeed").num(part) ?: 0.0,
            chanceOfRain = days.first().chanceOfRain,
            highC = days.first().highC,
            lowC = days.first().lowC,
            hourly = hourly,
            alerts = emptyList(),
            updatedAt = now,
            providerId = id,
            extras = WeatherExtras(
                pressureHpa = current.num("pressureMeanSeaLevel"),
                visibilityKm = current.num("visibility"),
                dewPointC = current.num("temperatureDewPoint"),
                cloudCover = nextHour?.cloudCover ?: parts?.optJSONArray("cloudCover").int(part),
                uvIndex = current.num("uvIndex") ?: nextHour?.uvIndex ?: days.first().uvIndex,
                windGustKph = current.num("windGust") ?: nextHour?.windGustKph,
                windDirectionDeg = current.num("windDirection") ?: nextHour?.windDirectionDeg ?: parts?.optJSONArray("windDirection").num(part),
                precipitationMm = current.num("precip1Hour"),
                sunriseMillis = days.first().sunriseMillis,
                sunsetMillis = days.first().sunsetMillis,
                moonPhase = dailyJson.optJSONArray("moonPhaseDay").num(0)?.let { MoonPhase.fromAgeDays(it) },
            ),
            daily = days,
        )
    }

    private fun parseDaily(json: JSONObject): List<DailyForecast> {
        val times = json.optJSONArray("validTimeLocal") ?: return emptyList()
        val parts = json.optJSONArray("daypart")?.optJSONObject(0)
        val maxes = json.optJSONArray("calendarDayTemperatureMax") ?: json.optJSONArray("temperatureMax")
        val mins = json.optJSONArray("calendarDayTemperatureMin") ?: json.optJSONArray("temperatureMin")
        return (0 until times.length()).mapNotNull { i ->
            val dayMillis = localMidnight(times.optString(i)) ?: return@mapNotNull null
            val high = maxes.num(i) ?: return@mapNotNull null
            val low = mins.num(i) ?: return@mapNotNull null
            val day = i * 2
            val night = day + 1
            val icons = parts?.optJSONArray("iconCode")
            val chances = parts?.optJSONArray("precipChance")
            DailyForecast(
                dayMillis = dayMillis,
                highC = high,
                lowC = low,
                condition = conditionFor(icons.int(day) ?: icons.int(night)),
                chanceOfRain = maxOf(chances.int(day) ?: 0, chances.int(night) ?: 0),
                precipitationMm = json.optJSONArray("qpf").num(i),
                snowfallCm = json.optJSONArray("qpfSnow").num(i),
                windMaxKph = listOfNotNull(parts?.optJSONArray("windSpeed").num(day), parts?.optJSONArray("windSpeed").num(night)).maxOrNull(),
                windDirectionDeg = parts?.optJSONArray("windDirection").num(day) ?: parts?.optJSONArray("windDirection").num(night),
                uvIndex = parts?.optJSONArray("uvIndex").num(day) ?: parts?.optJSONArray("uvIndex").num(night),
                sunriseMillis = json.optJSONArray("sunriseTimeUtc").long(i)?.times(1000L),
                sunsetMillis = json.optJSONArray("sunsetTimeUtc").long(i)?.times(1000L),
                nightCondition = icons.int(night)?.let(::conditionFor),
            )
        }
    }

    private fun parseHourly(json: JSONObject): List<HourlyForecast> {
        val times = json.optJSONArray("validTimeUtc") ?: return emptyList()
        val temps = json.optJSONArray("temperature")
        return (0 until times.length()).mapNotNull { i ->
            val time = times.long(i) ?: return@mapNotNull null
            val temp = temps.num(i) ?: return@mapNotNull null
            HourlyForecast(
                timeMillis = time * 1000L,
                tempC = temp,
                condition = conditionFor(json.optJSONArray("iconCode").int(i)),
                isDay = json.optJSONArray("dayOrNight")?.optString(i) != "N",
                chanceOfRain = json.optJSONArray("precipChance").int(i) ?: 0,
                precipitationMm = json.optJSONArray("qpf").num(i),
                snowfallCm = json.optJSONArray("qpfSnow").num(i),
                feelsLikeC = json.optJSONArray("temperatureFeelsLike").num(i),
                humidity = json.optJSONArray("relativeHumidity").int(i),
                windKph = json.optJSONArray("windSpeed").num(i),
                windGustKph = json.optJSONArray("windGust").num(i),
                windDirectionDeg = json.optJSONArray("windDirection").num(i),
                uvIndex = json.optJSONArray("uvIndex").num(i),
                cloudCover = json.optJSONArray("cloudCover").int(i),
            )
        }
    }

    // Today's daytime half is null once the afternoon has passed, so the first filled daypart is the current one.
    private fun firstPart(parts: JSONObject?): Int {
        val icons = parts?.optJSONArray("iconCode") ?: return 0
        return (0 until icons.length()).firstOrNull { !icons.isNull(it) } ?: 0
    }

    private fun localMidnight(stamp: String): Long? = runCatching {
        val local = OffsetDateTime.parse(stamp, LOCAL_TIME)
        local.toLocalDate().atStartOfDay().atOffset(local.offset).toInstant().toEpochMilli()
    }.getOrNull()

    private fun JSONArray?.num(i: Int): Double? =
        this?.takeIf { i in 0 until it.length() && !it.isNull(i) }?.optDouble(i)?.takeUnless { it.isNaN() }

    private fun JSONArray?.int(i: Int): Int? = num(i)?.toInt()

    private fun JSONArray?.long(i: Int): Long? = num(i)?.toLong()

    private fun JSONObject?.num(name: String): Double? =
        this?.takeIf { it.has(name) && !it.isNull(name) }?.optDouble(name)?.takeUnless { it.isNaN() }

    private fun JSONObject?.int(name: String): Int? = num(name)?.toInt()

    private fun conditionFor(icon: Int?): WeatherCondition = when (icon) {
        0, 1, 2, 3, 4, 37, 38, 47 -> WeatherCondition.THUNDERSTORM
        5, 6, 7, 10, 18 -> WeatherCondition.SLEET
        8, 9 -> WeatherCondition.DRIZZLE
        11, 12, 39, 45 -> WeatherCondition.RAIN
        40 -> WeatherCondition.HEAVY_RAIN
        13, 14, 15, 16, 25, 41, 42, 43, 46 -> WeatherCondition.SNOW
        17, 35 -> WeatherCondition.HAIL
        19, 20, 21, 22 -> WeatherCondition.FOG
        23, 24, 31, 32, 33, 34, 36 -> WeatherCondition.CLEAR
        29, 30 -> WeatherCondition.PARTLY_CLOUDY
        26, 27, 28 -> WeatherCondition.CLOUDY
        else -> WeatherCondition.UNKNOWN
    }

    private companion object {
        const val BASE_URL = "https://api.weather.com"
        const val HOUR_MS = 60 * 60_000L
        val LOCAL_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssZ")
    }
}
