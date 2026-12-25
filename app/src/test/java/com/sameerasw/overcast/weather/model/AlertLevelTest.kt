package com.sameerasw.overcast.weather.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertLevelTest {
    private fun alert(headline: String, severity: AlertSeverity) = WeatherAlert("1", "Rain", headline, severity, "", null, null)

    @Test fun readsTheColourFromTheHeadline() {
        assertEquals(AlertLevel.YELLOW, AlertLevel.fromText("Heavy Rain Yellow Warning (Be Aware)"))
        assertEquals(AlertLevel.ORANGE, AlertLevel.fromText("Thunderstorms Amber Warning (Be Prepared)"))
        assertEquals(AlertLevel.ORANGE, AlertLevel.fromText("ගිගුරුම් සහිත වැසි තැඹිලි අනතුරු ඇඟවීම (සූදානම් වන්න)"))
        assertEquals(AlertLevel.YELLOW, AlertLevel.fromText("Heavy Rain மஞ்சள் எச்சரிக்கை (எச்சரிக்கையுடன் இருங்கள்)"))
        assertEquals(AlertLevel.RED, AlertLevel.fromText("Status Red - Wind warning"))
        assertEquals(AlertLevel.BLUE, AlertLevel.fromText("大风蓝色预警"))
    }

    @Test fun leavesNamesAlone() {
        listOf("Red Flag Warning", "Red River Flood Warning", "Orange County Flood Warning", "Severe Thunderstorm Warning").forEach {
            assertNull(it, AlertLevel.fromText(it))
        }
    }

    @Test fun readsMeteoalarmLevels() {
        assertEquals(AlertLevel.YELLOW, AlertLevel.fromAwarenessLevel("2; yellow; Moderate"))
        assertEquals(AlertLevel.RED, AlertLevel.fromAwarenessLevel("4; red; Extreme"))
        assertNull(AlertLevel.fromAwarenessLevel("unknown"))
    }

    @Test fun fallsBackToTheSeverity() {
        assertEquals(AlertLevel.RED, alert("Rain", AlertSeverity.EXTREME).level)
        assertTrue(alert("Amber Warning", AlertSeverity.UNKNOWN).isUrgent)
        assertTrue(!alert("Yellow Warning", AlertSeverity.MODERATE).isUrgent)
    }
}
