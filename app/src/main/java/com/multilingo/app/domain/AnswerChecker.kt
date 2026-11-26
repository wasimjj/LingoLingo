package com.multilingo.app.domain

import java.text.Normalizer
import java.util.Locale

data class Grade(
    val correct: Boolean,
    /** The best answer to show the learner (the first accepted answer, or the one closest to the input). */
    val correctAnswer: String,
    /** Optional extra feedback, e.g. about a typo or missing accent; the UI words it using [correctAnswer]. */
    val note: GradeNote? = null,
)

/** Feedback codes attached to a grade. The UI turns them into text in the interface language. */
enum class GradeNote { ACCENTS, TYPO, ALMOST, PAIRS, SKIPPED }

/**
 * Lenient answer comparison: case, punctuation and extra spaces are ignored; a missing accent or a
 * one-letter typo is accepted with a note.
 */
object AnswerChecker {

    private val punctuation = Regex("[.,!?¿¡;:\"“”«»()\\[\\]…]")
    private val whitespace = Regex("\\s+")

    fun normalize(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace('’', '\'').replace('‘', '\'')
            .replace(punctuation, " ")
            .replace(whitespace, " ")
            .trim()

    fun stripDiacritics(s: String): String =
        Normalizer.normalize(s.replace("ß", "ss").replace("œ", "oe").replace("æ", "ae"), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    fun check(input: String, accepted: List<String>): Grade {
        require(accepted.isNotEmpty()) { "accepted must not be empty" }
        val given = normalize(input)
        if (given.isEmpty()) return Grade(false, accepted.first())

        accepted.firstOrNull { normalize(it) == given }?.let { return Grade(true, it) }

        val givenPlain = stripDiacritics(given)
        accepted.firstOrNull { stripDiacritics(normalize(it)) == givenPlain }?.let {
            return Grade(true, it, note = GradeNote.ACCENTS)
        }

        var best: String? = null
        var bestDistance = Int.MAX_VALUE
        for (a in accepted) {
            val d = levenshtein(stripDiacritics(normalize(a)), givenPlain)
            if (d < bestDistance) { bestDistance = d; best = a }
        }
        val target = best!!
        val allowed = when {
            target.length >= 12 -> 2
            target.length >= 5 -> 1
            else -> 0
        }
        return if (bestDistance <= allowed) {
            Grade(true, target, note = GradeNote.TYPO)
        } else {
            Grade(false, accepted.first())
        }
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** Splits a sentence into word-bank tokens, dropping surrounding punctuation but keeping apostrophes. */
    fun tokenize(sentence: String): List<String> =
        sentence.split(whitespace)
            .map { it.trim { c -> c in ".,!?¿¡;:\"“”«»()…" } }
            .filter { it.isNotEmpty() }
}
