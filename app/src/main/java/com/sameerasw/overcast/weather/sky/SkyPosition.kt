package com.sameerasw.overcast.weather.sky

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

enum class SkyBody { SUN, MOON, RADIANT, POLE }

class SkyTarget(val body: SkyBody, val rightAscension: Double = 0.0, val declination: Double = 0.0)

class SkyPosition(val azimuth: Double, val altitude: Double)

object SkyPositions {
    private const val DAY_MS = 86_400_000.0
    private const val UNIX_EPOCH_JD = 2440587.5
    private const val J2000_JD = 2451545.0

    fun of(target: SkyTarget, millis: Long, latitude: Double, longitude: Double): SkyPosition {
        val days = millis / DAY_MS + UNIX_EPOCH_JD - J2000_JD
        return when (target.body) {
            SkyBody.SUN -> sun(days, latitude, longitude)
            SkyBody.MOON -> moon(days, latitude, longitude)
            SkyBody.RADIANT -> horizontal(target.rightAscension, target.declination, days, latitude, longitude)
            SkyBody.POLE -> SkyPosition(if (latitude >= 0) 0.0 else 180.0, 10.0)
        }
    }

    private fun sun(days: Double, latitude: Double, longitude: Double): SkyPosition {
        val meanLongitude = 280.460 + 0.9856474 * days
        val anomaly = 357.528 + 0.9856003 * days
        val ecliptic = meanLongitude + 1.915 * sinDeg(anomaly) + 0.020 * sinDeg(2 * anomaly)
        return fromEcliptic(ecliptic, 0.0, days, latitude, longitude)
    }

    private fun moon(days: Double, latitude: Double, longitude: Double): SkyPosition {
        val meanLongitude = 218.316 + 13.176396 * days
        val anomaly = 134.963 + 13.064993 * days
        val node = 93.272 + 13.229350 * days
        val geocentric = fromEcliptic(meanLongitude + 6.289 * sinDeg(anomaly), 5.128 * sinDeg(node), days, latitude, longitude)
        // The moon is close enough that parallax lowers it by up to a degree.
        return SkyPosition(geocentric.azimuth, geocentric.altitude - 0.95 * cosDeg(geocentric.altitude))
    }

    private fun fromEcliptic(longitude: Double, latitude: Double, days: Double, observerLatitude: Double, observerLongitude: Double): SkyPosition {
        val tilt = 23.439 - 0.0000004 * days
        val rightAscension = atan2Deg(sinDeg(longitude) * cosDeg(tilt) - tan(Math.toRadians(latitude)) * sinDeg(tilt), cosDeg(longitude))
        val declination = asinDeg(sinDeg(latitude) * cosDeg(tilt) + cosDeg(latitude) * sinDeg(tilt) * sinDeg(longitude))
        return horizontal(rightAscension, declination, days, observerLatitude, observerLongitude)
    }

    private fun horizontal(rightAscension: Double, declination: Double, days: Double, latitude: Double, longitude: Double): SkyPosition {
        val hourAngle = 280.46061837 + 360.98564736629 * days + longitude - rightAscension
        val altitude = asinDeg(sinDeg(latitude) * sinDeg(declination) + cosDeg(latitude) * cosDeg(declination) * cosDeg(hourAngle))
        val azimuth = atan2Deg(
            -cosDeg(declination) * sinDeg(hourAngle),
            sinDeg(declination) * cosDeg(latitude) - cosDeg(declination) * cosDeg(hourAngle) * sinDeg(latitude),
        )
        return SkyPosition((azimuth + 360.0) % 360.0, altitude)
    }

    private fun sinDeg(value: Double) = sin(Math.toRadians(value))
    private fun cosDeg(value: Double) = cos(Math.toRadians(value))
    private fun asinDeg(value: Double) = Math.toDegrees(asin(value.coerceIn(-1.0, 1.0)))
    private fun atan2Deg(y: Double, x: Double) = Math.toDegrees(atan2(y, x))
}
