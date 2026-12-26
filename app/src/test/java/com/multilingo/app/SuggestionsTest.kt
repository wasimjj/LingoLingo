package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.JumpAdvice
import com.multilingo.app.domain.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Which level is offered to someone who finds it easy, and which conversations fit why they learn. */
class SuggestionsTest {
    private val great = List(JumpAdvice.LESSONS) { 98 }

    @Test fun aFurtherLevelIsOfferedOnlyWhenTheLessonsAreClearlyTooEasy() {
        assertNull(JumpAdvice.level(1, 70, emptyList(), 0))
        assertNull(JumpAdvice.level(1, 70, great.drop(1), 0)) // too early to tell
        assertNull(JumpAdvice.level(1, 70, List(20) { 85 }, 0))
        assertEquals(2, JumpAdvice.level(1, 70, great, 0))
        assertEquals(4, JumpAdvice.level(3, 70, List(20) { 60 } + great, 0)) // only recent lessons count
    }

    @Test fun eachStrongTestDoublesTheStepUntilLessonsGetHard() {
        assertEquals(listOf(12, 14, 18, 18), (1..4).map { JumpAdvice.level(10, 70, emptyList(), it) })
        assertNull(JumpAdvice.level(10, 70, great + List(4) { 70 }, 3))
        assertEquals(70, JumpAdvice.level(68, 70, great, 3))
        assertNull(JumpAdvice.level(70, 70, great, 3))
    }

    @Test fun everyReasonHasConversationsFromTheCourse() {
        val all = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText()).scenarios.values
        Reason.entries.forEach { r ->
            val next = r.next(all, emptySet(), 1)
            assertTrue("$r", next.isNotEmpty())
            assertTrue(r.categories.isEmpty() || next.all { it.category in r.categories })
            assertTrue(r.next(all, setOf(next.first().id), 1).none { it.id == next.first().id })
        }
        // Nearest to the learner's level: open ones from the top down, then what opens next.
        val travel = all.filter { it.category in Reason.TRAVEL.categories }.map { it.unlockLevel }
        assertEquals(travel.filter { it <= 4 }.max(), Reason.TRAVEL.next(all, emptySet(), 4).first().unlockLevel)
        assertEquals(travel.min(), Reason.TRAVEL.next(all, emptySet(), 1).first().unlockLevel)
        assertEquals(Reason.entries.size, Reason.entries.map { it.id }.toSet().size)
    }

    @Test fun resultsAreReadPerCourse() {
        val repo = ProgressRepo(InMemoryRecordStore())
        repo.addXp("fr", 10, "Lesson", key = "lesson|fr|a", accuracy = 97)
        repo.addXp("es", 10, "Lesson", key = "lesson|es|a", accuracy = 50)
        repo.passLevelTest("fr", 4, 96); repo.passLevelTest("es", 2, 80)
        assertEquals(listOf(97), repo.firstCompletions("fr"))
        assertEquals(2, repo.firstCompletions().size)
        assertEquals(mapOf(4 to 96), repo.testBests("fr"))
    }
}
