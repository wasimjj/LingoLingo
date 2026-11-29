package com.multilingo.app.ui.vocab

import androidx.annotation.StringRes
import com.multilingo.app.R
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.SrsCard

/**
 * What a learner reads about a word. Display only: the stored card keeps its full review state, and the planned FSRS states
 * (New, Learning, Review, Strong, Mastered) will map onto labels here without changing any record.
 */
enum class MemoryLabel(@StringRes val text: Int) {
    LEARNING(R.string.memory_learning), LEARNED(R.string.memory_learned);

    companion object {
        /** Null: not practised yet, so there is nothing to say. */
        fun of(card: SrsCard?): MemoryLabel? = card?.let { if (Srs.isLearned(it)) LEARNED else LEARNING }
    }
}
