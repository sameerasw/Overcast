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

    @Test fun bladesFollowTheWindWhileWheelsKeepTheirPace() {
        fun after(wind: Double) = SceneMotion().apply { spin(wind, 1f) }
        assertEquals(0f, after(0.0).bladeTurn, 0f)
        assertTrue(after(30.0).bladeTurn > after(10.0).bladeTurn)
        assertEquals(after(100.0).bladeTurn, after(200.0).bladeTurn, 0f)
        assertEquals(after(0.0).wheelTurn, after(50.0).wheelTurn, 0f)
    }
}
