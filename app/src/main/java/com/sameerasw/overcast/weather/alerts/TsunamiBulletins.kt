package com.sameerasw.overcast.weather.alerts

import android.location.Location
import com.sameerasw.overcast.weather.model.TsunamiBulletin
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

object TsunamiBulletins {
    private const val HOST = "https://tsunami.incois.gov.in/"
    private const val LIST_URL = "${HOST}itews/DSSProducts/OPR/past90days.json"
    private const val SAME_QUAKE_MS = 5 * 60_000L
    private const val SAME_QUAKE_METERS = 200_000f

    private val zone = ZoneOffset.ofHoursMinutes(5, 30)
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    private class Event(val time: Long, val latitude: Double, val longitude: Double, val number: Int, val detailUrl: String)

    suspend fun attach(quakes: List<WeatherAlert>): List<WeatherAlert> {
        if (quakes.isEmpty()) return quakes
        val events = attempt { events() } ?: return quakes
        return quakes.map { alert ->
            val event = events.filter { matches(it, alert) }.maxByOrNull { it.number } ?: return@map alert
            attempt { bulletin(event.detailUrl) }?.let { alert.copy(tsunami = it) } ?: alert
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun events(): List<Event> {
        val rows = JSONObject(ProviderHttp.getUncached(LIST_URL)).getJSONArray("datasets")
        return (0 until rows.length()).map { index ->
            val row = rows.getJSONObject(index)
            Event(
                time = LocalDateTime.parse(row.getString("ORIGINTIME"), timeFormat).toInstant(zone).toEpochMilli(),
                latitude = row.getDouble("LATITUDE"),
                longitude = row.getDouble("LONGITUDE"),
                number = row.optInt("BULNO"),
                detailUrl = row.getString("detail"),
            )
        }
    }

    private fun matches(event: Event, alert: WeatherAlert): Boolean {
        val time = alert.occurredMillis ?: return false
        val point = alert.quake ?: return false
        if (abs(event.time - time) > SAME_QUAKE_MS) return false
        val result = FloatArray(1)
        Location.distanceBetween(event.latitude, event.longitude, point.latitude, point.longitude, result)
        return result[0] <= SAME_QUAKE_METERS
    }

    private suspend fun bulletin(url: String): TsunamiBulletin? {
        if (!url.startsWith(HOST)) return null
        val info = JSONArray(ProviderHttp.getUncached(url)).getJSONObject(0).getJSONArray("event_info").getJSONObject(0)
        val evaluation = info.optString("evaluation").trim()
        if (evaluation.isEmpty()) return null
        return TsunamiBulletin(evaluation, info.optString("bulletinIssueTime").trim())
    }
}
