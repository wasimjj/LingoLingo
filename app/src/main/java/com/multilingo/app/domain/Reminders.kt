package com.multilingo.app.domain

import java.time.LocalDate
import java.time.LocalDateTime

/** One reminder in the evening of a day without a lesson, while there is a streak to keep. Once the streak is lost it stays quiet. */
object Reminders {
    const val START_HOUR = 17

    /** The streak to remind of now, or null. */
    fun due(streak: StreakState, now: LocalDateTime, last: LocalDate?): Int? {
        val today = now.toLocalDate()
        return StreakCalculator.displayed(streak, today)
            .takeIf { it > 0 && !StreakCalculator.practicedToday(streak, today) && last != today && now.hour in START_HOUR until Offers.END_HOUR }
    }
}
