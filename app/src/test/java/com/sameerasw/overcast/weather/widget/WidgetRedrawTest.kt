package com.sameerasw.overcast.weather.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRedrawTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val noon = 480_012 * hour

    @Test
    fun `redraws on the next hour or half hour`() {
        assertEquals(noon + 30 * minute, WidgetRedraw.nextRedrawAt(noon))
        assertEquals(noon + 30 * minute, WidgetRedraw.nextRedrawAt(noon + 29 * minute))
        assertEquals(noon + hour, WidgetRedraw.nextRedrawAt(noon + 30 * minute))
        assertEquals(noon + hour, WidgetRedraw.nextRedrawAt(noon + hour - 1))
    }

    @Test
    fun `unlocking again soon after a redraw does nothing`() {
        assertTrue(WidgetRedraw.dueOnUnlock(null, 0L))
        assertFalse(WidgetRedraw.dueOnUnlock(hour, hour + 4 * minute))
        assertTrue(WidgetRedraw.dueOnUnlock(hour, hour + 5 * minute))
    }
}
