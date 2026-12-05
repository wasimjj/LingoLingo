package com.multilingo.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A boost offered by a notification. It starts only when claimed, within [Offers.WINDOW_MS]. */
data class Offer(val at: Long, val mult: Int, val minutes: Int, val claimed: Boolean = false)

/**
 * When the phone may offer a boost: at most twice a week, never on two days in a row, only between 09:00 and 21:00, never on a
 * day already practised, and not for two weeks after three offers in a row were ignored. The only random parts are the day and
 * whether it is 2× (three times in four) or 3×.
 */
object Offers {
    const val WINDOW_MS = 24L * 60 * 60 * 1000
    const val PER_WEEK = 2
    const val START_HOUR = 9
    const val END_HOUR = 21
    /** Chance that an allowed check sends an offer; checks run every few hours, so offers land on varied days. */
    const val CHANCE = 0.35
    private const val PAUSE_DAYS = 14L

    fun pending(sent: List<Offer>, now: Long): Offer? = sent.lastOrNull { !it.claimed && now < it.at + WINDOW_MS }

    fun pausedUntil(sent: List<Offer>): Long {
        val last = sent.takeLast(3)
        return if (last.size == 3 && last.none { it.claimed }) last.last().at + WINDOW_MS + PAUSE_DAYS * WINDOW_MS else 0L
    }

    /** The offer to send now, or null. [roll] is a random number in 0..1. */
    fun due(sent: List<Offer>, now: Long, zone: ZoneId, practisedToday: Boolean, roll: Double): Offer? {
        val t = Instant.ofEpochMilli(now).atZone(zone)
        val today = t.toLocalDate()
        fun day(o: Offer) = Instant.ofEpochMilli(o.at).atZone(zone).toLocalDate()
        return when {
            practisedToday || t.hour !in START_HOUR until END_HOUR -> null
            pending(sent, now) != null || now < pausedUntil(sent) -> null
            sent.any { day(it) == today || day(it) == today.minusDays(1) } -> null
            sent.count { ChronoUnit.DAYS.between(day(it), today) < 7 } >= PER_WEEK -> null
            roll >= CHANCE -> null
            roll < CHANCE / 4 -> Offer(now, 3, 30)
            else -> Offer(now, 2, 60)
        }
    }
}
