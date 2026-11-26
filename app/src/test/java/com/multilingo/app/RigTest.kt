package com.multilingo.app

import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.KamiMotion
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.characters.Proportions
import com.multilingo.app.ui.characters.blinkAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The character rig: one skeleton and one set of motions for every body type. */
class RigTest {

    @Test fun everyCharacterHasConsistentProportions() {
        Cast.all.forEach { look ->
            val p = Proportions.of(look)
            // Limbs reach the ground: hip height ≈ thigh + shin + foot.
            assertEquals(look.name, p.hipY, p.thigh + p.shin + 3f, 0.01f)
            // Body parts stack: legs, torso, head.
            assertTrue(look.name, p.hipY < p.shoulderY && p.shoulderY + 2 * p.headR <= look.height + 2f)
            assertTrue(look.name, p.upperArm > 0 && p.forearm > 0 && p.limbWidth > 0)
        }
        // The child is shorter and narrower than every adult; the heavier build is the widest.
        val child = Proportions.of(Cast.lucas)
        Cast.all.filter { !it.child }.forEach { assertTrue(Proportions.of(it).hipY > child.hipY) }
        assertTrue(Proportions.of(Cast.david).waistHalf > Proportions.of(Cast.james).waistHalf)
    }

    @Test fun motionsLoopSeamlessly() {
        Motion.entries.forEach { m ->
            val a = m.at(0f); val b = m.at(m.period)
            listOf(a.shoulderL to b.shoulderL, a.elbowR to b.elbowR, a.hipL to b.hipL, a.kneeR to b.kneeR, a.bob to b.bob, a.lean to b.lean)
                .forEach { (x, y) -> assertEquals("${m.name} loops", x, y, 0.05f) }
        }
        KamiMotion.entries.forEach { m ->
            val a = m.at(0f); val b = m.at(m.period)
            assertEquals(m.name, a.armR, b.armR, 0.05f); assertEquals(m.name, a.bob, b.bob, 0.05f)
        }
    }

    @Test fun walkLiftsOneLegAtATimeWithinNaturalLimits() {
        (0 until 48).map { Motion.WALK.at(it * Motion.WALK.period / 48) }.forEach { j ->
            assertTrue("never both knees bent", j.kneeL == 0f || j.kneeR == 0f)
            assertTrue("knees bend one way only", j.kneeL <= 0f && j.kneeR <= 0f && j.kneeL >= -60f)
            assertTrue("hips within range", j.hipL in 0f..30f && j.hipR in 0f..30f)
        }
    }

    @Test fun blinkIsBriefAndCharactersAreOutOfStep() {
        val samples = (0 until 340).map { it * 0.01f }
        val closed = samples.count { blinkAt(it, 1) }
        assertTrue("blink is short", closed in 1..20)
        assertTrue("different seeds blink at different times", samples.map { blinkAt(it, 1) } != samples.map { blinkAt(it, 200) })
    }
}
