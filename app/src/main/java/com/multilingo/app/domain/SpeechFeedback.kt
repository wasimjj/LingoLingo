package com.multilingo.app.domain

/**
 * Which words of the expected sentence the speech recognizer wrote down as said. Display only: grading stays in [Exercises].
 * It compares words as text (case, punctuation and accents ignored), so it can say "heard differently", never how a sound
 * was pronounced.
 */
object SpeechFeedback {
    data class Word(val text: String, val heard: Boolean)

    fun words(expected: String, heard: String): List<Word> {
        val e = AnswerChecker.tokenize(expected)
        val h = AnswerChecker.tokenize(heard).map(::key)
        val k = e.map(::key)
        // Longest common subsequence: words in the same order count, an extra or missing word does not shift the rest.
        val dp = Array(k.size + 1) { IntArray(h.size + 1) }
        for (i in k.indices.reversed()) for (j in h.indices.reversed())
            dp[i][j] = if (k[i] == h[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        val matched = BooleanArray(k.size)
        var i = 0; var j = 0
        while (i < k.size && j < h.size) when {
            k[i] == h[j] -> { matched[i] = true; i++; j++ }
            dp[i + 1][j] >= dp[i][j + 1] -> i++
            else -> j++
        }
        return e.mapIndexed { n, w -> Word(w, matched[n]) }
    }

    private fun key(w: String) = AnswerChecker.stripDiacritics(AnswerChecker.normalize(w))
}
