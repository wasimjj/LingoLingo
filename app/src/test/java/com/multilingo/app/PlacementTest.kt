package com.multilingo.app

import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.ItemIndex
import com.multilingo.app.domain.LessonTests
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.Placement
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.CourseMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** The questions that find a starting level, and the short test that opens a lesson further on. */
class PlacementTest {
    private val packs = File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s\\d+\\.json")) }!!.sorted().map { PackParser.parse(it.readText()) }
    private val course = PackAdapter.toCourse(packs)
    private val levels = packs.flatMap { it.levels }.sortedBy { it.ordinal }

    @Test fun fiveQuestionsFindEveryLevelOfTheReleasedCourse() {
        val p = Placement.of(levels.take(20), course, Random(1))
        assertEquals("every level has a question", 20, p.questions.size)
        for (knows in 0..19) { // knows the levels up to this one: starts at the next
            var at = p
            while (true) at = at.answer((at.question ?: break).level <= knows)
            assertTrue(at.asked <= Placement.QUESTIONS)
            assertEquals(knows + 1, at.start)
        }
    }

    @Test fun aLongCourseNeverPlacesAnyoneAboveWhatTheyShowed() {
        val p = Placement.of(levels, course, Random(2))
        for (knows in 0..levels.size) {
            var at = p
            while (true) at = at.answer((at.question ?: break).level <= knows)
            assertTrue("$knows → ${at.start}", at.start <= knows + 1 && at.start >= knows - 2)
        }
    }

    @Test fun questionsHaveFourDifferentAnswers() = repeat(20) { seed ->
        Placement.of(levels, course, Random(seed)).questions.values.forEach { q -> assertEquals(q.prompt, 4, q.options.toSet().size); assertTrue(q.correct in 0..3) }
    }

    @Test fun aCourseWithoutQuestionsStartsAtTheBeginning() = Placement(listOf(1, 2, 3), emptyMap()).let { assertEquals(null, it.question); assertEquals(1, it.start) }

    @Test fun aPassedLessonTestOpensTheLessonAndTheOnesBeforeIt() {
        val prog = Progression(levels)
        val ids = levels[0].units.flatMap { u -> u.lessons.map { it.id } }
        val repo = ProgressRepo(InMemoryRecordStore(), clock = { 5 }, today = { LocalDate.of(2026, 12, 30) })
        repo.completeLesson("fr", ids[0], 100)
        val before = repo.courseState("fr")
        assertEquals(NodeState.LOCKED, prog.lessonState(ids[6], before))
        val index = ItemIndex(course)
        val asked = LessonTests.items(levels[0], ids[6], before, index, Random(3)).mapNotNull(index::id).toSet()
        val lessons = levels[0].units.flatMap { it.lessons }
        assertTrue("only what comes before, without what is done", asked.isNotEmpty() && asked.all { id -> lessons.subList(1, 6).any { id in it.vocab || id in it.sentences } })

        repo.openLesson("fr", ids[6])
        val s = repo.courseState("fr")
        assertEquals(before.copy(openedLessons = setOf(ids[6])), s)
        assertEquals(NextStep.Lesson(1, ids[6]), prog.next(s))
        assertTrue((1..6).all { prog.lessonState(ids[it], s) == NodeState.AVAILABLE })
        assertEquals(NodeState.LOCKED, prog.lessonState(ids[7], s))
        assertEquals(StepStatus.CURRENT, CourseMap.of(levels, prog, s).levels[0].status)
        // The rest done: the level test is next, although skipped lessons are open.
        assertEquals(NextStep.LevelTest(1), prog.next(s.copy(completedLessons = s.completedLessons + ids.drop(6))))
        // Another course, or a level that is still closed, is not touched.
        assertEquals(CourseState(), repo.courseState("de"))
        assertEquals(NodeState.LOCKED, prog.lessonState(levels[1].units[0].lessons[0].id, s))
    }
}
