package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.OvercastApp
import com.sameerasw.overcast.R
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.conditionLabelRes
import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.net.HttpURLConnection
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

// IMD forecasts whole days for its stations, so the hours and most current values come from Open-Meteo.
class ImdProvider : WeatherProvider {
    override val id = ID
    override val displayName = "IMD + Open-Meteo"
    override val requiresApiKey = true
    override val requiresLogin = true
    override val signupUrl = "https://api.imd.gov.in/public/register.php"
    override val descriptionRes = R.string.provider_about_imd
    override val coverageRes = R.string.provider_only_india

    private val forecast = OpenMeteoProvider()
    private val tokenLock = Mutex()
    private var token: Token? = null

    override fun covers(location: WeatherLocation): Boolean = IndiaArea.contains(location.latitude, location.longitude)

    override suspend fun fetch(location: WeatherLocation, apiKey: String?): WeatherSnapshot {
        val login = SettingsRepository(OvercastApp.context).getWeatherLogin(id)
        val key = apiKey?.trim().orEmpty()
        if (key.isEmpty() || login == null) throw WeatherProviderException(WeatherProviderException.Reason.INVALID_KEY)
        val access = Access(key, login.first, login.second)

        val base = forecast.fetch(location, null)
        // The outline in covers() is rough along the border, the time zone isn't.
        val inIndia = base.zoneId?.let { it in TIME_ZONES } ?: covers(location)
        if (!inIndia) throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, OUTSIDE_INDIA)

        val stations = nearest(stations(access), location)
        val days = stations.take(STATION_ATTEMPTS).firstNotNullOfOrNull { station ->
            ImdData.parseDays(get("cityforecastloc?id=${ProviderHttp.encode(station.code)}", access), station.code).takeIf { it.isNotEmpty() }
        }.orEmpty()
        val merged = ImdData.withDays(base, days)
            ?: throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, NO_FORECAST)

        val observation = stations.filter { it.reportsWeather }.take(STATION_ATTEMPTS).firstNotNullOfOrNull { observation(it, access) }
        return ImdData.withObservation(merged, observation) { OvercastApp.context.getString(conditionLabelRes(it)) }.copy(providerId = id)
    }

    override suspend fun searchCities(query: String, apiKey: String?): List<CityResult> =
        ProviderHttp.searchCities(query).filter { it.countryCode.equals("IN", ignoreCase = true) }

    private suspend fun stations(access: Access): List<ImdStation> {
        val body = get(STATION_LIST, access)
        return withContext(Dispatchers.Default) { ImdData.parseStations(body) }
    }

    private suspend fun observation(station: ImdStation, access: Access): ImdObservation? = try {
        ImdData.parseObservation(get("current_wx?id=${ProviderHttp.encode(station.code)}", access), station.code, System.currentTimeMillis())
    } catch (_: WeatherProviderException) {
        null
    }

    // Height differences count as extra distance, so a hill station doesn't stand in for the plains below it.
    private suspend fun nearest(stations: List<ImdStation>, location: WeatherLocation): List<ImdStation> {
        val close = stations.map { it to it.distanceKm(location) }
            .filter { it.second <= STATION_RANGE_KM }
            .sortedBy { it.second }
            .take(STATION_CANDIDATES)
        if (close.isEmpty()) return emptyList()
        val heights = elevations(listOf(location.latitude to location.longitude) + close.map { it.first.latitude to it.first.longitude })
            ?: return close.map { it.first }
        return close.mapIndexed { i, (station, distance) -> station to distance + abs(heights[i + 1] - heights[0]) / CLIMB_M_PER_KM }
            .sortedBy { it.second }
            .map { it.first }
    }

    private suspend fun elevations(points: List<Pair<Double, Double>>): List<Double>? = try {
        val latitudes = points.joinToString(",") { "%.2f".format(Locale.US, it.first) }
        val longitudes = points.joinToString(",") { "%.2f".format(Locale.US, it.second) }
        val json = JSONObject(ProviderHttp.get("https://api.open-meteo.com/v1/elevation?latitude=$latitudes&longitude=$longitudes"))
        val heights = json.getJSONArray("elevation")
        points.indices.map { heights.getDouble(it) }.takeIf { all -> all.none { it.isNaN() } }
    } catch (_: JSONException) {
        null
    } catch (_: WeatherProviderException) {
        null
    }

    private class Access(val key: String, val email: String, val password: String)

    private class Token(val value: String, val email: String, val password: String, val expiresAt: Long) {
        fun fits(access: Access) = email == access.email && password == access.password && System.currentTimeMillis() < expiresAt
    }

    // Tokens last about an hour, so they are kept out of the cache key.
    private suspend fun get(path: String, access: Access): String {
        val url = "$BASE_URL/v1/$path"
        return HttpCache.get(url, mapOf("X-API-KEY" to access.key)) {
            val used = token(access, rejected = null)
            val body = try {
                ProviderHttp.getUncached(url, headers(access, used))
            } catch (e: WeatherProviderException) {
                if (e.reason != WeatherProviderException.Reason.INVALID_KEY) throw e
                ProviderHttp.getUncached(url, headers(access, token(access, rejected = used)))
            }
            // Thrown here so an error sent as a success never gets cached.
            ImdData.errorIn(body)?.let { throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, it) }
            body
        }
    }

    private fun headers(access: Access, token: String) = mapOf(
        "X-API-KEY" to access.key,
        "Authorization" to "Bearer $token",
        "Accept" to "application/json",
    )

    private suspend fun token(access: Access, rejected: String?): String = tokenLock.withLock {
        token?.takeIf { it.fits(access) && it.value != rejected }?.let { return@withLock it.value }
        val body = JSONObject().put("email", access.email).put("password", access.password).toString()
        val response = ProviderHttp.postForResponse("$BASE_URL/oauth/token.php", body)
        when (response.code) {
            in 200..299 -> Unit
            HttpURLConnection.HTTP_BAD_REQUEST, HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
                throw WeatherProviderException(WeatherProviderException.Reason.INVALID_KEY)
            429 -> throw WeatherProviderException(WeatherProviderException.Reason.RATE_LIMITED)
            else -> throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, "HTTP ${response.code}")
        }
        try {
            val json = JSONObject(response.body)
            val lifetime = json.optLong("expires_in", DEFAULT_TOKEN_SECONDS)
            Token(
                value = json.getString("access_token"),
                email = access.email,
                password = access.password,
                expiresAt = System.currentTimeMillis() + (lifetime - TOKEN_MARGIN_SECONDS) * 1000L,
            ).also { token = it }.value
        } catch (e: JSONException) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
        }
    }

    internal companion object {
        const val ID = "imd"
        const val OUTSIDE_INDIA = "IMD only covers India"
        const val NO_FORECAST = "IMD has no forecast for this place"
        const val STATION_LIST = "cityforecastloc"
        private const val BASE_URL = "https://api.imd.gov.in/api"
        private const val STATION_RANGE_KM = 75.0
        private const val STATION_CANDIDATES = 8
        private const val STATION_ATTEMPTS = 3
        private const val CLIMB_M_PER_KM = 10.0
        private const val DEFAULT_TOKEN_SECONDS = 3600L
        private const val TOKEN_MARGIN_SECONDS = 60L
        private val TIME_ZONES = setOf("Asia/Kolkata", "Asia/Calcutta")
    }
}
