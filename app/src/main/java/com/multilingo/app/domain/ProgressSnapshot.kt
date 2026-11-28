package com.multilingo.app.domain

import com.multilingo.app.data.records.MistakeEntry
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.ScenarioRecord
import java.time.LocalDate

/**
 * Everything the screens show about progress, worked out once per change on a background thread. Screens only read it, so
 * drawing never queries or parses records.
 */
data class ProgressSnapshot(
    val courseState: CourseState = CourseState(),
    val todayXp: Int = 0,
    val totalXp: Int = 0,
    val streak: StreakState = StreakState(),
    val xpByDay: Map<LocalDate, Int> = emptyMap(),
    val mistakes: List<MistakeEntry> = emptyList(),
    val dueCount: Int = 0,
    val stats: LearnerStats = LearnerStats(),
    val achievements: Set<String> = emptySet(),
    val scenarios: Map<String, ScenarioRecord> = emptyMap(),
    val cards: Map<String, SrsCard> = emptyMap(),
    val lessonBest: Map<String, Int> = emptyMap(),
) {
    companion object {
        fun of(repo: ProgressRepo, courseId: String?, today: LocalDate): ProgressSnapshot {
            val xp = repo.xpByDay()
            val streak = repo.streak(xp)
            val total = xp.values.sum()
            val base = ProgressSnapshot(todayXp = xp[today] ?: 0, totalXp = total, streak = streak, xpByDay = xp,
                stats = repo.stats(streak, total), achievements = repo.achievements())
            if (courseId == null) return base
            val cards = repo.srsCards(courseId)
            return base.copy(
                courseState = repo.courseState(courseId), mistakes = repo.mistakes(courseId),
                dueCount = Srs.dueQueue(cards, today).size, scenarios = repo.scenarios(courseId),
                cards = cards.associateBy { it.itemId }, lessonBest = repo.lessonBests(courseId),
            )
        }
    }
}
