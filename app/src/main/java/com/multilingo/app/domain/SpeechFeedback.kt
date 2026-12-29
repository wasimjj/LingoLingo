package com.multilingo.app.domain

/**
 * Which words of the expected sentence the speech recognizer wrote down as said. Display only: grading stays in [Exercises].
 * It compares words as text (case, punctuation and accents ignored), so it can say "heard differently", never how a sound
 * was pronounced.
 */
object SpeechFeedback {
    /** HEARD: written down as expected. DIFFERENT: something else was written down in its place. MISSING: nothing there. */
    enum class State { HEARD, DIFFERENT, MISSING }

    data class Word(val text: String, val state: State) {
        val heard: Boolean get() = state == State.HEARD
    }

    fun words(expected: String, heard: String): List<Word> {
        val e = AnswerChecker.tokenize(expected)
        val h = AnswerChecker.tokenize(heard).map(::key)
        val k = e.map(::key)
        // Longest common subsequence: words in the same order count, an extra or missing word does not shift the rest.
        val dp = Array(k.size + 1) { IntArray(h.size + 1) }
        for (i in k.indices.reversed()) for (j in h.indices.reversed())
            dp[i][j] = if (k[i] == h[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val state = Array(k.size) { State.MISSING }
        var i = 0; var j = 0; var gapE = 0; var gapH = 0
        // Each word heard in a gap stands for the expected word of that gap it is most like ("an" for "ans").
        fun close() {
            val open = (gapE until i).toMutableList()
            for (x in gapH until j) open.maxByOrNull { like(k[it], h[x]) }?.let { state[it] = State.DIFFERENT; open.remove(it) }
        }
        while (i < k.size && j < h.size) when {
            k[i] == h[j] -> { close(); state[i] = State.HEARD; i++; j++; gapE = i; gapH = j }
            dp[i + 1][j] >= dp[i][j + 1] -> i++
            else -> j++
        }
        i = k.size; j = h.size; close()
        return e.mapIndexed { n, w -> Word(w, state[n]) }
    }

    /**
     * Several tries at one sentence: a word said right once stays said (the learner is not asked for it again); the others
     * keep how the last try heard them.
     */
    fun merged(expected: String, tries: List<String>): List<Word> {
        val all = tries.map { words(expected, it) }
        val last = all.lastOrNull() ?: return words(expected, "")
        return last.mapIndexed { n, w -> if (all.any { it[n].heard }) w.copy(state = State.HEARD) else w }
    }

    /** At least one word was heard over the tries: enough to pass after the last one (the owner's rule). */
    fun anyHeard(expected: String, tries: List<String>): Boolean = merged(expected, tries).any { it.heard }

    /**
     * While the learner is still speaking: the tries so far, plus the words of [partial] that are already right. A partial word
     * is never shown as wrong ("lé" on its way to "Léa"); only the finished result can mark a word heard differently.
     */
    fun live(expected: String, tries: List<String>, partial: String?): List<Word> {
        val base = merged(expected, tries)
        if (partial.isNullOrBlank()) return base
        val now = words(expected, partial)
        return base.mapIndexed { i, w -> if (now[i].heard) w.copy(state = State.HEARD) else w }
    }

    private fun like(a: String, b: String): Double = 1.0 - AnswerChecker.levenshtein(a, b).toDouble() / maxOf(a.length, b.length, 1)

    private fun key(w: String) = AnswerChecker.stripDiacritics(AnswerChecker.normalize(w))
}
