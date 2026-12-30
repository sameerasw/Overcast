package com.sameerasw.overcast.weather.provider

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenMeteoDailyTest {
    private val provider = OpenMeteoProvider()

    @Test
    fun todayValueNeverBorrowsFromALaterDay() {
        val daily = JSONObject("""{"temperature_2m_max":[21.0,30.0],"temperature_2m_min":[null,18.0]}""")

        assertEquals(21.0, provider.todayValue(daily, "temperature_2m_max", 15.0), 0.0)
        assertEquals(15.0, provider.todayValue(daily, "temperature_2m_min", 15.0), 0.0)
    }

    @Test
    fun todayValueFallsBackWhenTheArrayIsMissing() {
        assertEquals(15.0, provider.todayValue(JSONObject(), "temperature_2m_max", 15.0), 0.0)
    }
}
