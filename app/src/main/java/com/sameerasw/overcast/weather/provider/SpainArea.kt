package com.sameerasw.overcast.weather.provider

// A hand-drawn outline, close enough to leave out neighbouring cities but not to settle places right on the border.
internal object SpainArea {
    private val MAINLAND = listOf(
        43.38 to -1.75, 43.55 to -3.8, 43.75 to -5.8, 43.95 to -7.7, 43.4 to -8.5, 43.1 to -9.45,
        42.4 to -9.05, 41.87 to -8.95, 42.03 to -8.65, 42.16 to -8.2, 41.82 to -8.22, 41.92 to -7.95,
        41.83 to -7.45, 41.96 to -6.55, 41.68 to -6.55, 41.55 to -6.2, 41.35 to -6.4, 41.03 to -6.93,
        40.25 to -6.85, 40.0 to -6.9, 39.66 to -7.02, 39.66 to -7.55, 39.45 to -7.3, 39.1 to -7.0,
        38.75 to -7.1, 38.42 to -7.33, 38.2 to -7.1, 38.0 to -7.0, 37.95 to -7.28, 37.55 to -7.52,
        37.15 to -7.41, 36.95 to -6.9, 36.0 to -6.2, 35.97 to -5.6, 36.35 to -4.8, 36.6 to -3.5,
        36.6 to -2.1, 37.5 to -0.7, 38.3 to -0.3, 38.75 to 0.3, 39.5 to -0.2, 40.6 to 0.7,
        41.2 to 1.9, 41.8 to 3.3, 42.42 to 3.35, 42.45 to 2.7, 42.46 to 1.98, 42.5 to 1.75,
        42.43 to 1.45, 42.6 to 1.42, 42.72 to 1.35, 42.87 to 0.7, 42.7 to 0.0, 42.95 to -0.75,
        43.05 to -1.45, 43.3 to -1.6,
    )

    fun contains(latitude: Double, longitude: Double): Boolean =
        MAINLAND.encloses(latitude, longitude) || isBalearic(latitude, longitude) || isCanary(latitude, longitude) ||
            isCeuta(latitude, longitude) || isMelilla(latitude, longitude)

    private fun isBalearic(latitude: Double, longitude: Double) = latitude in 38.6..40.15 && longitude in 1.1..4.4

    private fun isCanary(latitude: Double, longitude: Double) = latitude in 27.5..29.5 && longitude in -18.3..-13.3

    private fun isCeuta(latitude: Double, longitude: Double) = latitude in 35.85..35.93 && longitude in -5.4..-5.26

    private fun isMelilla(latitude: Double, longitude: Double) = latitude in 35.25..35.33 && longitude in -2.98..-2.9
}
