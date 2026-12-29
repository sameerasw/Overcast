package com.sameerasw.overcast.weather.scene

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.addPathNodes
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class SceneLayer(
    val alpha: Float,
    val path: String,
    val evenOdd: Boolean = false,
    val lights: String? = null,
    val lamps: String? = null,
    val beacons: String? = null,
    val water: String? = null,
    val spin: List<Float>? = null,
) {
    val nodes: List<PathNode> by lazy { addPathNodes(path) }
    // Each as left, top, right and bottom.
    val waterAreas: List<List<Float>> by lazy {
        water?.let(::splitPath)?.map { area ->
            val numbers = NUMBER.findAll(area).map { it.value.toFloat() }.toList()
            val across = numbers.filterIndexed { index, _ -> index % 2 == 0 }
            val down = numbers.filterIndexed { index, _ -> index % 2 == 1 }
            listOf(across.min(), down.min(), across.max(), down.max())
        }.orEmpty()
    }
    val hasMarks: Boolean get() = lights != null || lamps != null || beacons != null || water != null
}

private val NUMBER = Regex("-?\\d*\\.?\\d+")
private val SUBPATH = Regex("(?=M)")

internal fun splitPath(data: String): List<String> = data.split(SUBPATH).map { it.trim() }.filter { it.isNotEmpty() }

data class PlaceScene(
    val id: String,
    val name: String,
    val country: String,
    val latitude: Double,
    val longitude: Double,
    val radiusKm: Double,
    val credit: String,
    val scene: List<SceneLayer>,
    val landmark: List<SceneLayer>,
    val planes: List<Int>? = null,
) {
    val hasWater: Boolean get() = scene.any { it.water != null }

    // Water that reaches the end of the drawing carries on below it.
    val waterRunsOn: Boolean by lazy { scene.any { layer -> layer.waterAreas.any { (_, _, _, bottom) -> bottom >= OPEN_WATER } } }

    companion object {
        const val SCENE_WIDTH = 360f
        const val SCENE_HEIGHT = 140f
        const val LANDMARK_SIZE = 64f
        const val WATER_BELOW = 36f
        internal const val OPEN_WATER = 135f
    }
}

// A further file of scenes. It's named by its content, so an unchanged pack is never downloaded twice.
data class ScenePack(val file: String, val sha256: String)

class SceneCatalogData(val revision: Int, val scenes: List<PlaceScene>, val packs: List<ScenePack> = emptyList()) {
    companion object {
        private const val FORMAT = 1
        private const val MAX_PACKS = 64
        private val PACK_FILE = Regex("[a-z0-9-]+\\.json")
        private val SHA256 = Regex("[0-9a-f]{64}")

        // Skips entries it can't draw, so one bad upload doesn't take the other scenes down with it.
        fun parse(json: String): SceneCatalogData? = runCatching {
            val root = JsonParser.parseString(json).asJsonObject
            require(root["format"].asInt == FORMAT)
            val scenes = readScenes(root)
            val packs = root["packs"]?.asJsonArray?.map { pack(it.asJsonObject) }.orEmpty()
            require(packs.size <= MAX_PACKS && (scenes.isNotEmpty() || packs.isNotEmpty()))
            SceneCatalogData(root["revision"].asInt, scenes.distinctBy { it.id }, packs)
        }.getOrNull()

        fun parsePack(json: String): List<PlaceScene>? =
            runCatching { readScenes(JsonParser.parseString(json).asJsonObject) }.getOrNull()

        private fun readScenes(o: JsonObject): List<PlaceScene> =
            o["scenes"]?.asJsonArray?.mapNotNull { runCatching { place(it.asJsonObject) }.getOrNull() }.orEmpty()

        private fun pack(o: JsonObject): ScenePack {
            val pack = ScenePack(o["file"].asString, o["sha256"].asString)
            require(PACK_FILE.matches(pack.file) && SHA256.matches(pack.sha256))
            return pack
        }

        private fun place(o: JsonObject): PlaceScene {
            val latitude = o["latitude"].asDouble
            val longitude = o["longitude"].asDouble
            val radiusKm = o["radiusKm"].asDouble
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0 && radiusKm > 0)
            val scene = layers(o, "scene")
            return PlaceScene(
                id = o["id"].asString,
                name = o["name"].asString,
                country = o["country"].asString,
                latitude = latitude,
                longitude = longitude,
                radiusKm = radiusKm,
                credit = o["credit"]?.asString.orEmpty(),
                scene = scene,
                landmark = layers(o, "landmark"),
                planes = planes(o, scene.size),
            )
        }

        private fun planes(o: JsonObject, layers: Int): List<Int>? =
            runCatching { o["planes"]?.asJsonArray?.map { it.asInt } }.getOrNull()
                ?.takeIf { sizes -> sizes.all { it > 0 } && sizes.sum() == layers }

        private fun layers(o: JsonObject, key: String): List<SceneLayer> = o[key].asJsonArray.map { element ->
            val layer = element.asJsonObject
            SceneLayer(
                alpha = layer["alpha"].asFloat.coerceIn(0f, 1f),
                path = layer["path"].asString,
                evenOdd = layer["evenOdd"]?.asBoolean == true,
                lights = layer["lights"]?.asString,
                lamps = layer["lamps"]?.asString,
                beacons = layer["beacons"]?.asString,
                water = layer["water"]?.asString,
                spin = layer["spin"]?.asJsonArray?.map { it.asFloat }?.takeIf { it.size == 2 },
            ).also { require(it.nodes.isNotEmpty()) }
        }.also { require(it.isNotEmpty()) }
    }
}

private const val EARTH_RADIUS_KM = 6371.0

internal fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val dLat = sin(Math.toRadians(lat2 - lat1) / 2)
    val dLon = sin(Math.toRadians(lon2 - lon1) / 2)
    val h = dLat * dLat + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * dLon * dLon
    return 2 * EARTH_RADIUS_KM * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun List<PlaceScene>.nearestTo(latitude: Double, longitude: Double): PlaceScene? =
    map { it to distanceKm(latitude, longitude, it.latitude, it.longitude) }
        .filter { (scene, distance) -> distance <= scene.radiusKm }
        .minByOrNull { it.second }
        ?.first
