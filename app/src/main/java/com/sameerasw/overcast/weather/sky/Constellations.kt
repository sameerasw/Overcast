package com.sameerasw.overcast.weather.sky

import android.content.Context
import com.sameerasw.overcast.R
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Each pair of entries in segments is one line, as indices into the star catalogue.
class Constellation(val name: String, val segments: IntArray) {
    fun label(context: Context): String = NAMES[name]?.let(context::getString) ?: name

    companion object {
        private val NAMES = mapOf(
            "Andromeda" to R.string.sky_constellation_andromeda,
            "Antlia" to R.string.sky_constellation_antlia,
            "Apus" to R.string.sky_constellation_apus,
            "Aquarius" to R.string.sky_constellation_aquarius,
            "Aquila" to R.string.sky_constellation_aquila,
            "Ara" to R.string.sky_constellation_ara,
            "Aries" to R.string.sky_constellation_aries,
            "Auriga" to R.string.sky_constellation_auriga,
            "Boötes" to R.string.sky_constellation_bootes,
            "Caelum" to R.string.sky_constellation_caelum,
            "Camelopardalis" to R.string.sky_constellation_camelopardalis,
            "Cancer" to R.string.sky_constellation_cancer,
            "Canes Venatici" to R.string.sky_constellation_canes_venatici,
            "Canis Major" to R.string.sky_constellation_canis_major,
            "Canis Minor" to R.string.sky_constellation_canis_minor,
            "Capricornus" to R.string.sky_constellation_capricornus,
            "Carina" to R.string.sky_constellation_carina,
            "Cassiopeia" to R.string.sky_constellation_cassiopeia,
            "Centaurus" to R.string.sky_constellation_centaurus,
            "Cepheus" to R.string.sky_constellation_cepheus,
            "Cetus" to R.string.sky_constellation_cetus,
            "Chamaeleon" to R.string.sky_constellation_chamaeleon,
            "Circinus" to R.string.sky_constellation_circinus,
            "Columba" to R.string.sky_constellation_columba,
            "Coma Berenices" to R.string.sky_constellation_coma_berenices,
            "Corona Australis" to R.string.sky_constellation_corona_australis,
            "Corona Borealis" to R.string.sky_constellation_corona_borealis,
            "Corvus" to R.string.sky_constellation_corvus,
            "Crater" to R.string.sky_constellation_crater,
            "Crux" to R.string.sky_constellation_crux,
            "Cygnus" to R.string.sky_constellation_cygnus,
            "Delphinus" to R.string.sky_constellation_delphinus,
            "Dorado" to R.string.sky_constellation_dorado,
            "Draco" to R.string.sky_constellation_draco,
            "Equuleus" to R.string.sky_constellation_equuleus,
            "Eridanus" to R.string.sky_constellation_eridanus,
            "Fornax" to R.string.sky_constellation_fornax,
            "Gemini" to R.string.sky_constellation_gemini,
            "Grus" to R.string.sky_constellation_grus,
            "Hercules" to R.string.sky_constellation_hercules,
            "Horologium" to R.string.sky_constellation_horologium,
            "Hydra" to R.string.sky_constellation_hydra,
            "Hydrus" to R.string.sky_constellation_hydrus,
            "Indus" to R.string.sky_constellation_indus,
            "Lacerta" to R.string.sky_constellation_lacerta,
            "Leo" to R.string.sky_constellation_leo,
            "Leo Minor" to R.string.sky_constellation_leo_minor,
            "Lepus" to R.string.sky_constellation_lepus,
            "Libra" to R.string.sky_constellation_libra,
            "Lupus" to R.string.sky_constellation_lupus,
            "Lynx" to R.string.sky_constellation_lynx,
            "Lyra" to R.string.sky_constellation_lyra,
            "Mensa" to R.string.sky_constellation_mensa,
            "Microscopium" to R.string.sky_constellation_microscopium,
            "Monoceros" to R.string.sky_constellation_monoceros,
            "Musca" to R.string.sky_constellation_musca,
            "Norma" to R.string.sky_constellation_norma,
            "Octans" to R.string.sky_constellation_octans,
            "Ophiuchus" to R.string.sky_constellation_ophiuchus,
            "Orion" to R.string.sky_constellation_orion,
            "Pavo" to R.string.sky_constellation_pavo,
            "Pegasus" to R.string.sky_constellation_pegasus,
            "Perseus" to R.string.sky_constellation_perseus,
            "Phoenix" to R.string.sky_constellation_phoenix,
            "Pictor" to R.string.sky_constellation_pictor,
            "Pisces" to R.string.sky_constellation_pisces,
            "Piscis Austrinus" to R.string.sky_constellation_piscis_austrinus,
            "Puppis" to R.string.sky_constellation_puppis,
            "Pyxis" to R.string.sky_constellation_pyxis,
            "Reticulum" to R.string.sky_constellation_reticulum,
            "Sagitta" to R.string.sky_constellation_sagitta,
            "Sagittarius" to R.string.sky_constellation_sagittarius,
            "Scorpius" to R.string.sky_constellation_scorpius,
            "Sculptor" to R.string.sky_constellation_sculptor,
            "Scutum" to R.string.sky_constellation_scutum,
            "Serpens" to R.string.sky_constellation_serpens,
            "Sextans" to R.string.sky_constellation_sextans,
            "Taurus" to R.string.sky_constellation_taurus,
            "Telescopium" to R.string.sky_constellation_telescopium,
            "Triangulum" to R.string.sky_constellation_triangulum,
            "Triangulum Australe" to R.string.sky_constellation_triangulum_australe,
            "Tucana" to R.string.sky_constellation_tucana,
            "Ursa Major" to R.string.sky_constellation_ursa_major,
            "Ursa Minor" to R.string.sky_constellation_ursa_minor,
            "Vela" to R.string.sky_constellation_vela,
            "Virgo" to R.string.sky_constellation_virgo,
            "Volans" to R.string.sky_constellation_volans,
            "Vulpecula" to R.string.sky_constellation_vulpecula,
        )
    }
}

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
