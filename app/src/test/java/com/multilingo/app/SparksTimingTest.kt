package com.multilingo.app

import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.GoalPlan
import com.multilingo.app.domain.LessonPart
import com.multilingo.app.domain.PartScore
import com.multilingo.app.domain.Sparks
import com.multilingo.app.ui.Activity
import com.multilingo.app.ui.reward
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** A lesson in parts pays its Sparks once, with its last part: never for part 1 or 2, never again on a replay. */
class SparksTimingTest {
    private val day = LocalDate.of(2026, 12, 9)
    private val course = "fr"

    /** Plays part [part] of [parts] the way AppViewModel.record does, and returns the Sparks it earned. */
    private fun play(repo: ProgressRepo, part: Int, parts: Int, minutes: Long = 2, correct: Int = 10): Int {
        val before = repo.courseState(course)
        val millisBefore = repo.timeOn(day)
        repo.addTime(minutes * 60_000, "Lesson", day)
        val done = repo.finishLessonPart(course, "k1", parts, part, PartScore(correct, 10, 60_000), checkpoint = false, source = "Lesson")
        val act = Activity.Lesson(1, "k1", LessonKind.LEARN, LessonPart(part, emptyList(), emptyList()), parts)
        return reward(repo, course, emptyList(), day, act, 0L, millisBefore, before, repo.courseState(course), done, false, emptyList(), 0, null).sparks
    }

    private fun repo() = ProgressRepo(InMemoryRecordStore(), today = { day })

    @Test fun noSparksForPartsOneAndTwoThenTheLessonPaysOnce() {
        val r = repo()
        assertEquals(0, play(r, 0, 3)); assertEquals(0, play(r, 1, 3))
        assertEquals(0, r.sparks())
        assertEquals(Sparks.LESSON + Sparks.PERFECT, play(r, 2, 3))
        assertEquals(Sparks.LESSON + Sparks.PERFECT, r.sparks())
    }

    @Test fun replayingACompletedLessonPaysNothing() {
        val r = repo()
        (0..2).forEach { play(r, it, 3) }
        val total = r.sparks()
        assertEquals(listOf(0, 0, 0), (0..2).map { play(r, it, 3) })
        assertEquals(total, r.sparks())
    }

    /** The daily goal reached during part 1 pays with the whole lesson, on the same reward screen; only once that day. */
    @Test fun goalSparksReachedInAPartWaitForTheLesson() {
        val r = repo()
        r.saveGoalPlan(GoalPlan(5))
        assertEquals(0, play(r, 0, 3, minutes = 6))
        assertEquals(0, play(r, 1, 3))
        assertEquals(Sparks.LESSON + Sparks.PERFECT + Sparks.goal(5), play(r, 2, 3))
        (0..2).forEach { assertEquals(0, play(r, it, 3)) } // a replay the same day: neither the lesson nor the goal again
        assertEquals(Sparks.LESSON + Sparks.PERFECT + Sparks.goal(5), r.sparks())
    }

    /** Lessons are cut into 1, 2 or 3 parts: the reward follows the last part, whatever the count. */
    @Test fun lessonsWithOneOrTwoPartsToo() {
        val one = repo(); assertEquals(Sparks.LESSON + Sparks.PERFECT, play(one, 0, 1))
        val two = repo(); assertEquals(0, play(two, 0, 2)); assertEquals(Sparks.LESSON, play(two, 1, 2, correct = 9))
    }
}
