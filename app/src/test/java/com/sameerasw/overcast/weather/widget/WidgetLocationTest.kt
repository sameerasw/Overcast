package com.sameerasw.overcast.weather.widget

import com.sameerasw.overcast.weather.location.WeatherPlace
import com.sameerasw.overcast.weather.model.WeatherCondition
import com.sameerasw.overcast.weather.model.WeatherSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLocationTest {
    private val kandy = WidgetLocation.Place(WeatherPlace("Kandy", "Kandy, Central Province, Sri Lanka", 7.2906, 80.6337))

    @Test fun locationsSurviveSaving() {
        for (location in listOf(WidgetLocation.App, WidgetLocation.Device, kandy)) {
            assertEquals(location, WidgetLocation.decode(WidgetLocation.encode(location)))
        }
    }

    @Test fun widgetsWithoutALocationFollowTheApp() {
        assertEquals(WidgetLocation.App, WidgetLocation.decode(null))
        assertEquals(WidgetLocation.App, WidgetLocation.decode("not json"))
    }

    @Test fun severalLocationsSurviveSavingInOrder() {
        val places = listOf(kandy, WidgetLocation.Device, WidgetLocation.App)
        assertEquals(places, WidgetLocation.decodeAll(WidgetLocation.encodeAll(places)))
        assertEquals(emptyList<WidgetLocation>(), WidgetLocation.decodeAll(null))
        assertEquals(emptyList<WidgetLocation>(), WidgetLocation.decodeAll("not json"))
    }

    @Test fun addingPlacesSkipsRepeatsAndStopsAtTheLimit() {
        assertEquals(listOf(kandy, WidgetLocation.Device), listOf(kandy).withPlaces(listOf(kandy, WidgetLocation.Device)))
        val many = List(20) { WidgetLocation.Place(WeatherPlace("Place $it", "Place $it", it.toDouble(), 0.0)) }
        assertEquals(MAX_WIDGET_PLACES, listOf(kandy).withPlaces(many).size)
    }

    @Test fun weatherIsRefetchedWhenOldOrFromAnotherSource() {
        val snapshot = WeatherSnapshot(
            locationName = "Kandy", region = "", tempC = 24.0, feelsLikeC = 24.0, condition = WeatherCondition.CLEAR, conditionText = "Clear",
            isDay = true, humidity = null, windKph = 0.0, chanceOfRain = null, highC = 28.0, lowC = 20.0, hourly = emptyList(),
            alerts = emptyList(), updatedAt = 1_000L, providerId = "openmeteo",
        )
        val weather = PlaceWeather(snapshot, 7.2906, 80.6337, sourceId = "nws")
        assertTrue(weather.isFresh("nws", now = 5_000L, maxAgeMs = 5_000L))
        assertFalse(weather.isFresh("nws", now = 6_000L, maxAgeMs = 5_000L))
        assertFalse(weather.isFresh("metno", now = 5_000L, maxAgeMs = 5_000L))
    }
}
