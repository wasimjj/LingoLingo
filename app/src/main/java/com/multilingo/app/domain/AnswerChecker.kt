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

    private val punctuation = Regex("[.,!?¿¡;:\"“”«»()\\[\\]…۔؟،؛]")
    private val whitespace = Regex("\\s+")
    private val arabicAlef = Regex("[أإآٱ]")

    fun normalize(s: String): String =
        s.lowercase(Locale.ROOT)
            .replace('’', '\'').replace('‘', '\'')
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('ه', 'ہ') // Arabic-keyboard letters typed for Urdu
            .replace(arabicAlef, "ا").replace('ة', 'ہ').replace("ـ", "") // Arabic: hamza on alef, ta marbuta and tatweel are often skipped
            .replace("\u200c", "") // Persian half-space (می‌شوم) is often typed as nothing or a space; a space is then one typo
            .replace(punctuation, " ")
            .replace(whitespace, " ")
            .trim()

    /**
     * English contractions and their full forms count as the same answer ("I'm Karim" = "I am Karim"). Only forms with one
     * meaning are listed: "I'd" (would / had) is left alone, and "'s" only after words where it means "is".
     * shortcut: English only; add a list per explanation language when one is added.
     */
    private val contractions = listOf(
        "i'm" to "i am", "you're" to "you are", "we're" to "we are", "they're" to "they are",
        "i've" to "i have", "you've" to "you have", "we've" to "we have", "they've" to "they have",
        "i'll" to "i will", "you'll" to "you will", "he'll" to "he will", "she'll" to "she will", "it'll" to "it will",
        "we'll" to "we will", "they'll" to "they will",
        "isn't" to "is not", "aren't" to "are not", "wasn't" to "was not", "weren't" to "were not",
        "don't" to "do not", "doesn't" to "does not", "didn't" to "did not", "haven't" to "have not", "hasn't" to "has not",
        "can't" to "cannot", "can not" to "cannot", "won't" to "will not", "wouldn't" to "would not", "shouldn't" to "should not",
        "couldn't" to "could not",
    ) + listOf("he", "she", "it", "that", "what", "where", "who", "there", "here", "how").map { "$it's" to "$it is" }
    private val contractionRegex = Regex("(?<![\\p{L}'])(" + contractions.joinToString("|") { Regex.escape(it.first) } + ")(?![\\p{L}'])")
    private val fullForm = contractions.toMap()

    /** [normalize], with English contractions written out, for comparing answers. */
    fun canonical(s: String): String = normalize(s).replace(contractionRegex) { fullForm.getValue(it.value) }.replace(optionalThat, " ")

    /** English "that" after another word is usually an optional conjunction: "I'm sure (that) it's true". At the start it is a subject and stays. */
    private val optionalThat = Regex("(?<=\\S) that (?=\\S)")

    // Numbers: a learner may write "4" for "four" or "quatre". Taught range, 0–69, in English and French.
    private val units = mapOf("zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
        "nine" to 9, "zéro" to 0, "un" to 1, "une" to 1, "deux" to 2, "trois" to 3, "quatre" to 4, "cinq" to 5, "sept" to 7, "huit" to 8, "neuf" to 9)
    private val teens = mapOf("ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14, "fifteen" to 15, "sixteen" to 16,
        "seventeen" to 17, "eighteen" to 18, "nineteen" to 19, "dix" to 10, "onze" to 11, "douze" to 12, "treize" to 13, "quatorze" to 14,
        "quinze" to 15, "seize" to 16)
    private val tens = mapOf("twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
        "vingt" to 20, "trente" to 30, "quarante" to 40, "cinquante" to 50, "soixante" to 60)
    /** On their own inside a sentence these are usually not numbers: "un café", "a new one", "neuf" = new. */
    private val ambiguous = setOf("one", "un", "une", "neuf")

    /** Number words written as digits: "vingt et un" → "21", "twenty-one" → "21", "dix-sept" → "17". Other words are left alone. */
    fun numbers(s: String): String {
        val w = s.split(' ').flatMap { t -> val parts = t.split('-'); if (parts.size > 1 && parts.all { isNumberWord(it) }) parts else listOf(t) }
        val out = ArrayList<String>()
        var i = 0
        while (i < w.size) {
            val t = w[i]
            val ten = tens[t] ?: if (t == "dix") 10 else null
            val next = w.getOrNull(i + 1)
            val and = next == "et" || next == "and"
            val unit = (if (and) w.getOrNull(i + 2) else next)?.let { units[it] }
            when {
                // vingt et un, twenty-one, dix-sept (10 takes only 7–9 in French)
                ten != null && unit != null && unit > 0 && (ten > 10 || unit >= 7) && (!and || unit == 1) && (t != "dix" || !and) ->
                    { out += (ten + unit).toString(); i += if (and) 3 else 2 }
                teens[t] != null -> { out += teens.getValue(t).toString(); i++ }
                tens[t] != null -> { out += tens.getValue(t).toString(); i++ }
                units[t] != null && (t !in ambiguous || w.size == 1) -> { out += units.getValue(t).toString(); i++ }
                else -> { out += t; i++ }
            }
        }
        return out.joinToString(" ")
    }
    private val digits = Regex("[0-9]+")
    private fun isNumberWord(t: String) = t in units || t in teens || t in tens || t == "et"

    fun stripDiacritics(s: String): String =
        Normalizer.normalize(s.replace("ß", "ss").replace("œ", "oe").replace("æ", "ae"), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")

    fun check(input: String, accepted: List<String>): Grade {
        require(accepted.isNotEmpty()) { "accepted must not be empty" }
        val words = canonical(input)
        if (words.isEmpty()) return Grade(false, accepted.first())
        // Exact and accent matches read numbers either way ("4" = "four"); typos below compare the words as written.
        val given = numbers(words)
        accepted.firstOrNull { numbers(canonical(it)) == given }?.let { return Grade(true, it) }

        accepted.firstOrNull { stripDiacritics(numbers(canonical(it))) == stripDiacritics(given) }?.let {
            return Grade(true, it, note = GradeNote.ACCENTS)
        }
        val givenPlain = stripDiacritics(words)

        var best: String? = null
        var bestDistance = Int.MAX_VALUE
        // A typo may never change a number: with digits in the answer, the numbers must match exactly and only the rest may differ.
        val givenDigits = digits.findAll(given).map { it.value }.toList()
        val givenNumPlain = stripDiacritics(given)
        for (a in accepted) {
            val d = if (givenDigits.isEmpty()) levenshtein(stripDiacritics(canonical(a)), givenPlain) else {
                val n = stripDiacritics(numbers(canonical(a)))
                if (digits.findAll(n).map { it.value }.toList() == givenDigits) levenshtein(n, givenNumPlain) else Int.MAX_VALUE
            }
            if (d < bestDistance) { bestDistance = d; best = a }
        }
        val target = best ?: return Grade(false, accepted.first()) // a different number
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
            .map { it.trim { c -> c in ".,!?¿¡;:\"“”«»()…۔؟،؛" } }
            .filter { it.isNotEmpty() }
}
