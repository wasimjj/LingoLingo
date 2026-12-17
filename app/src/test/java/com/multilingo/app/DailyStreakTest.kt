package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.STREAK_LESSONS_FROM
import com.multilingo.app.domain.PartScore
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** The daily streak needs one whole lesson (sublevel) a day: not a part, not a review, and never the same day twice. */
class DailyStreakTest {
    private var day: LocalDate = STREAK_LESSONS_FROM.plusDays(3)
    private val r = ProgressRepo(InMemoryRecordStore(), clock = { 1L }, today = { day })

    private fun part(lesson: String, i: Int, of: Int) =
        r.finishLessonPart("fr", lesson, of, i, PartScore(5, 5, 60_000), checkpoint = false, source = "Lesson")
    private fun lesson(id: String, of: Int = 2) = (0 until of).forEach { part(id, it, of) }

    @Test fun oneWholeLessonCompletesTheDay() {
        lesson("a")
        assertEquals(1, r.streak().current)
        assertEquals(day, r.streak().lastActive)
    }

    @Test fun partOfALessonIsNotEnough() {
        part("a", 0, of = 3); part("a", 1, of = 3)
        assertEquals(0, r.streak().current)
        part("a", 2, of = 3)
        assertEquals(1, r.streak().current)
    }

    @Test fun otherActivitiesDoNotCount() {
        r.addXp("fr", 10, "DailyReview"); r.addXp("fr", 10, "Bonus"); r.addXp("fr", 20, "Scenario"); r.addXp("fr", 50, "LevelTest")
        assertEquals(0, r.streak().current)
    }

    @Test fun moreLessonsTheSameDayCountOnce() {
        lesson("a"); lesson("b"); lesson("a") // a repeat as well
        assertEquals(1, r.streak().current)
        day = day.plusDays(1); lesson("c")
        assertEquals(2, r.streak().current)
    }

    @Test fun daysEarnedBeforeTheRuleStayEarned() {
        day = STREAK_LESSONS_FROM.minusDays(2); r.addXp("fr", 10, "DailyReview")
        day = STREAK_LESSONS_FROM.minusDays(1); r.addXp("fr", 10, "Bonus")
        day = STREAK_LESSONS_FROM; lesson("a")
        assertEquals(3, r.streak().current)
    }

    /**
     * Flying west after a lesson turns the local date back a day. Each lesson keeps the date it was saved with, so the streak is
     * replayed in date order: the earlier date fills its own day, the latest day stays the last one, and no day counts twice.
     */
    @Test fun timezoneChangesNeitherDoubleNorBreakADay() {
        val first = day
        lesson("a")
        day = first.minusDays(1); lesson("b")
        assertEquals(first, r.streak().lastActive)
        assertEquals(2, r.streak().current)
        day = first; lesson("c") // back home, the same day as "a"
        assertEquals(2, r.streak().current)
        day = first.plusDays(1); lesson("d")
        assertEquals(3, r.streak().current)
        assertEquals(setOf(first.minusDays(1), first, first.plusDays(1)), r.streakDays())
    }

    @Test fun replayingTheSameRecordsGivesTheSameStreak() {
        lesson("a"); day = day.plusDays(1); lesson("b")
        val once = r.streak()
        repeat(3) { assertEquals(once, r.streak()) }
    }
}
