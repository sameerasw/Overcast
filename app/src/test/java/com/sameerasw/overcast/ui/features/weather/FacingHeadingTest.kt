package com.sameerasw.overcast.ui.features.weather

import android.view.Surface
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

class FacingHeadingTest {
    // Columns are the screen's right, up and out-of-screen axes in east, north and up. A tilt of 0 lies flat and 90 stands upright.
    private fun screen(heading: Int, tilt: Int): Array<FloatArray> {
        val h = Math.toRadians(heading.toDouble())
        val t = Math.toRadians(tilt.toDouble())
        return arrayOf(
            floatArrayOf(cos(h).toFloat(), -sin(h).toFloat(), 0f),
            floatArrayOf((sin(h) * cos(t)).toFloat(), (cos(h) * cos(t)).toFloat(), sin(t).toFloat()),
            floatArrayOf((-sin(h) * sin(t)).toFloat(), (-cos(h) * sin(t)).toFloat(), cos(t).toFloat()),
        )
    }

    private fun matrix(heading: Int, tilt: Int, rotation: Int): FloatArray {
        val (right, up, out) = screen(heading, tilt)
        fun FloatArray.negated() = FloatArray(3) { -this[it] }
        val (x, y) = when (rotation) {
            Surface.ROTATION_90 -> up to right.negated()
            Surface.ROTATION_180 -> right.negated() to up.negated()
            Surface.ROTATION_270 -> up.negated() to right
            else -> right to up
        }
        return FloatArray(9) { listOf(x, y, out)[it % 3][it / 3] }
    }

    @Test
    fun headingHoldsAtEveryTiltAndScreenRotation() {
        for (rotation in listOf(Surface.ROTATION_0, Surface.ROTATION_90, Surface.ROTATION_180, Surface.ROTATION_270)) {
            for (tilt in 0..120 step 10) for (heading in 0 until 360 step 15) {
                val found = facingHeading(matrix(heading, tilt, rotation), rotation)!!
                val off = abs((found - heading + 540f).mod(360f) - 180f)
                assertTrue("rotation $rotation, tilt $tilt, heading $heading gave $found", off < 0.1f)
            }
        }
    }
}
