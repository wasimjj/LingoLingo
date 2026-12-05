package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.Record
import org.json.JSONObject
import com.multilingo.app.domain.SrsCard
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** "Words learned" never goes down: a wrong answer restarts a word's reviews but does not unlearn it. */
class WordsLearnedTest {
    private val day = LocalDate.of(2026, 12, 3)
    private val store = InMemoryRecordStore()
    private val repo = ProgressRepo(store, clock = { 5 }, today = { day })
    private fun save(id: String, reps: Int) = repo.saveSrs("fr", SrsCard(id, reps = reps, due = day))

    @Test fun aLearnedWordStaysLearnedAfterAWrongAnswer() {
        save("a", 1); save("b", 2); save("c", 3)
        assertEquals(2, repo.stats().wordsLearned)
        save("b", 0); save("c", 0) // both answered wrong: reviews start again
        assertEquals(2, repo.stats().wordsLearned)
        save("a", 2)
        assertEquals(3, repo.stats().wordsLearned)
    }

    @Test fun aWordLearnedBeforeThisFixStaysLearnedToo() {
        // Saved by an older version: reps 3, no "learned" field.
        store.put(Record("srs", "fr|old", JSONObject().put("reps", 3).put("due", day.toString()), false, 1, dirty = false))
        assertEquals(1, repo.stats().wordsLearned)
        save("old", 0)
        assertEquals(1, repo.stats().wordsLearned)
    }
}
