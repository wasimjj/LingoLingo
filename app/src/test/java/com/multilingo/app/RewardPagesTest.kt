package com.multilingo.app

import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.LessonPack
import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.LevelTest
import com.multilingo.app.data.UnitPack
import com.multilingo.app.domain.CourseState
import com.multilingo.app.ui.lesson.RewardPage
import com.multilingo.app.ui.lesson.RewardPage.GOAL
import com.multilingo.app.ui.lesson.RewardPage.LEVEL
import com.multilingo.app.ui.lesson.RewardPage.UNIT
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
    private fun lesson(id: String) = LessonPack(id, LessonKind.LEARN, id, emptyList(), emptyList())
    private fun unit(id: String, vararg lessons: String) = UnitPack(id, id, null, null, emptyList(), lessons.map(::lesson), emptyList(), emptyList(), emptyList(), emptyList())
    private fun level(n: Int, vararg units: UnitPack) = LevelPack("l$n", n, 1, "A1", "L$n", null, emptyList(), emptyList(), units.toList(), emptyList(), LevelTest(70, emptyList(), emptyList()))
    private val levels = listOf(level(1, unit("u1", "a", "b"), unit("u2", "c")), level(2, unit("u3", "d")))
    private fun after(before: Set<String>, after: Set<String>, tests: Set<Int> = emptySet()) =
        base.copy(level = 1, before = CourseState(before), after = CourseState(after, tests))

    @Test fun anOrdinaryLessonShowsOnlyTheResult() = assertEquals(listOf(RESULT), rewardPages(after(emptySet(), setOf("a")), levels))
    @Test fun finishingAUnitAddsTheUnitPage() = assertEquals(listOf(RESULT, UNIT), rewardPages(after(setOf("a"), setOf("a", "b")), levels))
    @Test fun passingTheTestShowsTheLevelSequenceInsteadOfTheResult() =
        assertEquals(listOf(LEVEL, RewardPage.XP, RewardPage.COURSE), rewardPages(after(setOf("a", "b", "c"), setOf("a", "b", "c"), setOf(1)).copy(levelTestPassed = true), levels))
    @Test fun sparksEarnedForTheLevelGetTheirOwnPage() = assertEquals(listOf(LEVEL, RewardPage.XP, RewardPage.SPARKS, RewardPage.COURSE),
        rewardPages(after(setOf("a", "b", "c"), setOf("a", "b", "c"), setOf(1)).copy(levelTestPassed = true, sparks = 50), levels))
    @Test fun aFailedTestShowsNoProgressPage() = assertEquals(listOf(RESULT), rewardPages(base.copy(level = 1, levelTestPassed = false), levels))
    @Test fun goalStreakAndAchievementsEachGetTheirPage() = assertEquals(listOf(RESULT, UNIT, GOAL, MILESTONES),
        rewardPages(after(setOf("a"), setOf("a", "b")).copy(goalJustReached = true, streakExtended = true, achievements = listOf("first_lesson")), levels))
    @Test fun aPartShowsOnlyTheResult() = assertEquals(listOf(RESULT), rewardPages(after(setOf("a"), setOf("a", "b")).copy(part = 1, parts = 3), levels))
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
        assertEquals(60, com.multilingo.app.ui.lesson.confetti(base, UNIT))
    }

    @Test fun finishingSoundFollowsAccuracy() = assertEquals(
        listOf(com.multilingo.app.audio.Cue.DONE, com.multilingo.app.audio.Cue.GOOD, com.multilingo.app.audio.Cue.GOOD, com.multilingo.app.audio.Cue.PERFECT),
        listOf(69, 70, 99, 100).map(com.multilingo.app.audio.Cue::finished))
}
