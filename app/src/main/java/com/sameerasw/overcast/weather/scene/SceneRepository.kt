package com.sameerasw.overcast.weather.scene

import android.content.Context
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.DemoMode
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.provider.ProviderHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot

enum class SceneType { CITY, COASTAL_CITY, COAST, MOUNTAINS, SNOWY_MOUNTAINS, HILLS, FOREST, FIELDS, DESERT }

private class PlaceSignals(val seaPoints: Int, val peakM: Double, val reliefM: Double, val population: Long, val rainMm: Double)

object SceneRepository {
    private const val PREFS = "location_scene_v3"
    private const val GRID = 2
    private const val GRID_STEP_KM = 4.0
    private const val BIG_CITY = 300_000L
    private const val TOWN = 50_000L

    suspend fun current(context: Context, placeName: String): LocationScene? {
        val settings = SettingsRepository(context)
        if (!settings.isLocationSceneEnabled()) return null
        settings.getSimulatedScene()?.let { id -> LocationScene.simulated(id, SceneCatalog.load(context))?.let { return it } }
        val location = WeatherRepository.lastKnownLocation(context) ?: return null
        return sceneFor(context, location.latitude, location.longitude, placeName)
    }

    suspend fun sceneFor(context: Context, latitude: Double, longitude: Double, placeName: String): LocationScene? {
        SceneCatalog.refreshIfDue(context)
        val place = if (DemoMode.enabled) null else SceneCatalog.load(context).nearestTo(latitude, longitude)
        return place?.let(LocationScene::Place) ?: genericFor(context, latitude, longitude, placeName)?.let(LocationScene::Generic)
    }

    // Only what the device already knows, so lists of places can show scenes without any requests.
    suspend fun knownScene(context: Context, latitude: Double, longitude: Double): LocationScene? {
        if (DemoMode.enabled) return null
        SceneCatalog.load(context).nearestTo(latitude, longitude)?.let { return LocationScene.Place(it) }
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(cacheKey(latitude, longitude), null)
        return SceneType.entries.firstOrNull { it.name == saved }?.let(LocationScene::Generic)
    }

    private fun rounded(degrees: Double): Double = String.format(Locale.US, "%.2f", degrees).toDouble()

    private fun cacheKey(latitude: Double, longitude: Double): String = "${rounded(latitude)},${rounded(longitude)}"

    private suspend fun genericFor(context: Context, latitude: Double, longitude: Double, placeName: String): SceneType? {
        val lat = rounded(latitude)
        val lon = rounded(longitude)
        val key = cacheKey(latitude, longitude)
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(key, null)?.let { cached -> SceneType.entries.firstOrNull { it.name == cached }?.let { return it } }
        val scene = try {
            classify(detect(lat, lon, placeName), lat)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        prefs.edit().putString(key, scene.name).apply()
        return scene
    }

    private fun classify(s: PlaceSignals, latitude: Double): SceneType = when {
        s.population >= BIG_CITY -> SceneType.CITY
        s.seaPoints > 0 -> if (s.population >= TOWN) SceneType.COASTAL_CITY else SceneType.COAST
        s.peakM > 1500 || s.reliefM > 800 -> if (s.peakM >= snowLineM(latitude)) SceneType.SNOWY_MOUNTAINS else SceneType.MOUNTAINS
        s.rainMm in 0.0..250.0 -> SceneType.DESERT
        s.reliefM > 250 -> SceneType.HILLS
        s.rainMm > 1800 -> SceneType.FOREST
        else -> SceneType.FIELDS
    }

    // Rough height that sees snow for at least part of the year: none below 4500 m in the tropics, dropping towards the poles.
    private fun snowLineM(latitude: Double): Double = (4500.0 - (abs(latitude) - 23.5).coerceAtLeast(0.0) * 130.0).coerceAtLeast(0.0)

    private suspend fun detect(lat: Double, lon: Double, placeName: String): PlaceSignals = coroutineScope {
        val population = async { runCatching { population(lat, lon, placeName) }.getOrDefault(0L) }
        val rain = async { runCatching { yearlyRain(lat, lon) }.getOrDefault(-1.0) }
        val elevations = elevationGrid(lat, lon)
        val peak = elevations.max()
        PlaceSignals(elevations.count { it <= 0.0 }, peak, peak - elevations.min(), population.await(), rain.await())
    }

    private suspend fun elevationGrid(lat: Double, lon: Double): List<Double> {
        val dLat = GRID_STEP_KM / 111.0
        val dLon = GRID_STEP_KM / (111.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.1))
        val lats = ArrayList<String>()
        val lons = ArrayList<String>()
        for (y in -GRID..GRID) for (x in -GRID..GRID) {
            lats += String.format(Locale.US, "%.3f", lat + y * dLat)
            lons += String.format(Locale.US, "%.3f", lon + x * dLon)
        }
        val json = JSONObject(ProviderHttp.get("https://api.open-meteo.com/v1/elevation?latitude=${lats.joinToString(",")}&longitude=${lons.joinToString(",")}"))
        return json.getJSONArray("elevation").let { array -> List(array.length()) { array.getDouble(it) } }
    }

    private suspend fun population(lat: Double, lon: Double, placeName: String): Long {
        // A district is as built up as the city it's part of.
        return listOfNotNull(placeName, ProviderHttp.cityAt(lat, lon)).filter { it.isNotBlank() }.distinct().maxOfOrNull { populationOf(lat, lon, it) } ?: 0L
    }

    private suspend fun populationOf(lat: Double, lon: Double, placeName: String): Long {
        val json = JSONObject(ProviderHttp.get("https://geocoding-api.open-meteo.com/v1/search?count=10&name=${ProviderHttp.encode(placeName)}"))
        val results = json.optJSONArray("results") ?: return 0L
        val scale = cos(Math.toRadians(lat))
        return (0 until results.length()).mapNotNull { results.optJSONObject(it) }
            .filter { hypot(it.optDouble("latitude") - lat, (it.optDouble("longitude") - lon) * scale) < 0.2 }
            .maxOfOrNull { it.optLong("population") } ?: 0L
    }

    private suspend fun yearlyRain(lat: Double, lon: Double): Double {
        val end = LocalDate.now().minusDays(7)
        val start = end.minusDays(364)
        val json = JSONObject(
            ProviderHttp.get("https://archive-api.open-meteo.com/v1/archive?latitude=$lat&longitude=$lon&start_date=$start&end_date=$end&daily=precipitation_sum"),
        )
        val days = json.getJSONObject("daily").getJSONArray("precipitation_sum")
        return (0 until days.length()).sumOf { days.optDouble(it, 0.0).takeIf { v -> !v.isNaN() } ?: 0.0 }
    }
}
