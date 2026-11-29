package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.CoursePosition
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.DailyGoal
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.Srs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** The daily goal and the course position are read from existing records, and are two different things. */
class DailyGoalTest {
    private val day = LocalDate.of(2026, 11, 29)
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    private val prog = Progression(pack.levels)
    private val lessons = pack.levels.flatMap { l -> l.units.flatMap { it.lessons } }.map { it.id }
    private fun goal(target: Int, xp: Int) = DailyGoal(target, xp, 0, 0, 0)

    @Test fun remainingAndPercent() {
        goal(20, 10).let { assertEquals(listOf(10, 50, 1), listOf(it.remaining, it.percent, it.lessonsEnough)) }
        goal(30, 5).let { assertEquals(listOf(25, 16, 3), listOf(it.remaining, it.percent, it.lessonsEnough)) }
        goal(20, 19).let { assertEquals(95, it.percent); assertFalse(it.reached) }
        goal(20, 75).let { assertEquals(listOf(0, 100, 0), listOf(it.remaining, it.percent, it.lessonsEnough)); assertTrue(it.reached) }
    }

    @Test fun todayIsCountedFromExistingRecordsOnly() {
        val repo = ProgressRepo(InMemoryRecordStore(), clock = { 1 }, today = { day })
        repo.addXp("fr", 10, "c", day) // a release build writes a shortened class name as source: it must not matter
        repo.addXp("es", 5, "scenario", day)
        repo.addXp("fr", 10, "Lesson", day.minusDays(1))
        repo.completeLesson("fr", lessons[0], 90)
        repo.saveSrs("fr", Srs.review(Srs.newCard("fr.v.a", day), Srs.recallFor(true, true), day))
        repo.saveSrs("fr", Srs.newCard("fr.v.b", day)) // never practised
        val s = ProgressSnapshot.of(repo, "fr", day)
        assertEquals(listOf(15, 2, 1, 1), listOf(s.todayXp, s.todayActivities, s.todayLessons, s.todayItems))
        assertEquals(listOf(0, 0), ProgressSnapshot.of(repo, "fr", day.plusDays(1)).let { listOf(it.todayXp, it.todayLessons) })
    }

    @Test fun reviewsGiveXpButDoNotMoveTheCourse() {
        val repo = ProgressRepo(InMemoryRecordStore(), clock = { 1 }, today = { day })
        val before = ProgressSnapshot.of(repo, "fr", day)
        repo.addXp("fr", 5, "DailyReview", day)
        val after = ProgressSnapshot.of(repo, "fr", day)
        assertEquals(5, after.todayXp - before.todayXp)
        assertEquals(CoursePosition.of(pack.levels, prog, before.courseState), CoursePosition.of(pack.levels, prog, after.courseState))
    }

    @Test fun positionAtTheStart() = CoursePosition.of(pack.levels, prog, CourseState())!!.let {
        assertEquals(listOf(1, 1, 0, 1, 0), listOf(it.levelNumber, it.unitNumber, it.unitDone, it.lessonNumber, it.levelsDone))
        assertEquals(0f, it.courseProgress)
    }

    @Test fun positionAfterOneLesson() = CoursePosition.of(pack.levels, prog, CourseState(setOf(lessons[0])))!!.let {
        assertEquals(listOf(1, 1, 1, 2), listOf(it.levelNumber, it.unitNumber, it.unitDone, it.lessonNumber))
        assertEquals(1f / (lessons.size + pack.levels.size), it.courseProgress)
        assertEquals(prog.levelProgress(1, CourseState(setOf(lessons[0]))), it.levelProgress)
    }

    @Test fun onlyTheTestIsLeft() {
        val l1 = pack.levels[0].units.flatMap { it.lessons }.map { it.id }.toSet()
        CoursePosition.of(pack.levels, prog, CourseState(l1))!!.let { assertNull(it.unit); assertNull(it.lesson); assertEquals(0, it.lessonsLeft); assertFalse(it.complete) }
    }

    @Test fun courseComplete() = CoursePosition.of(pack.levels, prog, CourseState(lessons.toSet(), pack.levels.map { it.ordinal }.toSet()))!!.let {
        assertTrue(it.complete); assertEquals(1f, it.courseProgress); assertEquals(pack.levels.size, it.levelsDone)
    }
}
