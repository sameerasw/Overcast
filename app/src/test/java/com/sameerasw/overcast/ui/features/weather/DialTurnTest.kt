package com.sameerasw.overcast.ui.features.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DialTurnTest {
    @Test fun everyStepLandsOnItsOwnTime() {
        for (turn in listOf(0f, 200f, 725f, -90f)) {
            for (minutes in 0 until 1440 step 30) assertEquals(minutes, minutesAhead(turnFor(minutes, turn)))
        }
    }

    @Test fun staysOnTheSameTurn() {
        assertTrue(abs(turnFor(1410, 725f) - 725f) < 360f)
        assertTrue(abs(turnFor(30, -90f) + 90f) < 360f)
    }

    @Test fun theLastStepStopsBeforeWrappingToNow() {
        assertEquals(1439, minutesAhead(turnFor(1440, 0f)))
    }
}
