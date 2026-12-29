package com.multilingo.app

import com.multilingo.app.data.Course
import com.multilingo.app.data.CoursePack
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.ItemIndex
import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LevelTests
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.Recall
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** WP2: the five French levels can be played from the first lesson to the last level test. */
class ProgressionTest {
    private val pack: CoursePack by lazy {
        val f = File("../content-packs/build/fr-en-s01.json")
        assertTrue("Missing $f: compile content first", f.exists())
        PackParser.parse(f.readText())
    }
    private val course: Course by lazy { PackAdapter.toCourse(listOf(pack)) }
    private val progression by lazy { Progression(pack.levels) }

    /** Plays a session answering everything correctly (or wrongly for the first [wrong] answers). */
    private fun play(kind: SessionKind, lessonId: String?, exercises: List<Exercise>, wrong: Int = 0): Int {
        val s = LessonSession(kind, course.id, lessonId, exercises)
        var mistakes = wrong
        var guard = 0
        while (!s.isFinished) {
            val ex = s.current!!
            val answer = if (mistakes > 0 && ex !is Exercise.MatchPairs) { mistakes--; UserAnswer.Text("zzz-wrong") } else ExerciseChecks.correctAnswer(ex)
            s.submit(answer)
            s.advance()
            check(++guard < 500) { "session did not finish" }
        }
        return s.result().accuracy
    }

    @Test fun fiveLevelsArePlayableFromStartToFinish() {
        assertEquals(5, pack.levels.size)
        var state = CourseState()
        val random = Random(42)
        val gen = ExerciseGenerator(course, random)
        val index = ItemIndex(course)
        var lessonsPlayed = 0
        loop@ while (true) {
            when (val step = progression.next(state)) {
                is NextStep.Lesson -> {
                    assertEquals(NodeState.AVAILABLE, progression.lessonState(step.lessonId, state))
                    val lesson = course.lesson(step.lessonId)!!
                    val accuracy = play(SessionKind.LESSON, lesson.id, gen.forLesson(lesson, GeneratorOptions(listening = true)))
                    assertEquals(100, accuracy)
                    state = state.copy(completedLessons = state.completedLessons + lesson.id)
                    lessonsPlayed++
                }
                is NextStep.LevelTest -> {
                    val level = pack.levels.first { it.ordinal == step.levelOrdinal }
                    assertEquals(NodeState.AVAILABLE, progression.levelTestState(level.ordinal, state))
                    val items = LevelTests.items(level, index, random)
                    assertTrue("level ${level.ordinal} test has ${items.size} items", items.size >= 15)
                    val accuracy = play(SessionKind.PRACTICE, null, gen.forItems(items))
                    assertTrue(LevelTests.passed(level, accuracy))
                    state = state.copy(passedLevelTests = state.passedLevelTests + level.ordinal)
                }
                NextStep.CourseComplete -> break@loop
            }
            check(lessonsPlayed < 500)
        }
        assertEquals(pack.levels.sumOf { lv -> lv.units.sumOf { it.lessons.size } }, lessonsPlayed)
        assertEquals((1..5).toSet(), state.passedLevelTests)
        pack.levels.forEach { assertEquals(1f, progression.levelProgress(it.ordinal, state)) }
    }

    @Test fun levelsUnlockOnlyAfterThePreviousLevelTest() {
        val l1 = pack.levels[0]
        val l2first = pack.levels[1].units[0].lessons[0].id
        val allL1 = l1.units.flatMap { it.lessons }.map { it.id }.toSet()
        assertEquals(NodeState.AVAILABLE, progression.lessonState(l1.units[0].lessons[0].id, CourseState()))
        assertEquals(NodeState.LOCKED, progression.lessonState(l1.units[0].lessons[1].id, CourseState()))
        assertEquals(NodeState.AVAILABLE, progression.levelTestState(4, CourseState())) // any level's test, at any time
        val doneL1 = CourseState(completedLessons = allL1)
        assertEquals(NodeState.AVAILABLE, progression.levelTestState(1, doneL1))
        assertEquals(NodeState.LOCKED, progression.lessonState(l2first, doneL1))
        assertEquals(NextStep.LevelTest(1), progression.next(doneL1))
        assertEquals(NodeState.AVAILABLE, progression.lessonState(l2first, doneL1.copy(passedLevelTests = setOf(1))))
    }

    @Test fun passingAnyLevelTestMovesTheLearnerThere() {
        val jumped = CourseState(passedLevelTests = setOf(3))
        assertEquals(NextStep.Lesson(4, pack.levels[3].units[0].lessons[0].id), progression.next(jumped))
        // What was skipped is open to go back to; what comes after still waits; an earlier test later on moves nobody back.
        assertEquals(NodeState.AVAILABLE, progression.lessonState(pack.levels[0].units[0].lessons[1].id, jumped))
        assertEquals(NodeState.LOCKED, progression.lessonState(pack.levels[4].units[0].lessons[0].id, jumped))
        assertEquals(progression.next(jumped), progression.next(jumped.copy(passedLevelTests = setOf(1, 3))))
        assertEquals(NextStep.CourseComplete, progression.next(CourseState(passedLevelTests = setOf(5))))
    }

    @Test fun failingALevelTestKeepsTheNextLevelLocked() {
        val level = pack.levels[0]
        val index = ItemIndex(course)
        val items = LevelTests.items(level, index, Random(1))
        val accuracy = play(SessionKind.PRACTICE, null, ExerciseGenerator(course, Random(1)).forItems(items), wrong = 8)
        assertTrue("accuracy $accuracy", accuracy < level.test.passMark)
        assertFalse(LevelTests.passed(level, accuracy))
    }

    @Test fun placementOpensEarlierLevelsAndStartsLater() {
        val placed = CourseState(startLevel = 3)
        val l1second = pack.levels[0].units[0].lessons[1].id
        assertEquals(NodeState.AVAILABLE, progression.lessonState(l1second, placed)) // open for review
        assertEquals(NodeState.AVAILABLE, progression.levelTestState(2, placed)) // can test out
        assertEquals(NextStep.Lesson(3, pack.levels[2].units[0].lessons[0].id), progression.next(placed))
        assertEquals(NodeState.LOCKED, progression.lessonState(pack.levels[3].units[0].lessons[0].id, placed))
    }

    @Test fun everyLevelHasReviewsCheckpointsAndSpeaking() {
        for (lv in pack.levels) {
            val kinds = lv.units.flatMap { it.lessons }.map { it.kind }.toSet()
            assertTrue("level ${lv.ordinal} needs checkpoints", LessonKind.CHECKPOINT in kinds)
            assertTrue("level ${lv.ordinal} needs speaking", LessonKind.SPEAKING in kinds)
            assertTrue("level ${lv.ordinal} needs review or listening", LessonKind.REVIEW in kinds || LessonKind.LISTENING in kinds)
            assertTrue(lv.units.all { it.grammar.isNotEmpty() })
            assertTrue(lv.units.flatMap { it.grammar }.all { pack.grammar[it]?.body != null })
        }
    }

    @Test fun spacedRepetitionGrowsIntervalsAndResetsOnLapse() {
        val d0 = LocalDate.of(2026, 1, 1)
        var c = Srs.newCard("fr.v.bonjour", d0)
        c = Srs.review(c, Recall.GOOD, d0); assertEquals(1, c.intervalDays)
        c = Srs.review(c, Recall.GOOD, c.due); assertEquals(3, c.intervalDays)
        c = Srs.review(c, Recall.GOOD, c.due); assertTrue(c.intervalDays >= 7)
        assertTrue(Srs.isLearned(c))
        val before = c.intervalDays
        c = Srs.review(c, Recall.AGAIN, c.due)
        assertEquals(1, c.intervalDays); assertEquals(1, c.lapses); assertTrue(c.ease < 2.5)
        assertTrue(before > c.intervalDays)
        assertEquals(Recall.HARD, Srs.recallFor(correctFirstTry = false, correctEventually = true))
        // Due queue: most overdue first, future cards excluded.
        val today = d0.plusDays(10)
        val cards = listOf(c.copy(itemId = "a", due = today.minusDays(1)), c.copy(itemId = "b", due = today.minusDays(5)),
            c.copy(itemId = "c", due = today.plusDays(2)))
        assertEquals(listOf("b", "a"), Srs.dueQueue(cards, today).map { it.itemId })
    }

    @Test fun scenarioXpCannotBeFarmed() {
        assertEquals(30, com.multilingo.app.domain.Rewards.scenarioXp(null, 92, 3))
        assertEquals(10, com.multilingo.app.domain.Rewards.scenarioXp(60, 92, 3))
        assertEquals(5, com.multilingo.app.domain.Rewards.scenarioXp(92, 92, 3))
        assertEquals(5, com.multilingo.app.domain.Rewards.scenarioXp(100, 40, 0))
    }

    @Test fun achievementsUnlockOnceFromStats() {
        val stats = LearnerStats(lessonsCompleted = 12, perfectLessons = 1, levelsPassed = 1, longestStreak = 3, wordsLearned = 60)
        val first = Achievements.newlyUnlocked(stats, emptySet()).map { it.id }.toSet()
        assertTrue(first.containsAll(setOf("first_lesson", "lessons_10", "perfect_1", "level_1", "streak_3", "words_50")))
        assertFalse("lessons_50" in first)
        assertTrue(Achievements.newlyUnlocked(stats, first).isEmpty())
        assertEquals(12, Achievements.byId("lessons_50")!!.progress(stats))
    }
}
