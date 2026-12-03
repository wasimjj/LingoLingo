package com.multilingo.app

import com.multilingo.app.data.CoursePack
import com.multilingo.app.data.Outcome
import com.multilingo.app.data.OutcomeFilter
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.ReviewState
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** WP1b: unit facts, review states and the release filter; format-3 packs built before WP1a must keep loading. */
class OutcomeTest {
    private fun legacyText(id: String) = javaClass.classLoader!!.getResource("packs/legacy-$id.json")!!.readText()
    private fun legacy(id: String) = PackParser.parse(legacyText(id))
    private fun current(id: String) = PackParser.parse(File("../content-packs/build/$id.json").readText())
    private fun all(p: CoursePack) = p.levels.flatMap { l -> l.outcomes + l.units.flatMap { it.outcomes } }

    /** The legacy French pack with one outcome in every state (and broken ones) on the level and on its first unit. */
    private fun mixed(): CoursePack {
        val o = JSONObject(legacyText("fr-en-s01"))
        val outcomes = JSONArray()
        listOf("draft_ai", "draft_human", "reviewed", "published", "approved", "REVIEWED", "").forEach {
            outcomes.put(JSONObject().put("text", "state $it").put("review", it))
        }
        outcomes.put(JSONObject().put("text", "no state"))
        val level = o.getJSONArray("levels").getJSONObject(0).put("outcomes", outcomes)
        level.getJSONArray("units").getJSONObject(0).put("outcomes", outcomes)
        return PackParser.parse(o.toString())
    }

    @Test fun releaseFilterKeepsOnlyReviewedAndPublished() {
        val release = OutcomeFilter.apply(mixed(), allowDrafts = false)
        val expected = listOf(Outcome("state reviewed", ReviewState.REVIEWED), Outcome("state published", ReviewState.PUBLISHED))
        assertEquals(expected, release.levels[0].outcomes)
        assertEquals(expected, release.levels[0].units[0].outcomes)
    }

    @Test fun debugKeepsDraftsAndUnknownStatesCountAsDrafts() {
        val debug = OutcomeFilter.apply(mixed(), allowDrafts = true).levels[0].outcomes
        assertEquals(8, debug.size)
        assertEquals(2, debug.count { it.review.approved })
        assertEquals(ReviewState.DRAFT_AI, debug.last().review)
    }

    @Test fun releaseFilterChangesNothingButOutcomes() {
        val p = mixed()
        val release = OutcomeFilter.apply(p, allowDrafts = false)
        fun blank(c: CoursePack) = c.copy(levels = c.levels.map { l ->
            l.copy(outcomes = emptyList(), units = l.units.map { it.copy(outcomes = emptyList()) })
        })
        assertEquals(blank(p), blank(release))
    }

    @Test fun legacyPacksLoadAndTheirGoalsAreDrafts() {
        val p = legacy("fr-en-s01")
        assertEquals(3, p.levels[0].outcomes.size)
        assertTrue(p.levels[0].outcomes.all { it.review == ReviewState.DRAFT_AI })
        assertTrue(all(OutcomeFilter.apply(p, allowDrafts = false)).isEmpty())
        assertTrue(p.levels[0].units.all { it.newVocab.isEmpty() && it.situations.isEmpty() })
        assertTrue(PackAdapter.toCourse(listOf(p)).units.isNotEmpty())
    }

    @Test fun demoCoursesWithoutGrammarLoadInOldAndNewPacks() {
        for (id in listOf("de-en-s01", "es-en-s01")) for (p in listOf(legacy(id), current(id))) {
            assertTrue(p.levels.isNotEmpty() && p.grammar.isEmpty())
            assertTrue("CEFR coverage of $id must be unavailable", p.levels.all { it.coverage.isEmpty() })
            assertTrue(PackAdapter.toCourse(listOf(OutcomeFilter.apply(p, allowDrafts = false))).units.all { it.lessons.isNotEmpty() })
        }
    }

    @Test fun idsAreTheSameBeforeAndAfter() {
        for (id in listOf("de-en-s01", "es-en-s01", "fr-en-s01")) {
            val old = legacy(id)
            val new = current(id)
            assertEquals(old.courseId, new.courseId)
            for ((a, b) in old.levels.zip(new.levels)) { // the French fixture holds level 1 only
                assertEquals(a.id, b.id)
                assertEquals(a.units.map { it.id }, b.units.map { it.id })
                assertEquals(a.units.flatMap { it.lessons }.map { listOf(it.id, it.kind, it.vocab) }, b.units.flatMap { it.lessons }.map { listOf(it.id, it.kind, it.vocab) })
                // Sentence lists may grow or swap (reviewed variations, 2026-12): no sentence id may disappear from the pack.
                val ids = a.units.flatMap { u -> u.lessons.flatMap { it.sentences } }.toSet()
                assertTrue((ids - new.sentences.keys).toString(), new.sentences.keys.containsAll(ids))
            }
        }
    }

    @Test fun unitFactsAreRead() {
        val level1 = current("fr-en-s01").levels[0]
        assertEquals(listOf(17, 11, 14), level1.units.map { it.newVocab.size })
        assertEquals(listOf(13, 16, 12), level1.units.map { it.newSentences.size })
        assertEquals(listOf("fr.sc.meet-neighbour"), level1.units[0].situations)
        assertEquals(listOf("Pre-A1"), level1.coverage)
    }
}
