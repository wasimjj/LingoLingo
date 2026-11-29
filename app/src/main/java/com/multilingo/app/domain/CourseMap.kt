package com.multilingo.app.domain

import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.UnitPack

/** DONE finished · CURRENT holds the next step · OPEN may be studied (placement skipped it) · NEXT opens after the current one · LOCKED later. */
enum class StepStatus { DONE, CURRENT, OPEN, NEXT, LOCKED }

data class UnitView(val unit: UnitPack, val number: Int, val status: StepStatus, val done: Int, val total: Int, val nextLesson: String?) {
    val share: Float get() = if (total == 0) 1f else done.toFloat() / total
}

data class LevelView(val level: LevelPack, val status: StepStatus, val progress: Float, val units: List<UnitView>, val testPassed: Boolean, val test: NodeState) {
    val number: Int get() = level.ordinal
    val percent: Int get() = (progress * 100).toInt()
    val lessons: Int get() = units.sumOf { it.total }
    val lessonsDone: Int get() = units.sumOf { it.done }
    val lessonsLeft: Int get() = lessons - lessonsDone
    val unitsDone: Int get() = units.count { it.status == StepStatus.DONE }
    val currentUnit: UnitView? get() = units.firstOrNull { it.status == StepStatus.CURRENT }
}

/** What became complete between two states. At most one, the biggest. */
sealed interface PathNews {
    /** [opened] is the level that became available, if there is one. */
    data class LevelDone(val level: LevelPack, val opened: LevelPack?) : PathNews
    data class UnitDone(val level: LevelPack, val unit: UnitPack, val next: UnitPack?) : PathNews
}

/** How the whole course looks to the learner. Derived from [Progression] only: it shows the rules and decides nothing. */
data class CourseMap(val levels: List<LevelView>) {
    val lessons: Int get() = levels.sumOf { it.lessons }
    val lessonsDone: Int get() = levels.sumOf { it.lessonsDone }
    val levelsDone: Int get() = levels.count { it.testPassed }
    val current: LevelView? get() = levels.firstOrNull { it.status == StepStatus.CURRENT }
    fun level(n: Int) = levels.firstOrNull { it.number == n }
    fun after(n: Int) = level(n + 1)

    companion object {
        fun of(levels: List<LevelPack>, prog: Progression, s: CourseState): CourseMap {
            val next = prog.next(s)
            val here = when (next) { is NextStep.Lesson -> next.levelOrdinal; is NextStep.LevelTest -> next.levelOrdinal; NextStep.CourseComplete -> null }
            val lessonId = (next as? NextStep.Lesson)?.lessonId
            return CourseMap(levels.sortedBy { it.ordinal }.map { l ->
                val currentUnit = l.units.indexOfFirst { u -> u.lessons.any { it.id == lessonId } }
                val status = when {
                    l.ordinal == here -> StepStatus.CURRENT
                    prog.levelCompleted(l.ordinal, s) -> StepStatus.DONE
                    prog.levelUnlocked(l.ordinal, s) -> StepStatus.OPEN
                    here != null && l.ordinal == here + 1 -> StepStatus.NEXT
                    else -> StepStatus.LOCKED
                }
                val units = l.units.mapIndexed { i, u ->
                    val done = u.lessons.count { it.id in s.completedLessons }
                    val st = when {
                        done == u.lessons.size -> StepStatus.DONE
                        i == currentUnit -> StepStatus.CURRENT
                        u.lessons.any { prog.lessonState(it.id, s) == NodeState.AVAILABLE } -> StepStatus.OPEN
                        currentUnit >= 0 && i == currentUnit + 1 -> StepStatus.NEXT
                        else -> StepStatus.LOCKED
                    }
                    UnitView(u, i + 1, st, done, u.lessons.size, u.lessons.firstOrNull { it.id !in s.completedLessons }?.title)
                }
                LevelView(l, status, prog.levelProgress(l.ordinal, s), units, l.ordinal in s.passedLevelTests, prog.levelTestState(l.ordinal, s))
            })
        }

        fun news(levels: List<LevelPack>, before: CourseState, after: CourseState): PathNews? {
            (after.passedLevelTests - before.passedLevelTests).maxOrNull()?.let { n ->
                levels.firstOrNull { it.ordinal == n }?.let { return PathNews.LevelDone(it, levels.firstOrNull { l -> l.ordinal == n + 1 }) }
            }
            fun done(u: UnitPack, s: CourseState) = u.lessons.all { it.id in s.completedLessons }
            for (l in levels.sortedByDescending { it.ordinal }) l.units.lastOrNull { done(it, after) && !done(it, before) }?.let { u ->
                return PathNews.UnitDone(l, u, l.units.drop(l.units.indexOf(u) + 1).firstOrNull { !done(it, after) })
            }
            return null
        }
    }
}