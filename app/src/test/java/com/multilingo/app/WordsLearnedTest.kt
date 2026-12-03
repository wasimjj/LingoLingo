package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.SrsCard
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** "Words learned" never goes down: a wrong answer restarts a word's reviews but does not unlearn it. */
class WordsLearnedTest {
    private val day = LocalDate.of(2026, 12, 3)
    private val repo = ProgressRepo(InMemoryRecordStore(), clock = { 5 }, today = { day })
    private fun save(id: String, reps: Int) = repo.saveSrs("fr", SrsCard(id, reps = reps, due = day))

    @Test fun aLearnedWordStaysLearnedAfterAWrongAnswer() {
        save("a", 1); save("b", 2); save("c", 3)
        assertEquals(2, repo.stats().wordsLearned)
        save("b", 0); save("c", 0) // both answered wrong: reviews start again
        assertEquals(2, repo.stats().wordsLearned)
        save("a", 2)
        assertEquals(3, repo.stats().wordsLearned)
    }
}
