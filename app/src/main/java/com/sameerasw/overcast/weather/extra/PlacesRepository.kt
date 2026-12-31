package com.sameerasw.overcast.weather.extra

import android.content.Context
import androidx.annotation.Keep
import com.google.gson.Gson
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.location.WeatherPlaces
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.provider.OpenMeteoProvider
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

@Keep
data class PlaceConditions(val place: WeatherPlace, val tempC: Double, val condition: WeatherCondition, val isDay: Boolean)

@Keep
private data class CachedPlaces(val cachedAt: Long, val items: List<PlaceConditions>)

object PlacesRepository {
    private const val CACHE_MS = 20 * 60_000L
    private const val PREFS_NAME = "overcast_places_cache"
    private const val KEY_CACHE = "places_conditions"

    private val gson = Gson()

    @Volatile private var cache: Pair<Long, List<PlaceConditions>>? = null

    // One Open-Meteo call covers every saved place; it returns an array for several coordinates and an object for one.
    suspend fun saved(context: Context): List<PlaceConditions> {
        val places = WeatherPlaces(context).saved()
        if (places.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val expectedIds = places.map { it.id }
        val maxAge = if (SettingsRepository(context).isApiFrozen()) Long.MAX_VALUE else CACHE_MS
        fun List<PlaceConditions>.sameAsSaved() = map { it.place.id }.toSet() == expectedIds.toSet()
        fun List<PlaceConditions>.inSavedOrder() = sortedBy { expectedIds.indexOf(it.place.id) }
        cache?.takeIf { (at, list) -> now - at < maxAge && list.sameAsSaved() }?.let { return it.second.inSavedOrder() }
        val disk = readDisk(context)
        disk?.takeIf { now - it.cachedAt < maxAge && it.items.sameAsSaved() }?.let {
            cache = it.cachedAt to it.items
            return it.items.inSavedOrder()
        }
        return try {
            val lats = places.joinToString(",") { "%.4f".format(Locale.US, it.latitude) }
            val lons = places.joinToString(",") { "%.4f".format(Locale.US, it.longitude) }
            val raw = ProviderHttp.get("https://api.open-meteo.com/v1/forecast?latitude=$lats&longitude=$lons&current=temperature_2m,weather_code,is_day")
            val results = if (raw.trimStart().startsWith("[")) JSONArray(raw).let { array -> List(array.length()) { array.getJSONObject(it) } } else listOf(JSONObject(raw))
            val provider = OpenMeteoProvider()
            val list = places.zip(results).mapNotNull { (place, json) ->
                val current = json.optJSONObject("current") ?: return@mapNotNull null
                val temp = current.optDouble("temperature_2m").takeIf { !it.isNaN() } ?: return@mapNotNull null
                PlaceConditions(place, temp, provider.conditionFor(current.optInt("weather_code")), current.optInt("is_day", 1) == 1)
            }
            cache = now to list
            writeDisk(context, CachedPlaces(now, list))
            list
        } catch (e: Exception) {
            disk?.items?.filter { it.place.id in expectedIds }?.takeIf { it.isNotEmpty() } ?: throw e
        }
    }

    private fun readDisk(context: Context): CachedPlaces? =
        try {
            val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_CACHE, null)
            raw?.let { gson.fromJson(it, CachedPlaces::class.java) }
        } catch (_: Exception) {
            null
        }

    private fun writeDisk(context: Context, payload: CachedPlaces) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CACHE, gson.toJson(payload))
            .apply()
    }
}
