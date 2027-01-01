package com.sameerasw.overcast.weather.model

private const val HOUR_MS = 60 * 60 * 1000L

private val WET = setOf(
    WeatherCondition.DRIZZLE,
    WeatherCondition.RAIN,
    WeatherCondition.HEAVY_RAIN,
    WeatherCondition.SLEET,
    WeatherCondition.SNOW,
    WeatherCondition.HAIL,
    WeatherCondition.THUNDERSTORM,
)

fun List<DailyForecast>.withNights(
    hours: List<HourlyForecast>,
    dayStart: (DailyForecast) -> Long = { it.dayMillis },
): List<DailyForecast> = map { day ->
    if (day.nightCondition != null) return@map day
    val start = dayStart(day)
    val night = hours
        .dropWhile { it.timeMillis < start + 10 * HOUR_MS }
        .dropWhile { it.isDay }
        .takeWhile { !it.isDay }
    if (night.isEmpty() || night.first().timeMillis >= start + 30 * HOUR_MS) return@map day
    val wet = night.filter { it.condition in WET }
    val telling = if (wet.size * 4 >= night.size) wet else night
    day.copy(nightCondition = telling.groupingBy { it.condition }.eachCount().maxBy { it.value }.key)
}
