package com.multilingo.app.data

import com.multilingo.app.domain.StreakState

/**
 * Merges two copies of the same learner's progress (this device and the server) without losing work.
 *
 * Rules (Milestone 1 snapshot sync; per-event sync with tombstones replaces this in Milestone 2):
 * - Lesson records: union; per lesson the higher completion count and best accuracy.
 * - XP per day: union; per day the higher value. Total XP: the higher of the two totals.
 * - Streak: the copy that practiced most recently; longest streak is the maximum of both.
 * - Mistakes: union by item; highest miss count, latest miss date. (A mistake cleared on only one
 *   device can come back once; that is the safe direction.)
 * - Settings, name and active course are device preferences: the local copy wins when set.
 */
object ProfileMerge {
    fun merge(local: UserProfile, remote: UserProfile): UserProfile {
        val courseIds = local.courses.keys + remote.courses.keys
        val courses = courseIds.associateWith { id ->
            val a = local.progressFor(id)
            val b = remote.progressFor(id)
            val lessons = (a.lessons.keys + b.lessons.keys).associateWith { lid ->
                val x = a.lessons[lid] ?: LessonRecord()
                val y = b.lessons[lid] ?: LessonRecord()
                LessonRecord(maxOf(x.timesCompleted, y.timesCompleted), maxOf(x.bestAccuracy, y.bestAccuracy))
            }
            CourseProgress(lessons, maxOf(a.startUnit, b.startUnit))
        }
        val xpByDay = (local.xpByDay.keys + remote.xpByDay.keys).associateWith { maxOf(local.xpOn(it), remote.xpOn(it)) }
        val mistakes = (local.mistakes + remote.mistakes)
            .groupBy { it.courseId to it.ref }
            .map { (_, group) -> group.reduce { m, n -> m.copy(count = maxOf(m.count, n.count), lastMissedEpochDay = maxOf(m.lastMissedEpochDay, n.lastMissedEpochDay)) } }
            .sortedByDescending { it.lastMissedEpochDay }
            .take(200)
        return local.copy(
            onboarded = local.onboarded || remote.onboarded,
            name = local.name.ifBlank { remote.name },
            activeCourseId = local.activeCourseId ?: remote.activeCourseId,
            courses = courses,
            totalXp = maxOf(local.totalXp, remote.totalXp),
            xpByDay = xpByDay,
            streak = mergeStreak(local.streak, remote.streak),
            mistakes = mistakes,
        )
    }

    private fun mergeStreak(a: StreakState, b: StreakState): StreakState {
        val newer = when {
            a.lastActive == null -> b
            b.lastActive == null -> a
            a.lastActive.isAfter(b.lastActive) -> a
            b.lastActive.isAfter(a.lastActive) -> b
            a.current >= b.current -> a
            else -> b
        }
        return newer.copy(longest = maxOf(a.longest, b.longest, newer.current))
    }
}
