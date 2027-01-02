package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.OvercastApp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.conditionLabelRes
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.model.withNights
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.json.JSONException
import org.json.JSONObject

// Uses the files AEMET publishes for each municipality, which unlike its OpenData API don't need a key.
class AemetProvider : WeatherProvider {
    override val id = ID
    override val displayName = "AEMET"
    override val requiresApiKey = false
    override val signupUrl: String? = null
    override val descriptionRes = R.string.provider_about_aemet
    override val coverageRes = R.string.provider_only_spain
    override val attributionRes = R.string.weather_attribution_aemet

    override fun covers(location: WeatherLocation): Boolean = SpainArea.contains(location.latitude, location.longitude)

    override suspend fun fetch(location: WeatherLocation, apiKey: String?): WeatherSnapshot {
        val place = municipality(location)
        val zone = AemetData.zoneOf(place.code)
        val hours = AemetData.parseHours(ProviderHttp.get("$BASE_URL/municipios_h/localidad_h_${place.code}.xml"), zone)
        val days = AemetData.parseDays(ProviderHttp.get("$BASE_URL/municipios/localidad_${place.code}.xml"))
        return snapshot(location.name ?: place.name, hours, days, zone, System.currentTimeMillis())
    }

    override suspend fun searchCities(query: String, apiKey: String?): List<CityResult> =
        ProviderHttp.searchCities(query).filter { it.countryCode.equals("ES", ignoreCase = true) }

    private class Municipality(val code: String, val name: String)

    private suspend fun municipality(location: WeatherLocation): Municipality {
        val point = String.format(Locale.US, "lat=%.2f&lon=%.2f", location.latitude, location.longitude)
        val json = try {
            JSONObject(ProviderHttp.get("https://nominatim.openstreetmap.org/reverse?$point&format=jsonv2&zoom=10&extratags=1"))
        } catch (e: JSONException) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
        }
        if (json.optJSONObject("address")?.optString("country_code") != "es") {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, OUTSIDE_SPAIN)
        }
        val tags = json.optJSONObject("extratags")
        val code = listOf("ine:municipio", "ref:ine").firstNotNullOfOrNull { tags?.optString(it)?.take(CODE_LENGTH)?.takeIf(CODE::matches) }
            ?: throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, NO_MUNICIPALITY)
        return Municipality(code, json.optString("name"))
    }

    internal companion object {
        private const val ID = "aemet"
        const val OUTSIDE_SPAIN = "AEMET only covers Spain"
        const val NO_MUNICIPALITY = "No municipality here"
        const val OUTDATED_FORECAST = "Outdated forecast"
        private const val BASE_URL = "https://www.aemet.es/xml"
        private const val CODE_LENGTH = 5
        private const val HOUR_MS = 60 * 60_000L
        private val CODE = Regex("[0-9]{5}")

        internal fun snapshot(
            name: String,
            forecast: AemetHours,
            days: List<AemetDay>,
            zone: ZoneId,
            now: Long,
            label: (AemetHour) -> String = ::conditionText,
        ): WeatherSnapshot {
            val upcoming = forecast.hours.filter { it.timeMillis + HOUR_MS > now }
            val current = upcoming.firstOrNull() ?: throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, OUTDATED_FORECAST)
            val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val today = days.firstOrNull { it.date == date }
            val nextDay = upcoming.take(24).map { it.tempC }
            val hourly = forecast.hours.map {
                HourlyForecast(
                    timeMillis = it.timeMillis,
                    tempC = it.tempC,
                    condition = it.condition,
                    isDay = it.isDay,
                    chanceOfRain = it.chanceOfRain,
                    precipitationMm = it.precipitationMm,
                    feelsLikeC = it.feelsLikeC,
                    humidity = it.humidity,
                    windKph = it.windKph,
                    windGustKph = it.gustKph,
                    windDirectionDeg = it.windDirectionDeg,
                )
            }
            val sun = forecast.sun[date]
            return WeatherSnapshot(
                locationName = name,
                region = forecast.province,
                tempC = current.tempC,
                feelsLikeC = current.feelsLikeC ?: current.tempC,
                condition = current.condition,
                conditionText = label(current),
                isDay = current.isDay,
                humidity = current.humidity,
                windKph = current.windKph ?: 0.0,
                chanceOfRain = today?.chanceOfRain ?: current.chanceOfRain,
                highC = maxOf(today?.highC ?: nextDay.max(), current.tempC),
                lowC = minOf(today?.lowC ?: nextDay.min(), current.tempC),
                hourly = hourly.filter { it.timeMillis + HOUR_MS > now }.take(MAX_FORECAST_HOURS),
                alerts = emptyList(),
                updatedAt = now,
                providerId = ID,
                extras = WeatherExtras(
                    windGustKph = current.gustKph,
                    windDirectionDeg = current.windDirectionDeg,
                    precipitationMm = current.precipitationMm,
                    sunriseMillis = sun?.riseMillis,
                    sunsetMillis = sun?.setMillis,
                ),
                daily = days.filter { it.date >= date }.map {
                    DailyForecast(
                        dayMillis = it.date.atStartOfDay(zone).toInstant().toEpochMilli(),
                        highC = it.highC,
                        lowC = it.lowC,
                        condition = it.condition,
                        chanceOfRain = it.chanceOfRain,
                        windMaxKph = it.windKph,
                        windDirectionDeg = it.windDirectionDeg,
                        uvIndex = it.uvIndex,
                        sunriseMillis = forecast.sun[it.date]?.riseMillis,
                        sunsetMillis = forecast.sun[it.date]?.setMillis,
                    )
                }.withNights(hourly),
                zoneId = zone.id,
            )
        }

        // AEMET's wording is only in Spanish.
        private fun conditionText(hour: AemetHour): String =
            if (Locale.getDefault().language == "es" && hour.description.isNotEmpty()) {
                hour.description
            } else {
                OvercastApp.context.getString(conditionLabelRes(hour.condition))
            }
    }
}
