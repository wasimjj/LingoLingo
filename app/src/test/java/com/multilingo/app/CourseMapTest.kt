package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.CoursePosition
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.NextStep
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.PathNews
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.StepStatus.CURRENT
import com.multilingo.app.domain.StepStatus.DONE
import com.multilingo.app.domain.StepStatus.LOCKED
import com.multilingo.app.domain.StepStatus.NEXT
import com.multilingo.app.domain.StepStatus.OPEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** M4.3: the path and level screens show exactly what [Progression] says, for every step of the course. */
class CourseMapTest {
    private val levels = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText()).levels
    private val prog = Progression(levels)
    private fun ids(n: Int) = levels[n - 1].units.flatMap { u -> u.lessons.map { it.id } }
    private fun map(s: CourseState) = CourseMap.of(levels, prog, s)
    private fun states(s: CourseState) = map(s).levels.map { it.status }

    @Test fun aNewLearner() = map(CourseState()).let { m ->
        assertEquals(listOf(CURRENT, NEXT, LOCKED, LOCKED, LOCKED), m.levels.map { it.status })
        assertEquals(listOf(CURRENT, NEXT, LOCKED), m.level(1)!!.units.map { it.status })
        assertEquals(listOf(LOCKED, LOCKED, LOCKED, LOCKED), m.level(2)!!.units.map { it.status })
        assertEquals(listOf(0, 88, 0, 0), listOf(m.lessonsDone, m.lessons, m.levelsDone, m.level(1)!!.percent))
    }

    @Test fun inTheMiddleOfALevel() = map(CourseState(ids(1).toSet() + ids(2).take(7), setOf(1))).let { m ->
        assertEquals(listOf(DONE, CURRENT, NEXT, LOCKED, LOCKED), m.levels.map { it.status })
        val l = m.current!!
        assertEquals(listOf(DONE, CURRENT, NEXT, LOCKED), l.units.map { it.status })
        assertEquals(listOf(7, 20, 13, 1, 33), listOf(l.lessonsDone, l.lessons, l.lessonsLeft, l.unitsDone, l.percent))
        assertEquals(levels[1].units[1].lessons[2].title, l.currentUnit!!.nextLesson)
        assertEquals(100, m.level(1)!!.percent)
    }

    @Test fun onlyTheTestIsLeft() = map(CourseState(ids(1).toSet())).current!!.let {
        assertEquals(1, it.number); assertNull(it.currentUnit); assertEquals(NodeState.AVAILABLE, it.test); assertEquals(93, it.percent)
    }

    @Test fun placementLeavesEarlierLevelsOpenNotDone() = map(CourseState(startLevel = 4)).let { m ->
        assertEquals(listOf(OPEN, OPEN, OPEN, CURRENT, NEXT), m.levels.map { it.status })
        assertTrue(m.level(1)!!.units.all { it.status == OPEN })
        assertEquals(0, m.levelsDone)
    }

    @Test fun courseComplete() = states(CourseState(levels.flatMap { ids(it.ordinal) }.toSet(), (1..5).toSet())).let { s -> assertTrue(s.all { it == DONE }) }

    /** Walks the whole course step by step: the screen, the goal screen and the rules always name the same place. */
    @Test fun everyStepAgreesWithTheRules() {
        for (start in 1..5) {
            var s = CourseState(startLevel = start)
            var steps = 0
            while (true) {
                val m = map(s)
                val next = prog.next(s)
                val here = m.levels.filter { it.status == CURRENT }
                if (next == NextStep.CourseComplete) { assertTrue(here.isEmpty()); break }
                val p = CoursePosition.of(levels, prog, s)!!
                assertEquals(p.levelNumber, here.single().number)
                assertEquals(p.unit, here.single().currentUnit?.unit)
                assertEquals(p.levelProgress, here.single().progress)
                assertEquals(p.lessonsLeft, here.single().lessonsLeft)
                m.levels.forEach { l ->
                    assertEquals(l.status in listOf(DONE, CURRENT, OPEN), prog.levelUnlocked(l.number, s) || prog.levelCompleted(l.number, s))
                    l.units.forEach { u -> if (u.status == LOCKED || u.status == NEXT) assertTrue(u.unit.lessons.none { prog.lessonState(it.id, s) == NodeState.AVAILABLE }) }
                }
                val before = s
                s = when (next) {
                    is NextStep.Lesson -> s.copy(completedLessons = s.completedLessons + next.lessonId)
                    is NextStep.LevelTest -> s.copy(passedLevelTests = s.passedLevelTests + next.levelOrdinal)
                    NextStep.CourseComplete -> s
                }
                val news = CourseMap.news(levels, before, s)
                when (next) {
                    is NextStep.LevelTest -> assertEquals(PathNews.LevelDone(levels[next.levelOrdinal - 1], levels.getOrNull(next.levelOrdinal)), news)
                    is NextStep.Lesson -> {
                        val u = levels[next.levelOrdinal - 1].units.first { x -> x.lessons.any { it.id == next.lessonId } }
                        if (u.lessons.last().id == next.lessonId) assertEquals(u, (news as PathNews.UnitDone).unit) else assertNull(news)
                    }
                    NextStep.CourseComplete -> {}
                }
                steps++
            }
            assertTrue(steps > 0)
        }
    }

    @Test fun repeatingALessonIsNoNews() = CourseState(ids(1).toSet()).let { assertNull(CourseMap.news(levels, it, it.copy())) }
    @Test fun aConversationAlreadyPlayedStaysOpenWhenItsLevelMovesLater() {
        val newLearner = CourseState()
        assertTrue(!prog.scenarioOpen(3, played = false, newLearner))
        assertTrue(prog.scenarioOpen(3, played = true, newLearner))
        assertTrue(prog.scenarioOpen(1, played = false, newLearner))
    }

    @Test fun everyStatusHasItsOwnMeaning() = assertEquals(5, StepStatus.entries.size)
}