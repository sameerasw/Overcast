package com.sameerasw.overcast.weather.provider

// Corners as latitude to longitude, in order around the area.
internal fun List<Pair<Double, Double>>.encloses(latitude: Double, longitude: Double): Boolean {
    var inside = false
    var previous = last()
    for (point in this) {
        val crosses = (point.first > latitude) != (previous.first > latitude)
        if (crosses && longitude < (previous.second - point.second) * (latitude - point.first) / (previous.first - point.first) + point.second) {
            inside = !inside
        }
        previous = point
    }
    return inside
}
