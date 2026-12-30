package com.sameerasw.overcast.weather.widget

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureBudgetTest {
    private val systemLimit = 20L * 1024 * 1024
    private val defaults = StackPages.DEFAULT.visible

    @Test fun ordinaryPicturesAreLeftAlone() {
        val budget = PictureBudget()
        repeat(4) { assertEquals(IntSize(1045, 550), budget.fit(1045, 550)) }
    }

    @Test fun nothingGetsPastTheSystemLimit() {
        val random = Random(1)
        repeat(200) {
            val budget = PictureBudget()
            repeat(150) { budget.fit(random.nextInt(1, 1600), random.nextInt(1, 3300)) }
            assertTrue(budget.used <= systemLimit)
        }
    }

    @Test fun shapeSurvivesShrinking() {
        val budget = PictureBudget()
        val sizes = List(6) { budget.fit(1200, 1000) }
        assertTrue(sizes.last().width < 1200)
        sizes.forEach { assertEquals(1.2f, it.width.toFloat() / it.height, 0.02f) }
    }

    @Test fun tallStackCountsEveryLargePage() {
        assertEquals(4, fullPictures(defaults, 120.dp))
        assertEquals(5, fullPictures(defaults, 400.dp))
        val page = 1080f * 1200f
        val scale = snapBitmapScale(page, 5, hasClock = true)
        val clockAndSky = 8f * 1024 * 1024
        assertTrue(page * 4 * 5 * scale * scale + clockAndSky < systemLimit)
    }

    @Test fun usualHomeScreenStackKeepsFullDetail() {
        assertEquals(1f, snapBitmapScale(1045f * 510f, fullPictures(defaults, 140.dp), hasClock = true), 0f)
    }
}
