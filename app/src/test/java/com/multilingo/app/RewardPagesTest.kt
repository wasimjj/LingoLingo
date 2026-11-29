package com.multilingo.app

import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.ui.lesson.RewardPage.LEVEL
import com.multilingo.app.ui.lesson.RewardPage.MILESTONES
import com.multilingo.app.ui.lesson.RewardPage.RESULT
import com.multilingo.app.ui.lesson.rewardPages
import org.junit.Assert.assertEquals
import org.junit.Test

class RewardPagesTest {
    private val base = ResultSummary(
        result = SessionResult(SessionKind.LESSON, "fr", "fr.l01.u1.k1", 10, 85, 1000, 3, emptySet(), emptySet()),
        streak = 1, streakExtended = false, freezeEarned = false, freezesUsed = 0, goalJustReached = false, courseCompleted = false,
    )

    @Test fun firstLessonShowsAllThreePages() =
        assertEquals(listOf(RESULT, LEVEL, MILESTONES), rewardPages(base.copy(level = 1, streakExtended = true, achievements = listOf("first_lesson"))))

    @Test fun laterLessonSameDayShowsResultAndLevel() = assertEquals(listOf(RESULT, LEVEL), rewardPages(base.copy(level = 1)))
    @Test fun reviewWithoutNewsShowsOnlyTheResult() = assertEquals(listOf(RESULT), rewardPages(base))
    @Test fun aFailedTestShowsNoProgressPage() = assertEquals(listOf(RESULT), rewardPages(base.copy(level = 1, levelTestPassed = false)))
    @Test fun aPassedTestShowsProgress() = assertEquals(listOf(RESULT, LEVEL), rewardPages(base.copy(level = 1, levelTestPassed = true)))
}
