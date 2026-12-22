package com.sameerasw.overcast.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.sameerasw.overcast.utils.CompatibilityMode
import com.sameerasw.overcast.utils.HapticUtil
import com.sameerasw.overcast.weather.WeatherRepository
import com.sameerasw.overcast.weather.notify.WeatherNotifications
import com.sameerasw.overcast.weather.widget.WeatherWidgetUpdater
import com.sameerasw.overcast.weather.work.WeatherScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

object SettingsBackup {
    const val MIME_TYPE = "application/json"
    const val FILE_NAME = "overcast-backup.json"

    private const val APP = "overcast"
    private const val VERSION = 1

    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val settings = JSONObject()
        prefs(context).all.forEach { (key, value) ->
            if (value != null && isPortable(key)) settings.put(key, encode(value))
        }
        val root = JSONObject().put("app", APP).put("version", VERSION).put("settings", settings)
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't open backup file")
        stream.bufferedWriter().use { it.write(root.toString(2)) }
    }

    suspend fun restore(context: Context, uri: Uri) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            val stream = app.contentResolver.openInputStream(uri) ?: throw IOException("Can't open backup file")
            val root = JSONObject(stream.bufferedReader().use { it.readText() })
            if (root.optString("app") != APP || root.optInt("version") !in 1..VERSION) throw IOException("Not an Overcast backup")
            val settings = root.getJSONObject("settings")
            val restored = settings.keys().asSequence()
                .filter(::isPortable)
                .associateWith { decode(settings.getJSONObject(it)) }

            val prefs = prefs(app)
            val editor = prefs.edit()
            prefs.all.keys.filter(::isPortable).forEach { editor.remove(it) }
            restored.forEach { (key, value) -> editor.putValue(key, value) }
            if (!editor.commit()) throw IOException("Can't save restored settings")
        }
        withContext(Dispatchers.Main) {
            CompatibilityMode.initialize(app)
            HapticUtil.initialize(app)
        }
        WeatherScheduler.schedule(app, SettingsRepository(app).getWeatherRefreshMinutes())
        WeatherNotifications.scheduleSummary(app)
        WeatherRepository.clear(app)
        WeatherWidgetUpdater.updateAll(app)
        WeatherWidgetUpdater.refreshPreview(app)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { WeatherRepository.refresh(app, force = true) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)

    // Checked both ways, so keys are never written to a backup and restoring never touches the ones on the device.
    // Custom AI endpoints stay out too: they can hold a token, and a restored one would receive the saved key.
    private fun isPortable(key: String): Boolean =
        !key.contains("api_key", ignoreCase = true) &&
            !key.startsWith(SettingsRepository.KEY_AI_BASE_URL) &&
            !key.startsWith("debug_") &&
            key != SettingsRepository.KEY_LAST_RAIN_ALERT

    private fun encode(value: Any): JSONObject {
        val type = when (value) {
            is Boolean -> "boolean"
            is Int -> "int"
            is Long -> "long"
            is Float -> "float"
            is Set<*> -> "set"
            else -> "string"
        }
        return JSONObject().put("type", type).put(
            "value",
            when (value) {
                is Float -> value.toDouble()
                is Set<*> -> JSONArray(value)
                else -> value
            },
        )
    }

    private fun decode(entry: JSONObject): Any = when (val type = entry.getString("type")) {
        "boolean" -> entry.getBoolean("value")
        "int" -> entry.getInt("value")
        "long" -> entry.getLong("value")
        "float" -> entry.getDouble("value").toFloat()
        "set" -> entry.getJSONArray("value").let { array -> List(array.length()) { array.getString(it) }.toSet() }
        "string" -> entry.getString("value")
        else -> throw IOException("Unknown setting type $type")
    }

    private fun SharedPreferences.Editor.putValue(key: String, value: Any) {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> putString(key, value.toString())
        }
    }
}
