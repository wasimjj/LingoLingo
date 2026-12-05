package com.multilingo.app.domain

import java.time.LocalDate

/**
 * Track C rules: daily goal in minutes, XP per lesson, perfect lessons, Sparks and boosts. Pure functions over saved
 * events, so every device that has the same records shows the same numbers. No real money anywhere.
 */

/** The daily goal in minutes. A change takes effect the next day; the very first choice applies at once. */
data class GoalPlan(val minutes: Int = 0, val next: Int = 0, val nextFrom: LocalDate? = null) {
    val chosen: Boolean get() = minutes > 0 || next > 0
    fun on(day: LocalDate): Int = if (next > 0 && nextFrom != null && !day.isBefore(nextFrom)) next else minutes
    /** What choosing [m] on [today] saves. */
    fun choose(m: Int, today: LocalDate): GoalPlan = when {
        minutes == 0 -> GoalPlan(m)
        else -> GoalPlan(on(today), if (m == on(today)) 0 else m, if (m == on(today)) null else today.plusDays(1))
    }

    companion object {
        val OPTIONS = listOf(5, 10, 15, 20, 30, 45)
        const val CUSTOM_MIN = 5
        const val CUSTOM_MAX = 60
        /** A pause longer than this between answers counts as this much. */
        const val MAX_GAP_MS = 60_000L
    }
}

/** Practice time and the goal for one day. */
data class TimeGoal(val target: Int, val millis: Long) {
    val minutes: Int get() = (millis / 60_000).toInt()
    val reached: Boolean get() = target > 0 && minutes >= target
    val fraction: Float get() = if (target <= 0) 0f else (minutes.toFloat() / target).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * 100).toInt()
}

object Xp {
    /** First completion of a lesson: 25 + 2 per new word (≤ 20) + 1 per exercise above 12 (≤ 10) + 2 per level above 1, + speaking / checkpoint. */
    fun lesson(newWords: Int, exercises: Int, level: Int, speaking: Boolean, checkpoint: Boolean): Int =
        25 + minOf(20, 2 * newWords) + minOf(10, (exercises - 12).coerceAtLeast(0)) + 2 * (level - 1).coerceAtLeast(0) +
            (if (speaking) 5 else 0) + (if (checkpoint) 10 else 0)

    const val LEVEL_TEST = 100
    const val REVIEW = 5
    const val BONUS_BASE = 10
    const val BONUS_MAX = 30
    fun bonus(correct: Int) = minOf(BONUS_MAX, BONUS_BASE + correct)
}

/** Perfect first completions in a row: every third gives a boost and Sparks, then the count starts again. */
object PerfectRun {
    const val LENGTH = 3
    /** Count shown after the last first completion (0..2), from first-completion accuracies in order. 3 is shown as done, then 0. */
    fun count(accuracies: List<Int>): Int = accuracies.fold(0) { n, a -> if (a == 100) (n + 1) % LENGTH else 0 }
    /** Whether the last first completion finished a run of three. */
    fun completes(accuracies: List<Int>): Boolean = accuracies.isNotEmpty() && accuracies.last() == 100 && count(accuracies) == 0
}

object Sparks {
    const val LESSON = 5
    const val PERFECT = 2
    const val UNIT = 15
    const val LEVEL_TEST = 50
    const val PERFECT_RUN = 10
    const val REVIEW = 1
    const val REVIEWS_PER_DAY = 3
    const val BONUS_RUNS_PER_DAY = 3
    fun bonus(correct: Int) = minOf(15, 5 + correct / 3)
    fun achievement(t: AchievementTier) = when (t) { AchievementTier.BRONZE -> 10; AchievementTier.SILVER -> 25; AchievementTier.GOLD -> 50 }
    val STREAKS = mapOf(7 to 20, 30 to 50, 100 to 100)
    /** Grows more slowly as the goal gets bigger; a custom goal pays like the largest listed goal not above it. */
    fun goal(minutes: Int): Int = listOf(5 to 5, 10 to 10, 15 to 15, 20 to 20, 30 to 25, 45 to 30).lastOrNull { it.first <= minutes }?.second ?: 0

    // Prices. Nothing here is sold for real money, and XP or boosts cannot be bought.
    val EXTRA_TIME = listOf(10, 20)
    const val EXTRA_RUN = 20
    const val FREEZE = 50
    const val THEME = 30
}

/** A boost as saved: only when it arrived (earned, or claimed) matters; where it stands is replayed from arrivals. */
data class Boost(val id: String, val mult: Int, val minutes: Int, val arrived: Long, val source: String)
data class RunningBoost(val boost: Boost, val endsAt: Long)
data class WaitingBoost(val boost: Boost, val leftMs: Long, val expiresAt: Long)
data class BoostState(val active: RunningBoost? = null, val waiting: List<WaitingBoost> = emptyList(), val dropped: Set<String> = emptySet()) {
    val multiplier: Int get() = active?.boost?.mult ?: 1
}

/**
 * One boost runs at a time and never above 3×. A stronger arrival runs now and pauses the current one (its time is kept);
 * an equal or weaker one waits. Up to [MAX_WAITING] wait, each for [KEEP_MS] after it arrived. Nothing adds time to a running boost.
 */
object Boosts {
    const val MAX_MULT = 3
    const val MAX_WAITING = 3
    const val KEEP_MS = 7L * 24 * 60 * 60 * 1000

    fun at(all: List<Boost>, now: Long): BoostState {
        var active: Boost? = null
        var activeStart = 0L
        var activeLeft = 0L
        val queue = ArrayList<Pair<Boost, Long>>() // boost, time left
        val dropped = HashSet<String>()

        fun next(t: Long) {
            queue.removeAll { (b, _) -> b.arrived + KEEP_MS <= t }
            val pick = queue.maxWithOrNull(compareBy<Pair<Boost, Long>> { it.first.mult }.thenByDescending { it.first.arrived }) ?: return
            queue.remove(pick)
            active = pick.first; activeStart = t; activeLeft = pick.second
        }
        fun advance(t: Long) {
            while (active != null && activeStart + activeLeft <= t) {
                val end = activeStart + activeLeft
                active = null
                next(end)
            }
        }
        for (b in all.filter { it.arrived <= now }.sortedWith(compareBy({ it.arrived }, { it.id }))) {
            val boost = b.copy(mult = b.mult.coerceIn(1, MAX_MULT))
            val ms = boost.minutes * 60_000L
            advance(boost.arrived)
            val cur = active
            when {
                cur == null -> { active = boost; activeStart = boost.arrived; activeLeft = ms }
                boost.mult > cur.mult -> {
                    queue += cur to (activeLeft - (boost.arrived - activeStart)) // paused: always kept, never wasted
                    active = boost; activeStart = boost.arrived; activeLeft = ms
                }
                queue.size < MAX_WAITING -> queue += boost to ms
                else -> dropped += boost.id
            }
        }
        advance(now)
        queue.removeAll { (b, _) -> b.arrived + KEEP_MS <= now }
        return BoostState(
            active?.let { RunningBoost(it, activeStart + activeLeft) },
            queue.sortedWith(compareByDescending<Pair<Boost, Long>> { it.first.mult }.thenBy { it.first.arrived })
                .map { (b, left) -> WaitingBoost(b, left, b.arrived + KEEP_MS) },
            dropped,
        )
    }

    /** "Now" that never goes back: turning the phone's clock back cannot make a boost last longer. */
    fun steadyNow(wall: Long, highestSeen: Long, server: Long? = null): Long = maxOf(wall, highestSeen, server ?: 0L)
}
