package com.sameerasw.overcast.weather.aqi

import androidx.annotation.Keep

@Keep
data class AqiData(
    val aqi: Int?,
    val pm25: Double?,
    val pm10: Double?,
    val ozone: Double?,
    val no2: Double?,
    val pollen: Map<PollenType, Double> = emptyMap(),
    val euAqi: Int? = null,
    val dust: Double? = null,
    val co: Double? = null,
    val so2: Double? = null,
    val forecast: List<AqiHour> = emptyList(),
) {
    val category: AqiCategory get() = AqiCategory.from(aqi)
}

@Keep
data class AqiHour(val timeMillis: Long, val aqi: Int)

@Keep
enum class PollenType(val field: String) {
    ALDER("alder_pollen"),
    BIRCH("birch_pollen"),
    GRASS("grass_pollen"),
    MUGWORT("mugwort_pollen"),
    OLIVE("olive_pollen"),
    RAGWEED("ragweed_pollen"),
}

// Grains per m³; shared thresholds across species keep the scale simple.
@Keep
enum class PollenLevel {
    NONE,
    LOW,
    MODERATE,
    HIGH,
    VERY_HIGH,
    ;

    companion object {
        fun from(grains: Double): PollenLevel = when {
            grains < 1 -> NONE
            grains < 10 -> LOW
            grains < 50 -> MODERATE
            grains < 200 -> HIGH
            else -> VERY_HIGH
        }
    }
}

@Keep
enum class AqiCategory {
    GOOD,
    MODERATE,
    SENSITIVE,
    UNHEALTHY,
    VERY_UNHEALTHY,
    HAZARDOUS,
    UNKNOWN,
    ;

    companion object {
        fun from(aqi: Int?): AqiCategory = when {
            aqi == null -> UNKNOWN
            aqi <= 50 -> GOOD
            aqi <= 100 -> MODERATE
            aqi <= 150 -> SENSITIVE
            aqi <= 200 -> UNHEALTHY
            aqi <= 300 -> VERY_UNHEALTHY
            else -> HAZARDOUS
        }
    }
}
