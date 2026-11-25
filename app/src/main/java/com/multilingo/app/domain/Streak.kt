package com.multilingo.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class StreakState(
    val current: Int = 0,
    val longest: Int = 0,
    val lastActive: LocalDate? = null,
    val freezes: Int = 0,
)

data class StreakUpdate(
    val state: StreakState,
    /** True when this activity increased the streak (first activity of the day). */
    val extended: Boolean,
    val freezesUsed: Int,
    val freezeEarned: Boolean,
)

/**
 * Streak rules (MultiLingo's own):
 * - Practicing on consecutive days grows the streak by one per day.
 * - Each missed day uses one streak freeze, if there are enough. Otherwise the streak restarts at 1.
 * - Every 7 days of streak earns a freeze. You can hold at most [MAX_FREEZES].
 */
object StreakCalculator {
    const val MAX_FREEZES = 2
    const val FREEZE_EVERY_DAYS = 7

    fun onActivity(state: StreakState, today: LocalDate): StreakUpdate {
        val last = state.lastActive
        if (last != null && !today.isAfter(last)) {
            return StreakUpdate(state, extended = false, freezesUsed = 0, freezeEarned = false)
        }
        var freezes = state.freezes
        var used = 0
        val newCurrent = if (last == null) {
            1
        } else {
            val missed = (ChronoUnit.DAYS.between(last, today) - 1).toInt()
            when {
                missed == 0 -> state.current + 1
                missed <= freezes -> { freezes -= missed; used = missed; state.current + 1 }
                else -> 1
            }
        }
        var earned = false
        if (newCurrent % FREEZE_EVERY_DAYS == 0 && freezes < MAX_FREEZES) {
            freezes++
            earned = true
        }
        return StreakUpdate(
            state = StreakState(newCurrent, maxOf(state.longest, newCurrent), today, freezes),
            extended = true,
            freezesUsed = used,
            freezeEarned = earned,
        )
    }

    /** The streak to display today; 0 if it is already broken beyond what freezes can cover. */
    fun displayed(state: StreakState, today: LocalDate): Int {
        val last = state.lastActive ?: return 0
        val missed = ChronoUnit.DAYS.between(last, today) - 1
        return if (missed <= state.freezes) state.current else 0
    }

    fun practicedToday(state: StreakState, today: LocalDate): Boolean = state.lastActive == today
}
