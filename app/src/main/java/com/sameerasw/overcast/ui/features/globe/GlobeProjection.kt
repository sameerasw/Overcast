package com.sameerasw.overcast.ui.features.globe

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal class UnitPoint(val x: Float, val y: Float, val z: Float) {
    companion object {
        fun of(latitude: Double, longitude: Double): UnitPoint {
            val lat = Math.toRadians(latitude)
            val lon = Math.toRadians(longitude)
            return UnitPoint((cos(lat) * cos(lon)).toFloat(), (cos(lat) * sin(lon)).toFloat(), sin(lat).toFloat())
        }
    }
}

// Orthographic view of the unit sphere from above the given point: x to the right, y up, depth towards the viewer.
internal class GlobeProjection(latitude: Float, longitude: Float) {
    private val sinLat = sin(Math.toRadians(latitude.toDouble())).toFloat()
    private val cosLat = cos(Math.toRadians(latitude.toDouble())).toFloat()
    private val sinLon = sin(Math.toRadians(longitude.toDouble())).toFloat()
    private val cosLon = cos(Math.toRadians(longitude.toDouble())).toFloat()

    fun x(px: Float, py: Float): Float = py * cosLon - px * sinLon

    fun y(px: Float, py: Float, pz: Float): Float = cosLat * pz - sinLat * (px * cosLon + py * sinLon)

    fun depth(px: Float, py: Float, pz: Float): Float = sinLat * pz + cosLat * (px * cosLon + py * sinLon)
}

internal fun wrapDegrees(degrees: Float): Float {
    val wrapped = degrees % 360f
    return when {
        wrapped > 180f -> wrapped - 360f
        wrapped <= -180f -> wrapped + 360f
        else -> wrapped
    }
}

internal fun wrapRadians(radians: Float): Float {
    val full = (2 * PI).toFloat()
    var wrapped = radians % full
    if (wrapped > PI) wrapped -= full
    if (wrapped <= -PI) wrapped += full
    return wrapped
}

// Radians clockwise from up. Upright around the middle of the globe, easing to point away from its centre towards the rim.
internal fun outwardAngle(x: Float, y: Float): Float {
    val distance = hypot(x, y)
    if (distance <= UPRIGHT_RADIUS) return 0f
    val t = ((distance - UPRIGHT_RADIUS) / (OUTWARD_RADIUS - UPRIGHT_RADIUS)).coerceAtMost(1f)
    val outward = t * t * (3f - 2f * t)
    return atan2(x / distance * outward, y / distance * outward + 1f - outward)
}

private const val UPRIGHT_RADIUS = 0.35f
private const val OUTWARD_RADIUS = 0.7f

internal class LandRing(val longitude: FloatArray, val latitude: FloatArray) {
    val size: Int get() = longitude.size
    val x = FloatArray(size)
    val y = FloatArray(size)
    val z = FloatArray(size)

    init {
        for (i in 0 until size) {
            val point = UnitPoint.of(latitude[i].toDouble(), longitude[i].toDouble())
            x[i] = point.x
            y[i] = point.y
            z[i] = point.z
        }
    }

    fun contains(lat: Float, lon: Float): Boolean {
        var inside = false
        var j = size - 1
        for (i in 0 until size) {
            if ((latitude[i] > lat) != (latitude[j] > lat)) {
                val crossing = longitude[i] + (lat - latitude[i]) / (latitude[j] - latitude[i]) * (longitude[j] - longitude[i])
                if (lon < crossing) inside = !inside
            }
            j = i
        }
        return inside
    }

    companion object {
        fun parse(line: String): LandRing? {
            val points = line.trim().split(' ').filter { it.isNotEmpty() }.map { it.split(',') }
            if (points.size < 3) return null
            return LandRing(FloatArray(points.size) { points[it][0].toFloat() }, FloatArray(points.size) { points[it][1].toFloat() })
        }
    }
}

internal interface OutlineSink {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun close()
    fun disc()
}

/**
 * Traces a ring for an even-odd fill. Points behind the globe slide out to its rim, which turns the fill inside out
 * when the ring also covers the spot directly opposite the viewer; adding the whole disc flips it back.
 */
internal fun traceRing(ring: LandRing, projection: GlobeProjection, latitude: Float, longitude: Float, sink: OutlineSink) {
    var anyVisible = false
    var anyHidden = false
    for (i in 0 until ring.size) {
        if (projection.depth(ring.x[i], ring.y[i], ring.z[i]) >= 0f) anyVisible = true else anyHidden = true
        if (anyVisible && anyHidden) break
    }
    if (!anyVisible) return

    var rim = Float.NaN
    for (i in 0..ring.size) {
        val k = i % ring.size
        val px = projection.x(ring.x[k], ring.y[k])
        val py = projection.y(ring.x[k], ring.y[k], ring.z[k])
        if (projection.depth(ring.x[k], ring.y[k], ring.z[k]) >= 0f) {
            if (i == 0) sink.moveTo(px, py) else sink.lineTo(px, py)
            rim = Float.NaN
            continue
        }
        val angle = atan2(py, px)
        if (!rim.isNaN()) {
            val delta = wrapRadians(angle - rim)
            val steps = (abs(delta) / RIM_STEP).toInt()
            for (s in 1..steps) {
                val between = rim + delta * s / (steps + 1)
                sink.lineTo(cos(between), sin(between))
            }
        }
        if (i == 0) sink.moveTo(cos(angle), sin(angle)) else sink.lineTo(cos(angle), sin(angle))
        rim = angle
    }
    sink.close()
    if (anyHidden && ring.contains(-latitude, wrapDegrees(longitude + 180f))) sink.disc()
}

private const val RIM_STEP = 0.035f
