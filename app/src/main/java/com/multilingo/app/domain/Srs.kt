package com.multilingo.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How well an item was recalled. Derived from performance, never asked from the learner. */
enum class Recall { AGAIN, HARD, GOOD, EASY }

/**
 * Memory state of one item (word or sentence) for one learner.
 * The foundation is an SM-2-style scheduler: an "ease" factor per item and an interval that grows
 * with each successful review. (An FSRS model can replace [Srs.review] later without changing callers.)
 */
data class SrsCard(
    val itemId: String,
    val intervalDays: Int = 0,
    val ease: Double = Srs.START_EASE,
    val reps: Int = 0,
    val lapses: Int = 0,
    val due: LocalDate,
    val lastReview: LocalDate? = null,
)

object Srs {
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    const val MAX_INTERVAL = 365

    fun newCard(itemId: String, today: LocalDate) = SrsCard(itemId, due = today)

    /** Maps a lesson outcome to a recall grade: wrong → AGAIN, right after a retry → HARD, first try → GOOD. */
    fun recallFor(correctFirstTry: Boolean, correctEventually: Boolean): Recall = when {
        correctFirstTry -> Recall.GOOD
        correctEventually -> Recall.HARD
        else -> Recall.AGAIN
    }

    fun review(card: SrsCard, recall: Recall, today: LocalDate): SrsCard {
        val ease = (card.ease + when (recall) {
            Recall.AGAIN -> -0.2
            Recall.HARD -> -0.15
            Recall.GOOD -> 0.0
            Recall.EASY -> 0.15
        }).coerceAtLeast(MIN_EASE)
        val interval = when (recall) {
            Recall.AGAIN -> 1
            Recall.HARD -> maxOf(1, (card.intervalDays * 1.2).toInt())
            Recall.GOOD -> when (card.reps) {
                0 -> 1
                1 -> 3
                else -> maxOf(card.intervalDays + 1, (card.intervalDays * ease).toInt())
            }
            Recall.EASY -> when (card.reps) {
                0 -> 3
                else -> maxOf(card.intervalDays + 2, (card.intervalDays * ease * 1.3).toInt())
            }
        }.coerceAtMost(MAX_INTERVAL)
        return card.copy(
            intervalDays = interval,
            ease = ease,
            reps = if (recall == Recall.AGAIN) 0 else card.reps + 1,
            lapses = card.lapses + if (recall == Recall.AGAIN && card.reps > 0) 1 else 0,
            due = today.plusDays(interval.toLong()),
            lastReview = today,
        )
    }

    /** Items due today or earlier, most overdue first, capped for a daily session. */
    fun dueQueue(cards: Collection<SrsCard>, today: LocalDate, limit: Int = 50): List<SrsCard> =
        cards.filter { !it.due.isAfter(today) }
            .sortedWith(compareByDescending<SrsCard> { ChronoUnit.DAYS.between(it.due, today) }.thenBy { it.ease })
            .take(limit)

    /** A word counts as "learned" once it survived at least one spaced review. */
    fun isLearned(card: SrsCard) = card.reps >= 2
}
