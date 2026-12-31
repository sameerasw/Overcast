package com.sameerasw.overcast.weather.alerts

import com.sameerasw.overcast.weather.model.WeatherAlert
import kotlin.math.abs

// Folds official earthquake and tsunami warnings together with the quake they're about. The official wording stays untouched.
object AlertMerge {
    private const val EARLY_MS = 10 * 60_000L
    private const val LATE_MS = 12 * 60 * 60_000L
    private val seismic = Regex("earthquake|seismic|tsunami", RegexOption.IGNORE_CASE)

    fun merge(warnings: List<WeatherAlert>, quakes: List<WeatherAlert>): List<WeatherAlert> {
        val matches = warnings.mapNotNull { warning -> quakeFor(warning, quakes)?.let { warning to it } }
        val merged = matches.groupBy({ it.second }, { it.first }).map { (quake, about) ->
            val primary = about.maxBy { it.level }
            primary.copy(quake = quake.quake, tsunami = quake.tsunami, linked = about.filter { it !== primary } + quake)
        }
        val used = matches.flatMap { listOf(it.first.id, it.second.id) }.toSet()
        return merged + warnings.filterNot { it.id in used } + quakes.filterNot { it.id in used }
    }

    private fun quakeFor(warning: WeatherAlert, quakes: List<WeatherAlert>): WeatherAlert? {
        if (!seismic.containsMatchIn("${warning.event} ${warning.headline}")) return null
        val issued = warning.effectiveMillis
        return quakes
            .filter { quake ->
                val time = quake.occurredMillis ?: return@filter false
                issued == null || issued - time in -EARLY_MS..LATE_MS
            }
            .sortedBy { abs((issued ?: 0L) - (it.occurredMillis ?: 0L)) }
            .maxByOrNull { it.severity.ordinal }
    }
}
