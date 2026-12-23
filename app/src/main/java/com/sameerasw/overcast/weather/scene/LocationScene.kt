package com.sameerasw.overcast.weather.scene

sealed interface LocationScene {
    data class Generic(val type: SceneType) : LocationScene
    data class Place(val place: PlaceScene) : LocationScene

    companion object {
        private const val PLACE_PREFIX = "place:"

        fun simulationId(place: PlaceScene): String = PLACE_PREFIX + place.id

        fun simulated(id: String, places: List<PlaceScene>): LocationScene? =
            if (id.startsWith(PLACE_PREFIX)) {
                places.firstOrNull { it.id == id.removePrefix(PLACE_PREFIX) }?.let(::Place)
            } else {
                SceneType.entries.firstOrNull { it.name == id }?.let(::Generic)
            }
    }
}
