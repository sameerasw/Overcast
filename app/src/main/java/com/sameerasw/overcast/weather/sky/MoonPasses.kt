package com.sameerasw.overcast.weather.sky

import kotlin.math.abs

// When the moon is up at a place. The answer holds until it next rises or sets, so it's only worked out again then.
internal object MoonPasses {
    private const val MINUTE_MS = 60_000L
    private const val STEP_MS = 15 * MINUTE_MS
    private const val LONGEST_MS = 30 * 60 * MINUTE_MS
    private const val REMEMBERED = 8
    private const val SAME_PLACE_DEGREES = 0.01

    // Its upper edge shows a quarter of a degree before its middle does.
    private const val HORIZON = -0.25

    private val moon = SkyTarget(SkyBody.MOON)

    private class Span(val latitude: Double, val longitude: Double, val from: Long, val until: Long, val isUp: Boolean, val hasEnds: Boolean) {
        fun holds(millis: Long, latitude: Double, longitude: Double) = millis in from..until &&
            abs(latitude - this.latitude) < SAME_PLACE_DEGREES && abs(longitude - this.longitude) < SAME_PLACE_DEGREES
    }

    @Volatile private var recent = emptyList<Span>()

    // From 0 at moonrise to 1 at moonset, or null while the moon is down.
    fun progress(millis: Long, latitude: Double, longitude: Double): Float? {
        val span = recent.firstOrNull { it.holds(millis, latitude, longitude) }
            ?: spanAt(millis, latitude, longitude).also { recent = (listOf(it) + recent).take(REMEMBERED) }
        return when {
            !span.isUp -> null
            // Near the poles it can stay up for days.
            !span.hasEnds -> 0.5f
            else -> ((millis - span.from).toFloat() / (span.until - span.from).coerceAtLeast(1L)).coerceIn(0f, 1f)
        }
    }

    private fun spanAt(millis: Long, latitude: Double, longitude: Double): Span {
        fun isUp(time: Long) = SkyPositions.of(moon, time, latitude, longitude).altitude > HORIZON
        val up = isUp(millis)
        fun edge(step: Long): Long? {
            var inside = millis
            while (abs(inside - millis) < LONGEST_MS) {
                var outside = inside + step
                if (isUp(outside) == up) {
                    inside = outside
                    continue
                }
                while (abs(outside - inside) > MINUTE_MS) {
                    val middle = (inside + outside) / 2
                    if (isUp(middle) == up) inside = middle else outside = middle
                }
                return inside
            }
            return null
        }
        val from = edge(-STEP_MS)
        val until = edge(STEP_MS)
        return Span(latitude, longitude, from ?: millis, until ?: (millis + STEP_MS), up, hasEnds = from != null && until != null)
    }
}
