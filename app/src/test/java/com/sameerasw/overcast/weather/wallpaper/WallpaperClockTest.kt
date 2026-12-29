package com.sameerasw.overcast.weather.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Locale

class WallpaperClockTest {
    @Test fun controlsStartWithinTheirRangeUnderTheirOwnKey() {
        val controls = WallpaperClockControl.entries
        assertTrue(controls.all { it.default in it.range })
        assertEquals(controls.size, controls.map { it.key }.toSet().size)
    }

    @Test fun styleFallsBackToDefaults() {
        val style = WallpaperClockStyle(is24h = true, behindScene = false).with(WallpaperClockControl.WEIGHT, 300f)
        assertEquals(300f, style[WallpaperClockControl.WEIGHT], 0f)
        assertEquals(WallpaperClockControl.SIZE.default, style[WallpaperClockControl.SIZE], 0f)
        assertEquals("'wght' 300.0, 'wdth' 100.0, 'ROND' 100.0, 'GRAD' 0.0, 'slnt' 0.0", style.variation)
    }

    @Test fun textFollowsTheFormat() {
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val afternoon = Calendar.getInstance().apply { set(2027, Calendar.JANUARY, 1, 15, 7, 0) }.timeInMillis
            assertEquals("15:07", clockText(afternoon, is24h = true))
            assertEquals("03:07", clockText(afternoon, is24h = false))
        } finally {
            Locale.setDefault(locale)
        }
    }
}
