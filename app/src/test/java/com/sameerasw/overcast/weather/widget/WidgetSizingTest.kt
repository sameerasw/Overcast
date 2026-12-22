package com.sameerasw.overcast.weather.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSizingTest {
    @Test fun spacingSurvivesResizeWithoutCrowdingOutContent() {
        val requested = WIDGET_SPACING_MAX.dp
        assertEquals(14.dp, DpSize(80.dp, 70.dp).fitSpacing(requested))
        assertEquals(requested, DpSize(399.dp, 252.dp).fitSpacing(requested))
        assertEquals(8.dp, DpSize(80.dp, 70.dp).fitSpacing(8.dp))
    }

    @Test fun conditionMovesBesideTemperatureForShortOrWideRows() {
        assertTrue(useInlineWeather(155.dp, 47.dp))
        assertTrue(useInlineWeather(371.dp, 135.dp))
        assertTrue(useInlineWeather(155.dp, 69.dp))
        assertTrue(!useInlineWeather(155.dp, 135.dp))
        assertTrue(!useInlineWeather(68.dp, 42.dp))
    }

    @Test fun pickerIncludesBothDefaultAndLargerTiles() {
        assertTrue(DpSize(110.dp, 110.dp) in squarePreview.sizes)
        assertTrue(DpSize(250.dp, 110.dp) in widePreview.sizes)
        assertTrue(widePreview.sizes.any { it.width >= 320.dp && it.height >= 150.dp })
        assertTrue(squarePreview.sizes.all { it.height >= 110.dp && it.width >= 110.dp })
    }
}
