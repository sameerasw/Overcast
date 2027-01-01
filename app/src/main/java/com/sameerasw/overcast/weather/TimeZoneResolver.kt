package com.sameerasw.overcast.weather

import android.content.Context
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.util.Locale
import org.json.JSONObject

internal object TimeZoneResolver {
    private const val PREFS = "overcast_timezones"

    suspend fun resolve(context: Context, location: WeatherLocation): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "%.1f,%.1f".format(Locale.US, location.latitude, location.longitude)
        prefs.getString(key, null)?.let { return it }
        val id = try {
            JSONObject(
                ProviderHttp.get(
                    "https://api.open-meteo.com/v1/forecast?latitude=${location.latitude}&longitude=${location.longitude}" +
                        "&current=temperature_2m&forecast_days=1&timezone=auto",
                ),
            ).optString("timezone").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } ?: return null
        prefs.edit().putString(key, id).apply()
        return id
    }
}
