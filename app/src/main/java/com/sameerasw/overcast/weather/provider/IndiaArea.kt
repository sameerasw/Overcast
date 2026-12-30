package com.sameerasw.overcast.weather.provider

// A hand-drawn outline, close enough to leave out neighbouring cities but not to settle places right on the border.
internal object IndiaArea {
    private val MAINLAND = listOf(
        23.4 to 67.8, 25.0 to 70.0, 25.9 to 69.9, 27.6 to 69.3, 28.3 to 71.7, 29.3 to 72.8,
        30.4 to 73.8, 31.1 to 74.4, 31.7 to 74.4, 32.5 to 74.5, 33.1 to 73.8, 34.8 to 73.6,
        35.6 to 76.0, 35.7 to 80.4, 32.4 to 79.6, 31.0 to 79.2, 30.5 to 81.2, 28.7 to 80.2,
        28.35 to 81.4, 27.55 to 83.3, 27.55 to 84.1, 26.65 to 85.1, 26.4 to 86.8, 26.4 to 88.0,
        28.2 to 88.0, 28.2 to 88.85, 27.0 to 88.95, 26.7 to 92.0, 28.0 to 91.5, 29.6 to 95.0,
        29.6 to 96.4, 28.0 to 97.5, 26.6 to 96.3, 25.0 to 94.8, 23.8 to 94.2, 23.9 to 93.4,
        21.8 to 93.2, 21.8 to 92.5, 23.5 to 92.2, 22.9 to 91.5, 23.8 to 91.05, 24.4 to 92.0,
        24.95 to 92.5, 25.3 to 90.0, 25.8 to 89.7, 26.4 to 89.0, 25.8 to 88.1, 25.65 to 88.45,
        25.2 to 88.5, 24.6 to 88.05, 24.2 to 88.4, 24.05 to 88.72, 23.75 to 88.65, 23.2 to 89.0,
        21.4 to 89.2, 20.0 to 87.2, 15.5 to 81.0, 13.0 to 80.5, 10.2 to 80.0, 9.05 to 79.55,
        7.8 to 77.9, 8.0 to 76.8, 15.0 to 73.4, 20.5 to 72.4, 20.5 to 70.5, 22.2 to 68.6,
    )

    fun contains(latitude: Double, longitude: Double): Boolean =
        isAndamanNicobar(latitude, longitude) || isLakshadweep(latitude, longitude) || isMainland(latitude, longitude)

    private fun isAndamanNicobar(latitude: Double, longitude: Double) = latitude in 6.5..14.0 && longitude in 92.0..94.5

    private fun isLakshadweep(latitude: Double, longitude: Double) = latitude in 8.0..12.5 && longitude in 71.5..74.2

    private fun isMainland(latitude: Double, longitude: Double): Boolean {
        var inside = false
        var previous = MAINLAND.last()
        for (point in MAINLAND) {
            val crosses = (point.first > latitude) != (previous.first > latitude)
            if (crosses && longitude < (previous.second - point.second) * (latitude - point.first) / (previous.first - point.first) + point.second) {
                inside = !inside
            }
            previous = point
        }
        return inside
    }
}
