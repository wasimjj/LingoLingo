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

class CelebrationTest {
    private val base = ResultSummary(
        result = SessionResult(SessionKind.LESSON, "fr", "fr.l01.u1.k1", 10, 85, 1000, 3, emptySet(), emptySet()),
        streak = 1, streakExtended = false, freezeEarned = false, freezesUsed = 0, goalJustReached = false, courseCompleted = false,
    )
    private fun acc(a: Int) = base.copy(result = base.result.copy(accuracy = a))

    @Test fun confettiGrowsWithTheResultAndNeverForPartsOrFailedTests() {
        assertEquals(listOf(0, 50, 50, 110), listOf(69, 70, 99, 100).map { com.multilingo.app.ui.lesson.confetti(acc(it), RESULT) })
        assertEquals(0, com.multilingo.app.ui.lesson.confetti(acc(100).copy(part = 1, parts = 3), RESULT))
        assertEquals(0, com.multilingo.app.ui.lesson.confetti(acc(100).copy(levelTestPassed = false), RESULT))
        assertEquals(140, com.multilingo.app.ui.lesson.confetti(base.copy(levelTestPassed = true), LEVEL))
        assertEquals(0, com.multilingo.app.ui.lesson.confetti(base.copy(level = 1), LEVEL))
        assertEquals(0, com.multilingo.app.ui.lesson.confetti(acc(100), MILESTONES))
    }

    @Test fun finishingSoundFollowsAccuracy() = assertEquals(
        listOf(com.multilingo.app.audio.Cue.DONE, com.multilingo.app.audio.Cue.GOOD, com.multilingo.app.audio.Cue.GOOD, com.multilingo.app.audio.Cue.PERFECT),
        listOf(69, 70, 99, 100).map(com.multilingo.app.audio.Cue::finished))
}
