package com.sameerasw.overcast.ui.features.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobeProjectionTest {
    private class Recorder : OutlineSink {
        var points = 0
        var discs = 0
        override fun moveTo(x: Float, y: Float) { points++ }
        override fun lineTo(x: Float, y: Float) { points++ }
        override fun close() = Unit
        override fun disc() { discs++ }
    }

    private fun box(west: Float, south: Float, east: Float, north: Float): LandRing {
        val steps = 20
        val points = (0 until steps).map { west + (east - west) * it / steps to south } +
            (0 until steps).map { east to south + (north - south) * it / steps } +
            (0 until steps).map { east - (east - west) * it / steps to north } +
            (0 until steps).map { west to north - (north - south) * it / steps }
        return LandRing(FloatArray(points.size) { points[it].first }, FloatArray(points.size) { points[it].second })
    }

    @Test fun viewpointLandsInTheMiddle() {
        val point = UnitPoint.of(6.9, 79.9)
        val projection = GlobeProjection(6.9f, 79.9f)
        assertEquals(0f, projection.x(point.x, point.y), 1e-4f)
        assertEquals(0f, projection.y(point.x, point.y, point.z), 1e-4f)
        assertEquals(1f, projection.depth(point.x, point.y, point.z), 1e-4f)
    }

    @Test fun eastIsRightAndNorthIsUp() {
        val projection = GlobeProjection(0f, 170f)
        val east = UnitPoint.of(0.0, -170.0)
        val north = UnitPoint.of(30.0, 170.0)
        assertTrue(projection.x(east.x, east.y) > 0f)
        assertTrue(projection.y(north.x, north.y, north.z) > 0f)
    }

    @Test fun oppositeSideIsHidden() {
        val point = UnitPoint.of(-20.0, -100.0)
        assertEquals(-1f, GlobeProjection(20f, 80f).depth(point.x, point.y, point.z), 1e-4f)
    }

    @Test fun degreesWrap() {
        assertEquals(-170f, wrapDegrees(190f), 1e-4f)
        assertEquals(170f, wrapDegrees(-190f), 1e-4f)
        assertEquals(180f, wrapDegrees(-180f), 1e-4f)
    }

    @Test fun landmarksPointAwayFromTheCentre() {
        val quarter = (Math.PI / 2).toFloat()
        assertEquals(0f, outwardAngle(0f, 0.8f), 1e-4f)
        assertEquals(quarter, outwardAngle(0.8f, 0f), 1e-4f)
        assertEquals(-quarter, outwardAngle(-0.8f, 0f), 1e-4f)
        assertEquals(2 * quarter, outwardAngle(0f, -0.8f), 1e-4f)
    }

    @Test fun landmarksStayUprightAroundTheMiddle() {
        assertEquals(0f, outwardAngle(0f, 0f), 1e-4f)
        assertEquals(0f, outwardAngle(0f, -0.3f), 1e-4f)
        assertEquals(0f, outwardAngle(0.2f, -0.2f), 1e-4f)
    }

    @Test fun hiddenLandIsNotDrawn() {
        val recorder = Recorder()
        traceRing(box(-10f, -10f, 10f, 10f), GlobeProjection(0f, 180f), 0f, 180f, recorder)
        assertEquals(0, recorder.points)
        assertEquals(0, recorder.discs)
    }

    @Test fun landCoveringTheFarSideIsFlippedBack() {
        val wide = Recorder()
        traceRing(box(-120f, -40f, 120f, 40f), GlobeProjection(0f, 180f), 0f, 180f, wide)
        assertEquals(1, wide.discs)
        val near = Recorder()
        traceRing(box(-120f, -40f, 120f, 40f), GlobeProjection(0f, 0f), 0f, 0f, near)
        assertEquals(0, near.discs)
    }

    @Test fun ringContainsOnlyItsInside() {
        val ring = box(20f, 10f, 40f, 30f)
        assertTrue(ring.contains(20f, 30f))
        assertFalse(ring.contains(20f, 50f))
    }
}
