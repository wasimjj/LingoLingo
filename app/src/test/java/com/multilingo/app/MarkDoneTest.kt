package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.Achievements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The QA menu's "Complete": done without XP, without touching what was really played. */
class MarkDoneTest {
    @Test fun marksDoneWithoutXpAndKeepsRealResults() {
        val repo = ProgressRepo(InMemoryRecordStore())
        repo.completeLesson("fr", "a", 100)
        repo.passLevelTest("fr", 1, 70)
        repo.markDone("fr", listOf("a", "b"), listOf(1, 2))
        assertEquals(setOf("a", "b"), repo.courseState("fr").completedLessons)
        assertEquals(setOf(1, 2), repo.courseState("fr").passedLevelTests)
        assertEquals(100, repo.lessonBest("fr", "a"))
        assertEquals(0, repo.totalXp())
        assertTrue(repo.streakDays().isEmpty())
        assertTrue(Achievements.newlyUnlocked(repo.stats(), repo.achievements()).isEmpty())
    }
}
