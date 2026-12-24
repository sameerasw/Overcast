package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.R
import com.sameerasw.overcast.weather.model.AlertSeverity
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherExtras
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// IMGW has no per-place forecast API, so its measurements and warnings are laid over the Open-Meteo forecast.
class ImgwProvider : WeatherProvider {
    override val id = "imgw"
    override val displayName = "IMGW-PIB + Open-Meteo"
    override val requiresApiKey = false
    override val signupUrl: String? = null
    override val descriptionRes = R.string.provider_about_imgw
    override val hasAlerts = true
    override val coverageRes = R.string.provider_only_poland

    private val forecast = OpenMeteoProvider()

    override fun covers(location: WeatherLocation): Boolean =
        location.latitude in LATITUDES && location.longitude in LONGITUDES

    override suspend fun fetch(location: WeatherLocation, apiKey: String?): WeatherSnapshot {
        if (!covers(location)) throw outsidePoland()
        val stations = try {
            parseStations(JSONArray(ProviderHttp.get("$BASE_URL/meteo")))
        } catch (e: JSONException) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
        }
        if (stations.none { it.distanceKm(location) <= COVERAGE_KM }) {
            throw outsidePoland()
        }
        val base = forecast.fetch(location, null)
        val measured = measurement(stations, location)
        return base.withMeasurement(measured).copy(alerts = alerts(location), providerId = id)
    }

    override suspend fun searchCities(query: String, apiKey: String?): List<CityResult> =
        ProviderHttp.searchCities(query).filter { it.country.equals("Poland", ignoreCase = true) }

    private fun outsidePoland() = WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, "IMGW only covers Poland")

    private class Station(val id: String, val latitude: Double, val longitude: Double, val elevationM: Double?, val hasTemperature: Boolean) {
        fun distanceKm(location: WeatherLocation): Double {
            val dLat = Math.toRadians(location.latitude - latitude)
            val dLon = Math.toRadians(location.longitude - longitude)
            val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(latitude)) * cos(Math.toRadians(location.latitude)) * sin(dLon / 2).pow(2)
            return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
        }
    }

    private class Measurement(val tempC: Double, val humidity: Int?, val windKph: Double?, val windDirectionDeg: Double?, val windGustKph: Double?)

    private fun parseStations(json: JSONArray): List<Station> = (0 until json.length()).mapNotNull { i ->
        val o = json.getJSONObject(i)
        Station(
            id = o.optString("kod_stacji"),
            latitude = o.number("lat") ?: return@mapNotNull null,
            longitude = o.number("lon") ?: return@mapNotNull null,
            elevationM = o.number("wysokosc_npm"),
            hasTemperature = o.number("temperatura_powietrza") != null,
        )
    }

    private suspend fun measurement(stations: List<Station>, location: WeatherLocation): Measurement? {
        val elevation = elevation(location)
        // Height differences count as extra distance, so a mountain top doesn't stand in for the valley below it.
        fun score(station: Station): Double {
            val climb = if (elevation != null && station.elevationM != null) abs(elevation - station.elevationM) else 0.0
            return station.distanceKm(location) + climb / CLIMB_M_PER_KM
        }
        return stations.filter { it.hasTemperature }
            .map { it to score(it) }
            .filter { it.second <= STATION_RANGE_KM }
            .sortedBy { it.second }
            .take(STATION_ATTEMPTS)
            .firstNotNullOfOrNull { (station, _) -> read(station) }
    }

    private suspend fun read(station: Station): Measurement? = try {
        val o = JSONArray(ProviderHttp.get("$BASE_URL/meteo/id/${station.id}")).getJSONObject(0)
        o.fresh("temperatura_powietrza")?.let { temp ->
            Measurement(
                tempC = temp,
                humidity = o.fresh("wilgotnosc_wzgledna")?.toInt(),
                windKph = o.fresh("wiatr_srednia_predkosc")?.times(MS_TO_KPH),
                windDirectionDeg = o.fresh("wiatr_kierunek"),
                windGustKph = o.fresh("wiatr_predkosc_maksymalna")?.times(MS_TO_KPH),
            )
        }
    } catch (_: JSONException) {
        null
    } catch (_: WeatherProviderException) {
        null
    }

    private suspend fun elevation(location: WeatherLocation): Double? = try {
        val json = JSONObject(ProviderHttp.get("https://api.open-meteo.com/v1/elevation?${location.coordinates("latitude", "longitude")}"))
        json.getJSONArray("elevation").getDouble(0).takeUnless { it.isNaN() }
    } catch (_: JSONException) {
        null
    } catch (_: WeatherProviderException) {
        null
    }

    private fun WeatherSnapshot.withMeasurement(measured: Measurement?): WeatherSnapshot {
        if (measured == null) return this
        return copy(
            tempC = measured.tempC,
            feelsLikeC = feelsLikeC + measured.tempC - tempC,
            humidity = measured.humidity ?: humidity,
            windKph = measured.windKph ?: windKph,
            highC = maxOf(highC, measured.tempC),
            lowC = minOf(lowC, measured.tempC),
            extras = (extras ?: WeatherExtras()).let {
                it.copy(
                    windDirectionDeg = measured.windDirectionDeg ?: it.windDirectionDeg,
                    windGustKph = measured.windGustKph ?: it.windGustKph,
                )
            },
        )
    }

    private suspend fun alerts(location: WeatherLocation): List<WeatherAlert> = try {
        val warnings = JSONArray(ProviderHttp.get("$BASE_URL/warningsmeteo"))
        val county = if (warnings.length() > 0) countyCode(location) else null
        (0 until warnings.length()).map { warnings.getJSONObject(it) }
            .filter { county != null && it.coversCounty(county) }
            .map { parseAlert(it) }
            .distinctBy { it.id }
    } catch (_: JSONException) {
        emptyList()
    } catch (_: WeatherProviderException) {
        emptyList()
    }

    // Warnings are issued per county (powiat), listed by the first four digits of its TERYT code.
    private suspend fun countyCode(location: WeatherLocation): String? {
        val url = "https://nominatim.openstreetmap.org/reverse?${location.coordinates("lat", "lon")}&format=jsonv2&zoom=8&extratags=1"
        return JSONObject(ProviderHttp.get(url)).optJSONObject("extratags")?.optString("teryt:terc")?.take(COUNTY_DIGITS)?.takeIf { it.length == COUNTY_DIGITS }
    }

    private fun JSONObject.coversCounty(county: String): Boolean {
        val codes = optJSONArray("teryt") ?: return false
        return (0 until codes.length()).any { codes.optString(it) == county }
    }

    private fun parseAlert(o: JSONObject): WeatherAlert {
        val event = o.optString("nazwa_zdarzenia")
        val level = o.optString("stopien")
        return WeatherAlert(
            id = "$id:${o.optString("id")}".hashCode().toString(),
            event = event,
            headline = if (level.isBlank()) event else "$event, stopień $level",
            severity = when (level) {
                "1" -> AlertSeverity.MODERATE
                "2" -> AlertSeverity.SEVERE
                "3" -> AlertSeverity.EXTREME
                else -> AlertSeverity.UNKNOWN
            },
            description = o.optString("tresc").trim(),
            effectiveMillis = parseTime(o.optString("obowiazuje_od"), WARSAW),
            expiresMillis = parseTime(o.optString("obowiazuje_do"), WARSAW),
        )
    }

    private fun WeatherLocation.coordinates(latitudeKey: String, longitudeKey: String): String =
        String.format(Locale.US, "%s=%.2f&%s=%.2f", latitudeKey, latitude, longitudeKey, longitude)

    private fun JSONObject.number(name: String): Double? = if (isNull(name)) null else optString(name).toDoubleOrNull()

    // Broken sensors keep their last reading for months, so each value is checked against its own timestamp.
    private fun JSONObject.fresh(name: String): Double? {
        val time = parseTime(optString("${name}_data"), ZoneOffset.UTC) ?: return null
        return number(name)?.takeIf { System.currentTimeMillis() - time < MAX_AGE_MS }
    }

    private fun parseTime(value: String, zone: ZoneId): Long? = try {
        LocalDateTime.parse(value, TIME_FORMAT).atZone(zone).toInstant().toEpochMilli()
    } catch (_: DateTimeParseException) {
        null
    }

    private companion object {
        const val BASE_URL = "https://danepubliczne.imgw.pl/api/data"
        val LATITUDES = 48.9..55.0
        val LONGITUDES = 14.0..24.3
        const val EARTH_RADIUS_KM = 6371.0
        const val COVERAGE_KM = 40.0
        const val STATION_RANGE_KM = 75.0
        const val STATION_ATTEMPTS = 3
        const val CLIMB_M_PER_KM = 10.0
        const val COUNTY_DIGITS = 4
        const val MS_TO_KPH = 3.6
        const val MAX_AGE_MS = 2 * 60 * 60_000L
        val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")
        val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    }
}
