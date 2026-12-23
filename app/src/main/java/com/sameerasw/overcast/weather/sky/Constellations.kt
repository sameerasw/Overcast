package com.sameerasw.overcast.weather.sky

import android.content.Context
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Each pair of entries in segments is one line, as indices into the star catalogue.
class Constellation(val name: String, val segments: IntArray)

class Constellations private constructor(private val stars: StarCatalog, val all: List<Constellation>) {
    // Every pattern's lines in one array, for drawing them together.
    val segments: IntArray = all.flatMap { it.segments.asList() }.toIntArray()

    /** The pattern whose lines pass closest to an equatorial unit vector, if any is within reach. */
    fun nearest(x: Float, y: Float, z: Float, reachDegrees: Double): Constellation? {
        val reach = (2 * sin(Math.toRadians(reachDegrees / 2))).toFloat()
        return all.map { it to distance(it, x, y, z) }.minBy { it.second }.takeIf { it.second <= reach }?.first
    }

    fun centre(constellation: Constellation): FloatArray {
        val points = constellation.segments.distinct()
        val sum = floatArrayOf(
            points.sumOf { stars.x[it].toDouble() }.toFloat(),
            points.sumOf { stars.y[it].toDouble() }.toFloat(),
            points.sumOf { stars.z[it].toDouble() }.toFloat(),
        )
        val length = sqrt(sum[0] * sum[0] + sum[1] * sum[1] + sum[2] * sum[2])
        return FloatArray(3) { sum[it] / length }
    }

    private fun distance(constellation: Constellation, x: Float, y: Float, z: Float): Float {
        val ends = constellation.segments
        var closest = Float.MAX_VALUE
        for (i in ends.indices step 2) {
            val a = ends[i]
            val b = ends[i + 1]
            val dx = stars.x[b] - stars.x[a]
            val dy = stars.y[b] - stars.y[a]
            val dz = stars.z[b] - stars.z[a]
            val along = (((x - stars.x[a]) * dx + (y - stars.y[a]) * dy + (z - stars.z[a]) * dz) / (dx * dx + dy * dy + dz * dz)).coerceIn(0f, 1f)
            val px = x - stars.x[a] - along * dx
            val py = y - stars.y[a] - along * dy
            val pz = z - stars.z[a] - along * dz
            closest = minOf(closest, sqrt(px * px + py * py + pz * pz))
        }
        return closest
    }

    companion object {
        // Each row is a name followed by strokes, each a chain of star ids joined by dashes.
        private const val ASSET = "constellations.csv"

        @Volatile private var cached: Constellations? = null

        suspend fun load(context: Context, stars: StarCatalog): Constellations = cached ?: withContext(Dispatchers.IO) {
            val indexOf = stars.ids.withIndex().associate { it.value to it.index }
            val all = context.assets.open(ASSET).bufferedReader().useLines { lines ->
                lines.map { line ->
                    val parts = line.split(',')
                    val ends = parts.drop(1).flatMap { stroke ->
                        stroke.split('-').map { indexOf.getValue(it.toInt()) }.zipWithNext().flatMap { listOf(it.first, it.second) }
                    }
                    Constellation(parts[0], ends.toIntArray())
                }.toList()
            }
            Constellations(stars, all).also { cached = it }
        }
    }
}
