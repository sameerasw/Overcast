package com.sameerasw.overcast.weather

import android.content.Context
import android.text.format.DateFormat
import com.sameerasw.overcast.weather.model.WeatherLocation
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import com.sameerasw.overcast.weather.provider.ProviderHttp
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// Times shown in the app belong to the place being viewed, not to wherever the phone happens to be.
object WeatherTime {
    @Volatile private var override: ZoneId? = null

    val zone: ZoneId get() = override ?: ZoneId.systemDefault()
    val timeZone: TimeZone get() = TimeZone.getTimeZone(zone)

    fun update(snapshot: WeatherSnapshot?) {
        override = snapshot?.let(::knownZone)
    }

    fun zoneOf(snapshot: WeatherSnapshot?): ZoneId = snapshot?.let(::knownZone) ?: ZoneId.systemDefault()

    private fun knownZone(snapshot: WeatherSnapshot): ZoneId? = snapshot.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() }

    fun formatter(pattern: String, zone: ZoneId = this.zone): SimpleDateFormat =
        SimpleDateFormat(pattern, Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone(zone)
            if (usesNativeDigits()) {
                numberFormat = DecimalFormat("#", DecimalFormatSymbols(Locale.getDefault()).apply { zeroDigit = nativeZeroDigit() })
            }
        }

    // Takes the parts to show, such as "EEEdMMM", and puts them in the order the language uses.
    fun dateFormatter(parts: String, zone: ZoneId = this.zone): SimpleDateFormat =
        formatter(ownPattern(parts, Locale.getDefault()), zone)

    fun timePattern(context: Context, locale: Locale = Locale.getDefault()): String =
        if (DateFormat.is24HourFormat(context)) "HH:mm" else twelveHour("h:mm a", "hmm", locale)

    fun secondsPattern(context: Context): String =
        if (DateFormat.is24HourFormat(context)) "HH:mm:ss" else twelveHour("h:mm:ss a", "hmmss", Locale.getDefault())

    fun hourPattern(context: Context, locale: Locale = Locale.getDefault(), whole: String = "HH:mm"): String =
        if (DateFormat.is24HourFormat(context)) whole else twelveHour("ha", "h", locale)

    fun meridiemLeads(locale: Locale = Locale.getDefault()): Boolean =
        meridiemLeads(ownPattern("hmm", locale))

    // Languages such as Korean and Japanese put AM or PM first. The rest keep the shorter pattern.
    private fun twelveHour(pattern: String, parts: String, locale: Locale): String =
        ownPattern(parts, locale).takeIf { meridiemLeads(it) } ?: pattern

    private fun meridiemLeads(pattern: String): Boolean = pattern.startsWith('a')

    // Some languages use finer parts of the day (B), which SimpleDateFormat can't read on every version.
    private fun ownPattern(parts: String, locale: Locale): String {
        val pattern = DateFormat.getBestDateTimePattern(locale, parts)
        return if ('h' in parts) pattern.replace('B', 'a').replace('b', 'a') else pattern
    }

    fun calendar(millis: Long, zone: ZoneId = this.zone): Calendar =
        Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { timeInMillis = millis }

    fun calendar(): Calendar = Calendar.getInstance(timeZone)

    fun isToday(millis: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = this.zone): Boolean {
        val a = calendar(millis, zone)
        val b = calendar(now, zone)
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}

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
