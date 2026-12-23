package com.sameerasw.overcast.weather.sky

import android.content.Context
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Unit vectors towards each star, brightest first. The id is the star's HR number in the Yale Bright Star Catalogue.
class StarCatalog private constructor(
    val ids: IntArray,
    val x: FloatArray,
    val y: FloatArray,
    val z: FloatArray,
    val magnitude: FloatArray,
    val colorIndex: FloatArray,
) {
    val size: Int get() = ids.size

    companion object {
        // Columns are id, right ascension, declination, magnitude and B-V, with positions precessed to the 2030 equinox.
        private const val ASSET = "stars.csv"

        @Volatile private var cached: StarCatalog? = null

        suspend fun load(context: Context): StarCatalog = cached ?: withContext(Dispatchers.IO) {
            val rows = context.assets.open(ASSET).bufferedReader().useLines { lines -> lines.map { it.split(',') }.toList() }
            val ascension = DoubleArray(rows.size) { Math.toRadians(rows[it][1].toDouble()) }
            val declination = DoubleArray(rows.size) { Math.toRadians(rows[it][2].toDouble()) }
            StarCatalog(
                ids = IntArray(rows.size) { rows[it][0].toInt() },
                x = FloatArray(rows.size) { (cos(declination[it]) * cos(ascension[it])).toFloat() },
                y = FloatArray(rows.size) { (cos(declination[it]) * sin(ascension[it])).toFloat() },
                z = FloatArray(rows.size) { sin(declination[it]).toFloat() },
                magnitude = FloatArray(rows.size) { rows[it][3].toFloat() },
                colorIndex = FloatArray(rows.size) { rows[it][4].toFloat() },
            ).also { cached = it }
        }
    }
}
