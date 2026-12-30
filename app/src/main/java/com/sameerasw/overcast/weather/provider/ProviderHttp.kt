package com.sameerasw.overcast.weather.provider

import com.sameerasw.overcast.weather.model.CityResult
import com.sameerasw.overcast.OvercastApp
import com.sameerasw.overcast.weather.location.DeviceLocationSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.util.Locale
import java.net.URL
import java.net.URLEncoder

internal object ProviderHttp {
    const val USER_AGENT = "Overcast/1.0 github.com/sameerasw/Overcast"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), fresh: Boolean = false): String =
        HttpCache.get(url, headers, fresh) { request(url, headers, null) }

    suspend fun getUncached(url: String, headers: Map<String, String> = emptyMap()): String = request(url, headers, null)

    suspend fun post(url: String, body: String, headers: Map<String, String> = emptyMap()): String = request(url, headers, body)

    class Response(val code: Int, val body: String)

    suspend fun postForResponse(url: String, body: String, headers: Map<String, String> = emptyMap()): Response = execute(url, headers, body)

    private suspend fun request(url: String, headers: Map<String, String>, body: String?): String {
        val response = execute(url, headers, body)
        val code = response.code
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
            throw WeatherProviderException(WeatherProviderException.Reason.INVALID_KEY)
        }
        if (code == 429) throw WeatherProviderException(WeatherProviderException.Reason.RATE_LIMITED)
        if (code !in 200..299) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, "HTTP $code")
        }
        return response.body
    }

    private suspend fun execute(url: String, headers: Map<String, String>, body: String?): Response = withContext(Dispatchers.IO) {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw WeatherProviderException(WeatherProviderException.Reason.NETWORK, e.message)
        }
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { (k, v) -> connection.setRequestProperty(k, v) }
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            Response(code, stream?.use { readLimited(it) }.orEmpty())
        } catch (e: IOException) {
            throw WeatherProviderException(WeatherProviderException.Reason.NETWORK, e.message)
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_RESPONSE_BYTES) {
                throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, "Response too large")
            }
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

    fun language(): String = Locale.getDefault().language.ifBlank { "en" }

    suspend fun searchCities(query: String): List<CityResult> {
        if (query.isBlank()) return emptyList()
        val json = try {
            JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=${encode(query.trim())}&count=8&language=${encode(language())}&format=json"))
        } catch (e: JSONException) {
            throw WeatherProviderException(WeatherProviderException.Reason.BAD_RESPONSE, e.message)
        }
        val results = json.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { i ->
            val o = results.getJSONObject(i)
            CityResult(
                name = o.optString("name"),
                region = o.optString("admin1"),
                country = o.optString("country"),
                countryCode = o.optString("country_code"),
                latitude = o.optDouble("latitude"),
                longitude = o.optDouble("longitude"),
            )
        }
    }

    // Best effort; providers without their own geocoder fall back to an empty name when this fails.
    suspend fun reverseGeocode(latitude: Double, longitude: Double): Pair<String, String>? = try {
        val json = lookUp(latitude, longitude)
        val name = placeName(json.optString("city"), json.optString("locality"), DeviceLocationSource.hasPrecisePermission(OvercastApp.context))
        val region = json.optString("principalSubdivision").ifBlank { json.optString("countryName") }
        if (name.isBlank()) null else name to region
    } catch (_: Exception) {
        null
    }

    suspend fun cityAt(latitude: Double, longitude: Double): String? = try {
        lookUp(latitude, longitude).optString("city").ifBlank { null }
    } catch (_: Exception) {
        null
    }

    private suspend fun lookUp(latitude: Double, longitude: Double) = JSONObject(
        get("https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$latitude&longitude=$longitude&localityLanguage=${encode(language())}"),
    )

    // The city can be a large one nearby, so the locality is truer. A rough location could be in the wrong one, though.
    internal fun placeName(city: String, locality: String, precise: Boolean): String =
        if (precise) locality.ifBlank { city } else city.ifBlank { locality }
}
