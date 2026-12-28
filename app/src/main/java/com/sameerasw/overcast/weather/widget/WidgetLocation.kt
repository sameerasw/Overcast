package com.sameerasw.overcast.weather.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.google.gson.Gson
import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherLocation

sealed interface WidgetLocation {
    val key: String

    data object App : WidgetLocation {
        override val key = "app"
    }

    data object Device : WidgetLocation {
        override val key = "device"
    }

    data class Place(val place: WeatherPlace) : WidgetLocation {
        override val key: String get() = place.id
        internal val spot: WeatherLocation get() = WeatherLocation(place.latitude, place.longitude, place.name)
    }

    companion object {
        private val gson = Gson()

        internal fun encode(location: WidgetLocation): String = if (location is Place) gson.toJson(location.place) else location.key

        internal fun decode(value: String?): WidgetLocation = when (value) {
            null, App.key -> App
            Device.key -> Device
            else -> runCatching { gson.fromJson(value, WeatherPlace::class.java) }.getOrNull()?.let(::Place) ?: App
        }

        internal fun encodeAll(locations: List<WidgetLocation>): String = gson.toJson(locations.map(::encode))

        internal fun decodeAll(value: String?): List<WidgetLocation> =
            runCatching { gson.fromJson(value, Array<String>::class.java) }.getOrNull().orEmpty().map(::decode).distinctBy { it.key }
    }
}

internal fun List<WidgetLocation>.withPlaces(places: List<WidgetLocation>): List<WidgetLocation> =
    (this + places).distinctBy { it.key }.take(MAX_WIDGET_PLACES)

internal fun widgetLocation(context: Context, id: GlanceId): WidgetLocation =
    WidgetConfigStore(context).location(GlanceAppWidgetManager(context).getAppWidgetId(id))
