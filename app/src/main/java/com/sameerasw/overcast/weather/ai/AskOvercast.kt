package com.sameerasw.overcast.weather.ai

import android.content.Context
import android.text.format.DateFormat
import com.sameerasw.overcast.data.repository.SettingsRepository
import com.sameerasw.overcast.weather.WeatherFormat
import com.sameerasw.overcast.weather.WeatherTime
import com.sameerasw.overcast.weather.WeatherUnits
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object AskOvercast {
    const val MAX_QUESTION_LENGTH = 300
    private const val HOURS = 48
    private const val COMPACT_HOURS = 24
    private const val HOUR_MS = 60 * 60_000L

    // Two earlier exchanges and the new question.
    private const val MAX_TURNS = 5
    private const val COMPACT_TURNS = 3

    suspend fun ask(context: Context, snapshot: WeatherSnapshot, units: WeatherUnits, guidance: List<String>, turns: List<AiTurn>): String {
        val settings = SettingsRepository(context)
        val onDevice = AiProviders.byId(settings.getAiProvider()).isOnDevice
        val zone = snapshot.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: WeatherTime.zone
        val is24Hour = DateFormat.is24HourFormat(context)
        val forecast = forecastText(snapshot, units, System.currentTimeMillis(), zone, guidance, compact = onDevice, is24Hour = is24Hour)
        return AiClient.complete(settings, rules(Locale.getDefault(), is24Hour) + "\n\n" + forecast, turns.takeLast(if (onDevice) COMPACT_TURNS else MAX_TURNS), temperature = 0.2)
    }

    internal fun rules(locale: Locale, is24Hour: Boolean): String {
        val language = locale.getDisplayLanguage(Locale.ENGLISH).ifBlank { "English" }
        val timeStyle = if (is24Hour) "24-hour times such as 19:00" else "12-hour times such as 7:00 PM"
        return """
            You answer questions about the weather for one place, using only the forecast below.
            Give the answer first, then the reason with the times and numbers that matter. Use at most 60 words of plain text, without markdown or emoji.
            All times are the place's local time. An hourly row lasts until the next row starts.
            The user's preferences are $timeStyle and the units shown in the forecast. Keep to them, even in follow-ups, unless the question asks for others.
            For times after the hourly forecast ends, use the daily rows and say that only a daily outlook is available. If the forecast doesn't cover the question, say so. Never guess or invent numbers.
            Mention an active alert when it affects the answer.
            If the question has nothing to do with the weather or planning around it, say you can only help with the weather.
            Reply in the language of the question, or in $language when that is unclear.
        """.trimIndent()
    }

    internal fun forecastText(
        snapshot: WeatherSnapshot,
        units: WeatherUnits,
        now: Long,
        zone: ZoneId,
        guidance: List<String> = emptyList(),
        compact: Boolean = false,
        is24Hour: Boolean = true,
    ): String {
        val time = if (is24Hour) "HH:mm" else "h:mm a"
        val minute = DateTimeFormatter.ofPattern("EEE d MMM $time", Locale.ENGLISH).withZone(zone)
        val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH).withZone(zone)
        val clock = DateTimeFormatter.ofPattern(time, Locale.ENGLISH).withZone(zone)
        fun DateTimeFormatter.at(millis: Long) = format(Instant.ofEpochMilli(millis))
        fun temp(celsius: Double) = WeatherFormat.temperature(celsius, units.temperature, localizeDigits = false) + units.temperature.symbol.removePrefix("°")
        fun wind(kph: Double) = WeatherFormat.wind(kph, units.wind, localizeDigits = false)
        fun name(condition: WeatherCondition) = condition.name.lowercase(Locale.ENGLISH).replace('_', ' ')

        val hours = snapshot.upcomingHours(now).take(if (compact) COMPACT_HOURS else HOURS)
        val days = snapshot.upcomingDays(now)
        val alerts = snapshot.activeAlerts(now).take(3)
        return buildString {
            appendLine("Local time now: ${minute.at(now)}")
            append("Now: ${name(snapshot.condition)}, ${temp(snapshot.tempC)}, feels like ${temp(snapshot.feelsLikeC)}, wind ${wind(snapshot.windKph)}")
            snapshot.humidity?.let { append(", humidity $it%") }
            appendLine()
            alerts.forEach { alert ->
                append("Active alert: ${alert.event}, ${alert.severity.name.lowercase(Locale.ENGLISH)}")
                alert.expiresMillis?.let { append(", until ${minute.at(it)}") }
                appendLine()
            }
            if (hours.isNotEmpty()) {
                appendLine()
                appendLine("Hourly forecast:")
                hours.forEach { hour ->
                    append("${minute.at(hour.timeMillis)}: ${name(hour.condition)}, ${temp(hour.tempC)}")
                    hour.feelsLikeC?.let { append(", feels like ${temp(it)}") }
                    append(", rain chance ${hour.chanceOfRain}%")
                    hour.precipitationMm?.takeIf { it > 0 }?.let { append(", ${WeatherFormat.precipitation(it, units.precipitation, localizeDigits = false)}") }
                    hour.windKph?.let { append(", wind ${wind(it)}") }
                    if (!compact) {
                        hour.windGustKph?.let { append(", gusts ${wind(it)}") }
                        hour.humidity?.let { append(", humidity $it%") }
                    }
                    hour.uvIndex?.takeIf { it >= 1 }?.let { append(", UV ${Math.round(it)}") }
                    appendLine()
                }
                appendLine("The hourly forecast ends at ${minute.at(hours.last().timeMillis + HOUR_MS)}.")
            }
            if (days.isNotEmpty()) {
                appendLine()
                appendLine("Daily forecast:")
                days.forEach { item ->
                    append("${day.at(item.dayMillis)}: ${name(item.condition)}, high ${temp(item.highC)}, low ${temp(item.lowC)}, rain chance ${item.chanceOfRain}%")
                    item.precipitationMm?.takeIf { it > 0 }?.let { append(", ${WeatherFormat.precipitation(it, units.precipitation, localizeDigits = false)}") }
                    item.windMaxKph?.let { append(", wind up to ${wind(it)}") }
                    item.uvIndex?.takeIf { it >= 1 }?.let { append(", UV ${Math.round(it)}") }
                    val rise = item.sunriseMillis
                    val set = item.sunsetMillis
                    if (rise != null && set != null) append(", sunrise ${clock.at(rise)}, sunset ${clock.at(set)}")
                    appendLine()
                }
            }
            if (guidance.isNotEmpty()) {
                appendLine()
                appendLine("The app already worked these out from the hourly forecast:")
                guidance.forEach { appendLine(it) }
            }
        }.trim()
    }
}
