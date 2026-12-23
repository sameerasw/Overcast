package com.sameerasw.overcast.weather.scene

import com.sameerasw.overcast.weather.model.CityResult
import java.net.URLEncoder
import java.util.Locale

object SceneContribution {
    private const val NEW_ISSUE = "https://github.com/sameerasw/Overcast/issues/new"
    private const val TEMPLATE = "scene_contribution.yml"

    // The keys match the field ids in .github/ISSUE_TEMPLATE/scene_contribution.yml.
    fun issueUrl(place: CityResult): String {
        val fields = listOf(
            "template" to TEMPLATE,
            "title" to "[Scene]: ${place.name}",
            "place" to place.name,
            "country" to place.country,
            "coordinates" to String.format(Locale.US, "%.4f, %.4f", place.latitude, place.longitude),
        )
        return fields.joinToString("&", prefix = "$NEW_ISSUE?") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
    }
}
