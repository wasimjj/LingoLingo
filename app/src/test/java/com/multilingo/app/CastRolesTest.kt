package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.CastRoles
import com.multilingo.app.domain.SrsCard
import com.multilingo.app.domain.goalsInOrder
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.buddyArm
import com.multilingo.app.ui.vocab.MemoryLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.math.hypot

/** M4.2: roles are data, Kami's wave is visible, and vocabulary labels never touch the stored review state. */
class CastRolesTest {
    private val roles = CastRoles.parse(File("src/main/assets/character-roles.json").readText())
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    /** Conversations of every stage pack: a conversation's level decides its pack. */
    private val scenarios = File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s[0-9]+[.]json")) }!!.sorted()
        .flatMap { PackParser.parse(it.readText()).scenarios.entries }.associate { it.key to it.value }

    @Test fun davidPlaysMarcAndTheScenarioKeepsItsName() {
        assertEquals("david", roles.castFor("fr.sc.cafe-coffee", "waiter"))
        assertEquals("Marc, the waiter", scenarios.getValue("fr.sc.cafe-coffee").characters.single { it.id == "waiter" }.name)
        assertEquals("David", Cast.byId("david")!!.name)
    }

    @Test fun goalsFollowTheDialogueAndNoneIsLost() {
        assertEquals(listOf("Order a drink", "Answer about sugar", "Finish your order", "Pay"), scenarios.getValue("fr.sc.cafe-coffee").goalsInOrder().map { it.text })
        scenarios.values.forEach { assertEquals(it.objectives.toSet(), it.goalsInOrder().toSet()) }
    }

    @Test fun everyRoleNamesARealScenarioCharacterAndCastMember() = roles.entries.forEach { (s, c, cast) ->
        if (".nw." !in s) assertTrue("$s/$c", scenarios.getValue(s).characters.any { it.id == c }) // newsroom roles are checked by the content compiler
        assertNotNull(cast, Cast.byId(cast))
    }

    /** Approved by the owner: every conversation has a face (the ten B1 faces are drafts), and Marc's is David's. Lucas, a child, plays nobody in conversations;
     *  since 2026-12-16 he may be a guest in Kami News (the owner's brief). */
    @Test fun everyConversationHasItsApprovedFace() {
        val (episodes, convs) = roles.entries.partition { ".nw." in it.first }
        assertEquals(scenarios.keys, convs.map { it.first }.toSet())
        assertEquals(41, convs.size) // 30 approved + 6 drafted for Levels 15-20 + 4 for Levels 21-30 + 1 story scene (sample)
        // Newsroom casts (drafts): every episode has its anchor and reporter; guests are checked by the content compiler.
        episodes.groupBy { it.first }.values.forEach { e -> assertTrue(e.map { it.second }.containsAll(listOf("anchor", "reporter"))) }
        assertTrue(convs.none { it.third == "lucas" })
    }

    @Test fun oneCastMemberCanPlaySeveralPeople() {
        val r = CastRoles.parse("""{"roles":{"a":{"x":"david"},"b":{"y":"david"}}}""")
        assertEquals("david", r.castFor("a", "x"))
        assertEquals("david", r.castFor("b", "y"))
        assertNull(r.castFor("a", "y"))
    }

    @Test fun aDamagedFileOnlyCostsThePortraits() = assertNull(CastRoles.parse("{nonsense").castFor("fr.sc.cafe-coffee", "waiter"))

    @Test fun noScreenHardcodesARole() = File("src/main/java").walkTopDown().filter { it.extension == "kt" && it.name != "Stickman.kt" }
        .forEach { assertTrue(it.name, "cafe-coffee" !in it.readText()) }

    @Test fun kamisRaisedHandIsAlwaysBesideTheHead() {
        for (anim in listOf(BuddyAnim.WAVE, BuddyAnim.CHEER)) for (i in 0..100) {
            val pose = if (i == 100) anim.still else anim.at(anim.period * i / 100)
            val arm = buddyArm(pose.armL)
            assertTrue("$anim $i", arm.raised == 1f && hypot(arm.handX, arm.handY - 30f) > 16.4f && arm.handX + 3.5f < 28f)
        }
    }

    @Test fun hangingArmsAreAsApproved() = buddyArm(28f).let { assertTrue(it.raised == 0f && it.x == 8f && it.y == 14f && it.length == 8f) }

    @Test fun labelsAreDisplayOnly() {
        val card = SrsCard("fr.v.x", intervalDays = 45, ease = 2.1, reps = 5, lapses = 1, due = LocalDate.of(2026, 12, 1))
        val before = card.copy()
        assertEquals(MemoryLabel.LEARNED, MemoryLabel.of(card))
        assertEquals(MemoryLabel.LEARNING, MemoryLabel.of(card.copy(reps = 1)))
        assertNull(MemoryLabel.of(null))
        assertEquals(before, card)
    }
}
