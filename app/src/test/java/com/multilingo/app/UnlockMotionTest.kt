package com.multilingo.app

import com.multilingo.app.domain.AchievementState.*
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.Pulse
import com.multilingo.app.ui.components.Reveal
import com.multilingo.app.ui.components.amplitudes
import com.multilingo.app.ui.components.multiplierPop
import com.multilingo.app.ui.components.shownMultiplier
import com.multilingo.app.ui.components.timings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class UnlockMotionTest {
    @Test fun everyRevealStartsClosedAndSettlesOpenWithItsTextReadable() = Reveal.entries.forEach { r ->
        val start = r.at(0f)
        val end = r.at(1f)
        assertFalse(start.open); assertEquals(0f, start.text, 0f); assertEquals(0f, start.dim, 0f)
        assertTrue(end.open); assertEquals(1f, end.scale, .001f); assertEquals(0f, end.rotationY, .001f)
        assertEquals(1f, end.text, 0f); assertEquals(0f, end.dim, 0f)
        assertTrue("$r takes 1 to 2.5 s", r.ms in 1000..2500)
    }

    @Test fun nothingJumpsAndTheObjectIsEdgeOnAsItTurnsOpen() = Reveal.entries.forEach { r ->
        val frames = (0..r.ms step 8).map { r.at(it / r.ms.toFloat()) }
        frames.zipWithNext { a, b -> assertTrue("$r jumps in size", abs(a.scale - b.scale) < .05f) }
        assertEquals("$r opens once", 1, frames.zipWithNext().count { (a, b) -> a.open != b.open })
        val (last, first) = frames.zipWithNext().first { (a, b) -> !a.open && b.open }
        if (r != Reveal.BOOST) assertTrue("$r shows its other side while still facing us", last.rotationY > 75 && first.rotationY < -75)
    }

    @Test fun hapticsAreShortAndDifferAndCalmModeIsOnePulse() {
        Buzz.entries.forEach { b ->
            val p = b.pulses.toList()
            assertTrue("$b is too long", p.timings().sum() <= 330)
            assertTrue("$b has a pulse nobody feels", p.all { it.ms >= 10 && it.strength in .2f..1f })
            assertEquals(1, b.single().size)
        }
        assertEquals("two moments feel the same", Buzz.entries.size, Buzz.entries.map { it.pulses.toList().run { timings().toList() to amplitudes().toList() } }.toSet().size)
        assertArrayEquals(longArrayOf(0, 20, 90, 30), listOf(Pulse(.5f), Pulse(1f, 90)).timings())
        assertArrayEquals(intArrayOf(0, 127, 0, 255), listOf(Pulse(.5f), Pulse(1f, 90)).amplitudes())
    }

    @Test fun anAchievementIsNewUntilTheListHasShownIt() {
        val a = Achievements.byId("lessons_10")!!
        assertEquals(LOCKED, Achievements.state(a, LearnerStats(), emptySet(), emptyList()))
        assertEquals(IN_PROGRESS, Achievements.state(a, LearnerStats(lessonsCompleted = 3), emptySet(), emptyList()))
        assertEquals(NEW, Achievements.state(a, LearnerStats(lessonsCompleted = 10), setOf(a.id), listOf(a.id)))
        assertEquals(UNLOCKED, Achievements.state(a, LearnerStats(lessonsCompleted = 10), setOf(a.id), emptyList()))
    }

    @Test fun theBoostSquashesWhileGatheringStretchesOnReleaseAndSettlesRound() {
        val r = Reveal.BOOST
        assertTrue("wide and low before it opens", r.at(.38f).squash < -.05f)
        assertTrue("tall as it bursts open", (40..58).maxOf { r.at(it / 100f).squash } > .03f)
        assertEquals(0f, r.at(1f).squash, .001f)
        Reveal.entries.filter { it != Reveal.BOOST }.forEach { k -> (0..100).forEach { assertEquals(0f, k.at(it / 100f).squash, 0f) } }
    }

    @Test fun theMultiplierCountsUpOneStepAtATimeWithAPopAndEndsStill() {
        val seen = (0..100).map { shownMultiplier(it / 100f, 3) }
        assertEquals(listOf(1, 2, 3), seen.distinct())
        assertEquals(seen, seen.sorted())
        assertEquals(3, shownMultiplier(1f, 3))
        assertTrue("overshoots on a step", (600..900).maxOf { multiplierPop(it / 1000f, 3) } > 1.3f)
        assertEquals(1f, multiplierPop(1f, 3), 0f)
        assertEquals(1, shownMultiplier(1f, 1)); assertEquals(1f, multiplierPop(.7f, 1), 0f)
    }
}
