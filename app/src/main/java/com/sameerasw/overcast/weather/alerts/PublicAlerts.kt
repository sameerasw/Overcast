package com.sameerasw.overcast.weather.alerts

import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.ProviderHttp
import com.sameerasw.overcast.weather.provider.WeatherProviderException
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.xml.sax.SAXException

// Official warnings collected worldwide by the FOSS Public Alert Server, for forecast sources that don't have their own.
// Its terms ask apps to name the issuing office, link to the server and leave the warnings unchanged.
object PublicAlerts {
    private const val BASE_URL = "https://alerts.kde.org/alert"
    private const val REACH_DEGREES = 0.01
    private const val MAX_ALERTS = 40
    private const val MAX_PARALLEL = 4

    suspend fun fetch(location: WeatherLocation): List<WeatherAlert> = coroutineScope {
        val ids = JSONArray(ProviderHttp.get(areaUrl(location)))
        val gate = Semaphore(MAX_PARALLEL)
        val messages = (0 until minOf(ids.length(), MAX_ALERTS))
            .map { index -> async { gate.withPermit { message(ids.getString(index)) } } }
            .awaitAll()
            .filterNotNull()
        CapAlerts.select(messages, location.latitude, location.longitude, Locale.getDefault(), System.currentTimeMillis())
    }

    // An alert can be withdrawn between the two requests. Connection problems still fail the whole fetch, so known alerts are kept.
    private suspend fun message(id: String): CapMessage? = try {
        CapAlerts.parse(ProviderHttp.get("$BASE_URL/${ProviderHttp.encode(id)}"))
    } catch (e: WeatherProviderException) {
        if (e.reason == WeatherProviderException.Reason.BAD_RESPONSE) null else throw e
    } catch (_: SAXException) {
        null
    }

    private fun areaUrl(location: WeatherLocation): String = "%s/area?min_lat=%.2f&max_lat=%.2f&min_lon=%.2f&max_lon=%.2f".format(
        Locale.US,
        BASE_URL,
        (location.latitude - REACH_DEGREES).coerceIn(-90.0, 89.98),
        (location.latitude + REACH_DEGREES).coerceIn(-89.98, 90.0),
        (location.longitude - REACH_DEGREES).coerceIn(-180.0, 179.98),
        (location.longitude + REACH_DEGREES).coerceIn(-179.98, 180.0),
    )
}
