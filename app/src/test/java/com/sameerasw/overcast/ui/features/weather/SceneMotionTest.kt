package com.sameerasw.overcast.ui.features.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneMotionTest {
    private fun SceneMotion.run(rate: Float, seconds: Float) = repeat((seconds * 125).toInt()) { advance(rate, 1f / 125) }

    @Test fun followsTheTurnAndStaysInReach() {
        val motion = SceneMotion()
        motion.run(1f, 0.3f)
        assertTrue(motion.turn > 0.4f)
        motion.run(5f, 3f)
        assertTrue(motion.turn <= 1f)
    }

    @Test fun returnsToTheMiddleWhenHeldStill() {
        val motion = SceneMotion()
        motion.run(-1f, 0.3f)
        assertTrue(motion.turn < 0f)
        motion.run(0.01f, 30f)
        assertEquals(0f, motion.turn, 0.01f)
    }
}
