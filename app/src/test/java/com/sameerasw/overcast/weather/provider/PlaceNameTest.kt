package com.sameerasw.overcast.weather.provider

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceNameTest {
    @Test
    fun preciseLocationsUseTheLocality() {
        assertEquals("Noida", ProviderHttp.placeName(city = "Dadri", locality = "Noida", precise = true))
        assertEquals("Kandy", ProviderHttp.placeName(city = "Kandy", locality = "", precise = true))
    }

    @Test
    fun roughLocationsKeepTheCity() {
        assertEquals("London", ProviderHttp.placeName(city = "London", locality = "Croydon", precise = false))
        assertEquals("Homagama", ProviderHttp.placeName(city = "", locality = "Homagama", precise = false))
    }
}
