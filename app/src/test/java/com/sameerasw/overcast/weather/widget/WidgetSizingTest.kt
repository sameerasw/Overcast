package com.sameerasw.overcast.weather.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test fun detailsPanelFollowsTheWidgetShape() {
        val wide = detailsLayout(DpSize(360.dp, 170.dp), 18.dp, hasMetrics = true)
        assertTrue(wide.panel != null && !wide.stacked)
        assertEquals(3, wide.hourCount)
        assertTrue(wide.column.width + wide.panel!!.width < 360.dp)

        val tall = detailsLayout(DpSize(200.dp, 260.dp), 18.dp, hasMetrics = true)
        assertTrue(tall.stacked && tall.panel != null)
        assertTrue(tall.column.height + tall.panel!!.height < 260.dp)

        assertEquals(null, detailsLayout(DpSize(180.dp, 110.dp), 18.dp, hasMetrics = true).panel)
        assertEquals(null, detailsLayout(DpSize(360.dp, 170.dp), 18.dp, hasMetrics = false).panel)
        assertEquals(3, detailsLayout(DpSize(250.dp, 170.dp), 18.dp, hasMetrics = true).hourCount)
    }

    @Test fun stackSummaryDropsToTheTemperatureWhenSmall() {
        assertTrue(isCompactSummary(DpSize(360.dp, 80.dp)))
        assertTrue(isCompactSummary(DpSize(160.dp, 200.dp)))
        assertTrue(!isCompactSummary(DpSize(250.dp, 110.dp)))
    }

    @Test fun dailyPageBecomesAListOnceTall() {
        assertEquals(null, dailyRows(320.dp, 134.dp, days = 7))
        assertEquals(null, dailyRows(140.dp, 300.dp, days = 7))
        assertEquals(6, dailyRows(320.dp, 200.dp, days = 7))
        assertEquals(7, dailyRows(320.dp, 400.dp, days = 7))
        assertEquals(10, dailyRows(320.dp, 400.dp, days = 14))
        assertEquals(null, dailyRows(320.dp, 400.dp, days = 2))
    }

    @Test fun tilesFillThePageInFullRows() {
        fun grid(width: Int, height: Int, count: Int) = tileGrid(width.dp, height.dp, count).let { it.columns to it.rows }
        assertEquals(3 to 1, grid(336, 146, 8))
        assertEquals(2 to 2, grid(349, 292, 8))
        assertEquals(3 to 2, grid(600, 400, 8))
        assertEquals(4 to 1, grid(315, 42, 8))
        assertEquals(1 to 2, grid(100, 208, 8))
        assertEquals(1 to 1, grid(146, 146, 8))
        assertEquals(2 to 1, grid(315, 264, 2))
    }

    @Test fun pagesAreDrawnSmallerWhenAListWouldUseTooMuchMemory() {
        val screen = 1080f * 2340f
        assertEquals(1f, pageBitmapScale(screen, 1045f * 550f, pages = 2), 0f)
        assertTrue(pageBitmapScale(screen, 1045f * 550f, pages = 10) in 0.4f..0.6f)
        assertEquals(0.4f, pageBitmapScale(screen, screen, pages = 10), 0f)
    }

    @Test fun snappingPagesStayUnderTheSystemLimit() {
        val large = 1080f * 1500f
        assertEquals(1f, snapBitmapScale(1080f * 510f, pages = 4), 0f)
        val scale = snapBitmapScale(large, pages = 4)
        assertTrue(large * 4 * 4 * scale * scale <= 12.1f * 1024 * 1024)
    }

    @Test fun clockFillsTheRoomUnderTheWeather() {
        fun layout(width: Int, height: Int, scene: Boolean = true) = clockLayout(DpSize(width.dp, height.dp), 18.dp, 22.5.dp, ratio = 3f, hasScene = scene)
        for ((width, height) in listOf(360 to 170, 360 to 400, 200 to 200, 110 to 220)) {
            for (scene in listOf(true, false)) {
                val clock = layout(width, height, scene)!!
                assertTrue(clock.content >= 34.dp)
                assertTrue(clock.top + clock.digits <= height.dp)
                assertTrue(clock.digits * 3f <= (width - 44).dp)
            }
        }
        assertTrue(layout(360, 170)!!.digits > layout(200, 170)!!.digits)
        assertNull(layout(360, 80))
        assertTrue(layout(360, 90)!!.digits >= 18.dp)
    }

    @Test fun placeNameKeepsItsCornerClearOfTheClock() {
        for (scene in listOf(true, false)) {
            val clock = clockLayout(DpSize(360.dp, 170.dp), 18.dp, 22.5.dp, ratio = 3f, hasScene = scene)!!
            assertTrue(clock.showsPlace)
            assertTrue(clock.top + clock.digits <= 170.dp - placeInset(18.dp) - 16.dp)
        }
        assertFalse(clockLayout(DpSize(250.dp, 110.dp), 18.dp, 22.5.dp, ratio = 3f, hasScene = true)!!.showsPlace)
    }

    @Test fun clockStandsBehindTheScene() {
        val clock = clockLayout(DpSize(360.dp, 400.dp), 18.dp, 22.5.dp, ratio = 3f, hasScene = true)!!
        assertTrue((clock.top + clock.digits).value > sceneTop(width = 360f, height = 400f))
        assertTrue(clock.top.value < sceneTop(width = 360f, height = 400f))
    }

    @Test fun nearerSceneLayersHideWhatIsBehindThem() {
        assertEquals(0.35f, solidShade(below = 0f, shade = 0.35f), 0f)
        assertEquals(0.6f, solidShade(below = 0.35f, shade = 0.6f), 0f)
        assertEquals(1f, solidShade(below = 0.6f, shade = 1f), 0f)
        assertEquals(0.6f, solidShade(below = 0.5f, shade = 0.2f), 0.001f)
    }

    @Test fun sceneStandsOnTheBottomEdgeAndKeepsItsSkyline() {
        assertEquals(260f, sceneTop(width = 360f, height = 400f), 0.01f)
        assertEquals(63f, sceneTop(width = 360f, height = 150f), 0.01f)
        assertEquals(7f, sceneTop(width = 360f, height = 70f), 0.01f)
        assertTrue(sceneTop(width = 360f, height = 100f) in 7f..42f)
    }

    @Test fun contentMakesRoomForTheSceneAsTheWidgetGrows() {
        assertEquals(100f, liftedHeight(100.dp).value, 0.01f)
        assertEquals(145f, liftedHeight(170.dp).value, 0.01f)
        assertEquals(280f, liftedHeight(400.dp).value, 0.01f)
    }

    @Test fun detailLabelsMakeWayInShortPanels() {
        assertTrue(!detailsCell(DpSize(105.dp, 88.dp), rows = 2).showLabel)
        assertTrue(detailsCell(DpSize(151.dp, 148.dp), rows = 2).showLabel)
    }
}
