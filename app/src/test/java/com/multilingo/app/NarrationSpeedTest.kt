package com.multilingo.app

import com.multilingo.app.ui.SLOW
import com.multilingo.app.ui.TOP_SPEED
import com.multilingo.app.ui.narrationSpeed
import com.multilingo.app.ui.slower
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lesson audio starts about a third slower and reaches TOP_SPEED (still below normal) by Level 20, one small step per level. */
class NarrationSpeedTest {
    @Test fun rampsFromSlowToNormal() {
        assertEquals(SLOW, narrationSpeed(1), 1e-6f)
        assertEquals(TOP_SPEED, narrationSpeed(20), 1e-6f)
        assertTrue(TOP_SPEED < 1f)
        assertEquals(SLOW, narrationSpeed(0), 1e-6f)
        assertEquals(TOP_SPEED, narrationSpeed(99), 1e-6f)
        val steps = (1..20).map(::narrationSpeed).zipWithNext { a, b -> b - a }
        assertTrue(steps.all { it > 0f && it < .02f })
    }

    @Test fun slowerIsAlwaysSlowerThanTheSpeaker() {
        for (level in 1..20) assertTrue(slower(narrationSpeed(level)) < narrationSpeed(level))
        assertEquals(.5f, slower(SLOW), 1e-6f)
    }
}
