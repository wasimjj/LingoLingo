package com.multilingo.app

import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.LearnerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextAchievementTest {
    @Test fun closestUnreachedShareWinsAndTiesGoToTheSmallerTarget() {
        // Nothing done: every share is 0, so the smallest target comes first.
        assertEquals(1, Achievements.next(LearnerStats())!!.target)
        // 9 of 10 lessons beats 450 of 500 XP (90% each: tie, smaller target) and everything else.
        val s = LearnerStats(lessonsCompleted = 9, perfectLessons = 1, checkpointsPassed = 1, levelsPassed = 1, longestStreak = 7,
            wordsLearned = 50, totalXp = 450, scenariosCompleted = 1, tutorConversations = 1, speakingExercises = 0)
        assertEquals("lessons_10", Achievements.next(s)!!.id)
        // Already reached ones are never offered.
        assertEquals("xp_500", Achievements.next(s.copy(lessonsCompleted = 10, totalXp = 480))!!.id)
    }

    @Test fun noneLeft() {
        assertNull(Achievements.next(LearnerStats(500, 500, 500, 500, 500, 500, 500, 500, 500, 500)))
    }
}
