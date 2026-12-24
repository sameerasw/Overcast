package com.sameerasw.overcast.weather.notify

import com.sameerasw.overcast.weather.model.DailyForecast
import com.sameerasw.overcast.weather.model.HourlyForecast
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal class TomorrowOutlook(
    val date: LocalDate,
    val highC: Double,
    val lowC: Double,
    val condition: WeatherCondition,
    val hours: List<HourlyForecast>,
    val colderByC: Double?,
    val muchWetter: Boolean,
) {
    companion object {
        private const val HALF_DAY_MS = 12 * 60 * 60_000L
        private const val MIN_HOURS = 12
        private const val MUCH_COLDER_C = 5.0
        private const val MUCH_WETTER_MM = 5.0
        private const val WET_CHANCE = 70
        private const val DRY_CHANCE = 30

        fun of(snapshot: WeatherSnapshot, now: Long, zone: ZoneId): TomorrowOutlook? {
            fun date(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
            val today = date(now)
            val tomorrow = today.plusDays(1)
            // Some sources start their days at midnight UTC, so a day is known by its middle.
            fun daily(date: LocalDate) = snapshot.daily.orEmpty().firstOrNull { date(it.dayMillis + HALF_DAY_MS) == date }
            val hours = snapshot.hourly.filter { date(it.timeMillis) == tomorrow }
            val day = daily(tomorrow) ?: summarise(hours) ?: return null
            val before = daily(today)
            return TomorrowOutlook(
                date = tomorrow,
                highC = day.highC,
                lowC = day.lowC,
                condition = day.condition,
                hours = hours,
                colderByC = before?.let { it.highC - day.highC }?.takeIf { it >= MUCH_COLDER_C },
                muchWetter = before != null && muchWetter(before, day),
            )
        }

        private fun muchWetter(today: DailyForecast, tomorrow: DailyForecast): Boolean {
            val before = today.precipitationMm
            val after = tomorrow.precipitationMm
            return if (before != null && after != null) {
                after - before >= MUCH_WETTER_MM
            } else {
                tomorrow.chanceOfRain >= WET_CHANCE && today.chanceOfRain <= DRY_CHANCE
            }
        }

        private fun summarise(hours: List<HourlyForecast>): DailyForecast? {
            if (hours.size < MIN_HOURS) return null
            val daytime = hours.filter { it.isDay }.ifEmpty { hours }
            return DailyForecast(
                dayMillis = hours.first().timeMillis,
                highC = hours.maxOf { it.tempC },
                lowC = hours.minOf { it.tempC },
                condition = daytime.groupingBy { it.condition }.eachCount().maxBy { it.value }.key,
                chanceOfRain = hours.maxOf { it.chanceOfRain },
            )
        }
    }
}
