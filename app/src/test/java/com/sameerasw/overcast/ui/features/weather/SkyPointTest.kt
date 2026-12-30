package com.sameerasw.overcast.ui.features.weather

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyPointTest {
    private val sky = Size(411f, 360f)
    private val steps = (0..20).map { it / 20f }

    @Test
    fun sunAndMoonStayBelowTheCeiling() {
        steps.forEach { assertTrue(skyPoint(sky, it, ceiling = 155f).y >= 154.9f) }
        assertEquals(155f, skyPoint(sky, 0.5f, ceiling = 155f).y, 0.1f)
    }

    @Test
    fun laterIsFurtherRight() {
        steps.zipWithNext().forEach { (earlier, later) -> assertTrue(skyPoint(sky, earlier).x < skyPoint(sky, later).x) }
        assertEquals(sky.width / 2f, skyPoint(sky, 0.5f).x, 0.1f)
    }

    @Test
    fun arcStartsAndEndsWhereItAlwaysDid() {
        listOf(0f, 1f).forEach { assertEquals(skyPoint(sky, it).y, skyPoint(sky, it, ceiling = 155f).y, 0.1f) }
        steps.forEach { assertEquals(skyPoint(sky, it).x, skyPoint(sky, it, ceiling = 155f).x, 0f) }
    }

    @Test
    fun ceilingAboveTheArcChangesNothing() {
        steps.forEach { assertEquals(skyPoint(sky, it), skyPoint(sky, it, ceiling = 60f)) }
    }

    @Test
    fun ceilingBelowTheHorizonFlattensTheArc() {
        steps.forEach { assertEquals(360f * 0.66f, skyPoint(sky, it, ceiling = 300f).y, 0.1f) }
    }
}
