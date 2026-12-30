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
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException

object SettingsBackup {
    const val MIME_TYPE = "application/json"
    const val FILE_NAME = "overcast-backup.json"

    private const val APP = "overcast"
    private const val VERSION = 1
    private const val MAX_BACKUP_BYTES = 2 * 1024 * 1024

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
            val raw = stream.use { input -> readLimited(input) }
            val restored = try {
                val root = JSONObject(raw)
                if (root.optString("app") != APP || root.optInt("version") !in 1..VERSION) throw IOException("Not an Overcast backup")
                val settings = root.getJSONObject("settings")
                settings.keys().asSequence()
                    .filter(::isPortable)
                    .associateWith { decode(settings.getJSONObject(it)) }
            } catch (e: JSONException) {
                throw IOException("Invalid backup file", e)
            }

            val prefs = prefs(app)
            val editor = prefs.edit()
            prefs.all.keys.filter(::isPortable).forEach { editor.remove(it) }
            restored.forEach { (key, value) -> editor.putValue(key, value) }
            if (!editor.commit()) throw IOException("Can't save restored settings")
            SettingsRepository.keepOldDefaults(app)
        }
        withContext(Dispatchers.Main) {
            CompatibilityMode.initialize(app)
            HapticUtil.initialize(app)
        }
        WeatherScheduler.schedule(app, SettingsRepository(app).getWeatherRefreshMinutes())
        WeatherNotifications.scheduleSummaries(app)
        WeatherRepository.clear(app)
        WeatherWidgetUpdater.updateAll(app)
        WeatherWidgetUpdater.refreshPreview(app)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { WeatherRepository.refresh(app, force = true) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)

    private fun readLimited(input: java.io.InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MAX_BACKUP_BYTES) throw IOException("Backup file is too large")
            output.write(buffer, 0, read)
        }
        return output.toString(Charsets.UTF_8.name())
    }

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
