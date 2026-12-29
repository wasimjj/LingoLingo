package com.multilingo.app.domain

import com.multilingo.app.data.records.MistakeEntry
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.ScenarioRecord
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Reads and shows one after the other. Without it a slow read that began before a lesson was saved could finish after
 * a newer one and put older progress back on the screen.
 */
class InOrder {
    private val lock = Mutex()
    suspend fun <T> run(read: suspend () -> T, show: (T) -> Unit) = lock.withLock { show(read()) }
}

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
    val todayActivities: Int = 0,
    val todayLessons: Int = 0,
    val todayItems: Int = 0,
    val enrolled: Int = 0,
    /** Parts done of lessons that are not finished: (lesson id, number of parts) to part positions. */
    val openParts: Map<Pair<String, Int>, Set<Int>> = emptyMap(),
    // Track C
    val timeToday: Long = 0L,
    val goalPlan: GoalPlan = GoalPlan(),
    val sparks: Int = 0,
    val boosts: List<Boost> = emptyList(),
    /** Perfect first completions in a row (0..2). */
    val perfect: Int = 0,
    val bonusRunsToday: Int = 0,
    /** Levels whose bonus theme was bought. */
    val themes: Set<Int> = emptySet(),
    /** Accuracy of first lesson completions in this course, oldest first, and of passed level tests (see [JumpAdvice]). */
    val firsts: List<Int> = emptyList(),
    val testBests: Map<Int, Int> = emptyMap(),
) {
    companion object {
        fun of(repo: ProgressRepo, courseId: String?, today: LocalDate): ProgressSnapshot {
            val xp = repo.xpByDay()
            val streak = repo.streak()
            val total = xp.values.sum()
            val base = ProgressSnapshot(todayXp = xp[today] ?: 0, totalXp = total, streak = streak, xpByDay = xp,
                stats = repo.stats(streak, total), achievements = repo.achievements(),
                todayActivities = repo.activitiesOn(today), todayLessons = repo.lessonsOn(today), todayItems = repo.itemsOn(today), enrolled = repo.enrollments().size,
                timeToday = repo.timeOn(today), goalPlan = repo.goalPlan(), sparks = repo.sparks(), boosts = repo.boosts(),
                perfect = PerfectRun.count(repo.firstCompletions()), bonusRunsToday = repo.runsOn(today, "Bonus"))
            if (courseId == null) return base
            val cards = repo.srsCards(courseId)
            return base.copy(
                courseState = repo.courseState(courseId), mistakes = repo.mistakes(courseId),
                dueCount = Srs.dueQueue(cards, today).size, scenarios = repo.scenarios(courseId),
                cards = cards.associateBy { it.itemId }, lessonBest = repo.lessonBests(courseId), openParts = repo.openParts(courseId),
                themes = repo.themes(courseId), firsts = repo.firstCompletions(courseId), testBests = repo.testBests(courseId),
            )
        }
    }
}
