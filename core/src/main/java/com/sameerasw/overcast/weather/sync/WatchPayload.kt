package com.sameerasw.overcast.weather.sync

import androidx.annotation.Keep
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.aqi.AqiData
import com.sameerasw.overcast.weather.effects.WeatherEffectLayer
import com.sameerasw.overcast.weather.model.WeatherAlert
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

object WatchContract {
    const val PATH_WEATHER = "/weather"
    const val PATH_REFRESH = "/refresh"
    const val KEY_PAYLOAD = "payload"

    // The pictures of an imported icon style. Each is an asset named by its slot.
    const val PATH_ICONS = "/icons"
    const val KEY_STYLE = "style"
    const val KEY_STAMP = "stamp"
    const val KEY_TINTABLE = "tintable"
    const val WEATHER_PREFIX = "weather_"
    const val DETAIL_PREFIX = "detail_"
    const val ICON_PX = 96
    const val CAPABILITY_PHONE = "overcast_phone"
    const val CAPABILITY_WATCH = "overcast_watch"
}

// A weather effect layer in a form that survives the trip.
@Keep
data class EffectLayer(val type: String, val intensity: Float, val slant: Float = 0f) {
    fun toEffect(): WeatherEffectLayer? = when (type) {
        "rain" -> WeatherEffectLayer.Rain(intensity, slant)
        "snow" -> WeatherEffectLayer.Snow(intensity)
        "hail" -> WeatherEffectLayer.Hail(intensity)
        "clouds" -> WeatherEffectLayer.Clouds(intensity)
        "fog" -> WeatherEffectLayer.Fog(intensity)
        "sun" -> WeatherEffectLayer.SunGlow(intensity)
        "stars" -> WeatherEffectLayer.Stars(intensity)
        "lightning" -> WeatherEffectLayer.Lightning(intensity)
        else -> null
    }

    companion object {
        fun of(layer: WeatherEffectLayer): EffectLayer = when (layer) {
            is WeatherEffectLayer.Rain -> EffectLayer("rain", layer.intensity, layer.slant)
            is WeatherEffectLayer.Snow -> EffectLayer("snow", layer.intensity)
            is WeatherEffectLayer.Hail -> EffectLayer("hail", layer.intensity)
            is WeatherEffectLayer.Clouds -> EffectLayer("clouds", layer.intensity)
            is WeatherEffectLayer.Fog -> EffectLayer("fog", layer.intensity)
            is WeatherEffectLayer.SunGlow -> EffectLayer("sun", layer.intensity)
            is WeatherEffectLayer.Stars -> EffectLayer("stars", layer.intensity)
            is WeatherEffectLayer.Lightning -> EffectLayer("lightning", layer.intensity)
        }
    }
}

@Keep
data class WatchPayload(
    val schema: Int,
    val snapshot: WeatherSnapshot,
    val sourceName: String,
    val units: WeatherUnits,
    val iconStyle: String,
    val aqi: AqiData?,
    // Developer options have already been applied, so the watch shows the snapshot as it is.
    val simulated: Boolean = false,
    val timeOfDay: String? = null,
    val glow: Boolean = true,
    val animations: Boolean = false,
    // Only set while weather is simulated, as a preset can show more than its condition says.
    val layers: List<EffectLayer>? = null,
) {
    fun encode(): ByteArray {
        val bytes = ByteArrayOutputStream()
        GZIPOutputStream(bytes).use { it.write(gson.toJson(this).toByteArray()) }
        return bytes.toByteArray()
    }

    companion object {
        // Raise only for a change an older watch app can't read. Added fields are ignored by itself.
        const val SCHEMA = 1
        const val HOURS = 48
        const val DAYS = 10

        private val gson = Gson()

        fun decode(bytes: ByteArray): WatchPayload? = try {
            val json = GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes().decodeToString() }
            gson.fromJson(json, WatchPayload::class.java)?.takeIf { it.schema <= SCHEMA }
        } catch (_: IOException) {
            null
        } catch (_: JsonParseException) {
            null
        }

        fun of(
            snapshot: WeatherSnapshot,
            sourceName: String,
            units: WeatherUnits,
            iconStyle: String,
            aqi: AqiData?,
            hiddenAlertIds: Set<String>,
            now: Long,
            simulated: Boolean = false,
            timeOfDay: String? = null,
            glow: Boolean = true,
            animations: Boolean = false,
            layers: List<EffectLayer>? = null,
        ) = WatchPayload(SCHEMA, snapshot.trimmed(hiddenAlertIds, now), sourceName, units, iconStyle, aqi, simulated, timeOfDay, glow, animations, layers)

        private fun WeatherSnapshot.trimmed(hidden: Set<String>, now: Long): WeatherSnapshot {
            // The entry already under way stays, so the watch can still work out the current weather from it.
            val first = hourly.indexOfLast { it.timeMillis <= now }.coerceAtLeast(0)
            return copy(
                latitude = null,
                longitude = null,
                hourly = hourly.drop(first).take(HOURS),
                daily = daily?.let { upcomingDays(now).take(DAYS) },
                alerts = activeAlerts(now).map { it.withoutPlace() },
                earthquakes = earthquakes?.let { recentEarthquakes(now).filterNot { it.id in hidden }.map { it.withoutPlace() } },
            )
        }

        // Earthquake points include where the user is.
        private fun WeatherAlert.withoutPlace() = copy(quake = null, linked = linked?.map { it.copy(quake = null) })
    }
}
