package com.sameerasw.overcast.weather.sky

import com.sameerasw.overcast.weather.MoonPhase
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
    private const val DELTA_T_DAYS = 69.0 / 86_400.0
    private const val EARTH_RADIUS_KM = 6378.14

    fun of(target: SkyTarget, millis: Long, latitude: Double, longitude: Double): SkyPosition {
        val days = millis / DAY_MS + UNIX_EPOCH_JD - J2000_JD
        return when (target.body) {
            SkyBody.SUN -> sun(days, latitude, longitude)
            SkyBody.MOON -> moon(days, latitude, longitude)
            SkyBody.RADIANT -> horizontal(target.rightAscension, target.declination, days, latitude, longitude)
            SkyBody.POLE -> SkyPosition(if (latitude >= 0) 0.0 else 180.0, 10.0)
        }
    }

    // Rows turn an equatorial unit vector into east, north and up. The offset rotates the horizon, for magnetic declination.
    fun starTurn(millis: Long, latitude: Double, longitude: Double, azimuthOffset: Double): FloatArray {
        val days = millis / DAY_MS + UNIX_EPOCH_JD - J2000_JD
        val sidereal = siderealDegrees(days) + longitude
        val east = doubleArrayOf(-sinDeg(sidereal), cosDeg(sidereal), 0.0)
        val north = doubleArrayOf(-sinDeg(latitude) * cosDeg(sidereal), -sinDeg(latitude) * sinDeg(sidereal), cosDeg(latitude))
        val up = doubleArrayOf(cosDeg(latitude) * cosDeg(sidereal), cosDeg(latitude) * sinDeg(sidereal), sinDeg(latitude))
        val cosine = cosDeg(azimuthOffset)
        val sine = sinDeg(azimuthOffset)
        return FloatArray(9) {
            val column = it % 3
            when (it / 3) {
                0 -> east[column] * cosine - north[column] * sine
                1 -> north[column] * cosine + east[column] * sine
                else -> up[column]
            }.toFloat()
        }
    }

    private fun siderealDegrees(days: Double) = 280.46061837 + 360.98564736629 * days

    // Fraction of the lunar cycle, 0 at new moon and 0.5 at full.
    fun moonPhase(millis: Long): Double {
        val days = millis / DAY_MS + UNIX_EPOCH_JD - J2000_JD
        return MoonPhase.wrap((moonEcliptic(days).longitude - sunLongitude(days)) / 360.0)
    }

    private fun sunLongitude(days: Double): Double {
        val anomaly = 357.528 + 0.9856003 * days
        return 280.460 + 0.9856474 * days + 1.915 * sinDeg(anomaly) + 0.020 * sinDeg(2 * anomaly)
    }

    private fun sun(days: Double, latitude: Double, longitude: Double): SkyPosition =
        fromEcliptic(sunLongitude(days), 0.0, days, latitude, longitude)

    private class MoonEcliptic(val longitude: Double, val latitude: Double, val distanceKm: Double)

    // Meeus, Astronomical Algorithms, chapter 47, without the terms below about 0.01 degrees.
    private fun moonEcliptic(days: Double): MoonEcliptic {
        val t = days + DELTA_T_DAYS
        val d = 297.8501921 + 12.19074912 * t
        val m = 357.5291092 + 0.98560028 * t
        val mm = 134.9633964 + 13.06499295 * t
        val f = 93.2720950 + 13.22935024 * t
        val longitude = 218.3164477 + 13.17639648 * t +
            6.288774 * sinDeg(mm) + 1.274027 * sinDeg(2 * d - mm) + 0.658314 * sinDeg(2 * d) +
            0.213618 * sinDeg(2 * mm) - 0.185116 * sinDeg(m) - 0.114332 * sinDeg(2 * f) +
            0.058793 * sinDeg(2 * d - 2 * mm) + 0.057066 * sinDeg(2 * d - m - mm) + 0.053322 * sinDeg(2 * d + mm) +
            0.045758 * sinDeg(2 * d - m) - 0.040923 * sinDeg(m - mm) - 0.034720 * sinDeg(d) -
            0.030383 * sinDeg(m + mm) + 0.015327 * sinDeg(2 * d - 2 * f) - 0.012528 * sinDeg(mm + 2 * f) +
            0.010980 * sinDeg(mm - 2 * f) + 0.010675 * sinDeg(4 * d - mm) + 0.010034 * sinDeg(3 * mm)
        val latitude = 5.128122 * sinDeg(f) + 0.280602 * sinDeg(mm + f) + 0.277693 * sinDeg(mm - f) +
            0.173237 * sinDeg(2 * d - f) + 0.055413 * sinDeg(2 * d - mm + f) + 0.046271 * sinDeg(2 * d - mm - f) +
            0.032573 * sinDeg(2 * d + f) + 0.017198 * sinDeg(2 * mm + f) + 0.009266 * sinDeg(2 * d + mm - f)
        val distance = 385000.56 - 20905.355 * cosDeg(mm) - 3699.111 * cosDeg(2 * d - mm) -
            2955.968 * cosDeg(2 * d) - 569.925 * cosDeg(2 * mm)
        return MoonEcliptic(longitude, latitude, distance)
    }

    private fun moon(days: Double, latitude: Double, longitude: Double): SkyPosition {
        val moon = moonEcliptic(days)
        val geocentric = fromEcliptic(moon.longitude, moon.latitude, days, latitude, longitude)
        // The moon is close enough that parallax lowers it by up to a degree.
        val altitude = atan2Deg(sinDeg(geocentric.altitude) - EARTH_RADIUS_KM / moon.distanceKm, cosDeg(geocentric.altitude))
        return SkyPosition(geocentric.azimuth, altitude + refraction(altitude))
    }

    // Saemundsson's formula, which breaks down below the horizon.
    private fun refraction(altitude: Double): Double =
        if (altitude < -1.0) 0.0 else 0.017 / tan(Math.toRadians(altitude + 10.3 / (altitude + 5.11)))

    private fun fromEcliptic(longitude: Double, latitude: Double, days: Double, observerLatitude: Double, observerLongitude: Double): SkyPosition {
        val tilt = 23.439 - 0.0000004 * days
        val rightAscension = atan2Deg(sinDeg(longitude) * cosDeg(tilt) - tan(Math.toRadians(latitude)) * sinDeg(tilt), cosDeg(longitude))
        val declination = asinDeg(sinDeg(latitude) * cosDeg(tilt) + cosDeg(latitude) * sinDeg(tilt) * sinDeg(longitude))
        return horizontal(rightAscension, declination, days, observerLatitude, observerLongitude)
    }

    private fun horizontal(rightAscension: Double, declination: Double, days: Double, latitude: Double, longitude: Double): SkyPosition {
        val hourAngle = siderealDegrees(days) + longitude - rightAscension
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
