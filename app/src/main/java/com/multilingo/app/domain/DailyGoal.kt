package com.multilingo.app.domain

import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.LessonPack
import com.multilingo.app.data.UnitPack

/**
 * Today's goal as it is defined today: an XP target over all courses. Minutes and words *learned* today are not recorded, so they are not shown.
 * The streak needs any finished activity, not the goal.
 */
data class DailyGoal(val target: Int, val xp: Int, val activities: Int, val lessons: Int, val items: Int) {
    val reached: Boolean get() = xp >= target
    val remaining: Int get() = (target - xp).coerceAtLeast(0)
    val fraction: Float get() = if (target <= 0) 1f else (xp.toFloat() / target).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * 100).toInt()
    /** Lessons that are certainly enough: a lesson is worth at least [Rewards.LESSON]. */
    val lessonsEnough: Int get() = (remaining + Rewards.LESSON - 1) / Rewards.LESSON
}

/** Where the learner is in the course: lesson, unit, level, course. Unlike the goal, this never resets. */
data class CoursePosition(
    val level: LevelPack,
    val levelProgress: Float,
    val levelNumber: Int,
    val levels: Int,
    val levelsDone: Int,
    val courseProgress: Float,
    /** Null when only the level test is left (or everything is done). */
    val unit: UnitPack?,
    val unitNumber: Int,
    val unitDone: Int,
    val lesson: LessonPack?,
    val lessonNumber: Int,
    val lessonsLeft: Int,
    val complete: Boolean,
    /** Finished lessons per unit of the level, as shares. */
    val unitShares: List<Float>,
) {
    companion object {
        fun of(levels: List<LevelPack>, prog: Progression, s: CourseState): CoursePosition? {
            if (levels.isEmpty()) return null
            val next = prog.next(s)
            val level = when (next) {
                is NextStep.Lesson -> levels.first { it.ordinal == next.levelOrdinal }
                is NextStep.LevelTest -> levels.first { it.ordinal == next.levelOrdinal }
                NextStep.CourseComplete -> levels.maxBy { it.ordinal }
            }
            val lessonId = (next as? NextStep.Lesson)?.lessonId
            val unit = level.units.firstOrNull { u -> u.lessons.any { it.id == lessonId } }
            fun done(u: UnitPack) = u.lessons.count { it.id in s.completedLessons }
            val i = unit?.lessons?.indexOfFirst { it.id == lessonId } ?: -1
            return CoursePosition(
                level = level, levelProgress = prog.levelProgress(level.ordinal, s), levelNumber = level.ordinal, levels = levels.size,
                levelsDone = levels.count { it.ordinal in s.passedLevelTests }, courseProgress = prog.courseProgress(s),
                unit = unit, unitNumber = level.units.indexOf(unit) + 1, unitDone = unit?.let(::done) ?: 0,
                lesson = unit?.lessons?.getOrNull(i), lessonNumber = i + 1,
                lessonsLeft = level.units.flatMap { it.lessons }.count { it.id !in s.completedLessons },
                complete = next == NextStep.CourseComplete,
                unitShares = level.units.map { if (it.lessons.isEmpty()) 1f else done(it).toFloat() / it.lessons.size },
            )
        }
    }
}
