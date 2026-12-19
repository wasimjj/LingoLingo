package com.multilingo.app.domain

import kotlin.random.Random

/**
 * One word of a crossword. [letters] is how it is written in the grid: capitals without accents, as French crosswords are
 * written; [word] is the word as taught ("vingt", "gare"), shown after the answer. [article] is the article it is taught
 * with ("la"), shown next to the clue as a gender hint. Cells run right from ([row], [col]) when [across], else down.
 * [shown]: letters filled in from the start, because another word of the course fits the clue and the cells too.
 */
data class CrossEntry(
    val ref: com.multilingo.app.data.ItemRef,
    val word: String,
    val letters: String,
    val clue: String,
    val article: String?,
    val row: Int,
    val col: Int,
    val across: Boolean,
    val shown: Set<Int> = emptySet(),
) {
    fun cell(i: Int): Pair<Int, Int> = if (across) row to col + i else row + i to col
    val cells: List<Pair<Int, Int>> get() = letters.indices.map(::cell)
    /** The word with its article, as the course teaches and says it: "la gare", "l'enfant". */
    val taught: String get() = article?.let { if (it.endsWith("'")) it + word else "$it $word" } ?: word
}

object Crosswords {
    const val MAX_WORDS = 6
    /** Cells across and down: ten fit a small phone held upright. */
    const val MAX_SIZE = 10

    /**
     * Words per crossword by course level: two at the start, one more as levels get harder, never more than six.
     * Levels 1–5 exist today (2–4 words); the steps above them are for the levels still to come.
     */
    fun size(level: Int): Int = when {
        level <= 1 -> 2
        level <= 3 -> 3
        level <= 6 -> 4
        level <= 11 -> 5
        else -> MAX_WORDS
    }

    private val ARTICLES = setOf("le", "la", "les", "un", "une", "des")

    /** The single word a vocabulary item is written with in the grid, and its article; null when it is a phrase. */
    fun term(target: String): Pair<String, String?>? {
        val t = target.trim().split(' ').filter { it.isNotEmpty() }
        val (word, article) = when {
            t.size == 1 && (t[0].startsWith("l'") || t[0].startsWith("l’")) -> t[0].substring(2) to "l'"
            t.size == 1 -> t[0] to null
            t.size == 2 && t[0].lowercase() in ARTICLES -> t[1] to t[0].lowercase()
            else -> return null
        }
        return letters(word)?.let { word to article }
    }

    /** Capitals without accents, or null when the word has anything but letters or does not fit. */
    fun letters(word: String): String? =
        AnswerChecker.stripDiacritics(word).uppercase().takeIf { it.length in 2..MAX_SIZE && it.all { c -> c in 'A'..'Z' } }

    /** The places of [word] that tell it from each of [others]: "the lesson" is LECON or COURS, so the L is shown. */
    fun telling(word: String, others: List<String>): Set<Int> = others.filter { it.length == word.length && it != word }
        .fold(emptySet()) { at, o -> if (at.any { o[it] != word[it] }) at else at + word.indices.first { o[it] != word[it] } }

    /** Where each word goes: (row, col, across) in the order of [words], or null for a word left out. */
    data class Spot(val row: Int, val col: Int, val across: Boolean)

    /**
     * Places [count] of [words] (letters only) in one connected grid no bigger than [MAX_SIZE] each way. Words earlier in the
     * list are preferred. Returns the spot of each word placed (null for the others), or null when [count] would not fit.
     */
    fun layout(words: List<String>, count: Int, random: Random, attempts: Int = 40): List<Spot?>? {
        if (words.size < count || count < 2) return null
        var best: List<Spot?>? = null
        var bestArea = Int.MAX_VALUE
        repeat(attempts) { a ->
            // The first attempt keeps the given order; later ones try other first words and orders.
            val order = if (a == 0) words.indices.toList() else words.indices.shuffled(random).sortedBy { if (it < count) 0 else 1 }
            val g = Grid()
            val spots = arrayOfNulls<Spot>(words.size)
            for (i in order) {
                if (g.placed == count) break
                val w = words[i]
                val s = if (g.placed == 0) Spot(0, 0, true) else g.options(w).minByOrNull { g.area(w, it) * 100 + random.nextInt(100) } ?: continue
                g.put(w, s); spots[i] = s
            }
            if (g.placed == count && g.rows <= MAX_SIZE && g.cols <= MAX_SIZE && g.rows * g.cols < bestArea) {
                bestArea = g.rows * g.cols
                // Moved so the grid starts at row 0, column 0.
                best = spots.map { it?.let { s -> Spot(s.row - g.top, s.col - g.left, s.across) } }
            }
        }
        return best
    }

    private class Grid {
        val letter = HashMap<Pair<Int, Int>, Char>()
        val dirs = HashMap<Pair<Int, Int>, MutableSet<Boolean>>()
        var placed = 0
        var top = 0; var bottom = 0; var left = 0; var right = 0
        val rows get() = bottom - top + 1
        val cols get() = right - left + 1

        fun at(s: Spot, i: Int) = if (s.across) s.row to s.col + i else s.row + i to s.col

        fun put(w: String, s: Spot) {
            if (placed == 0) { top = s.row; bottom = s.row; left = s.col; right = s.col }
            w.indices.forEach { i ->
                val p = at(s, i)
                letter[p] = w[i]; dirs.getOrPut(p) { HashSet() } += s.across
                top = minOf(top, p.first); bottom = maxOf(bottom, p.first); left = minOf(left, p.second); right = maxOf(right, p.second)
            }
            placed++
        }

        fun area(w: String, s: Spot): Int {
            val end = at(s, w.length - 1)
            return (maxOf(bottom, end.first) - minOf(top, s.row) + 1) * (maxOf(right, end.second) - minOf(left, s.col) + 1)
        }

        /** Every spot where [w] crosses a placed word without touching any other cell. */
        fun options(w: String): List<Spot> = letter.entries.flatMap { (p, ch) ->
            w.indices.filter { w[it] == ch }.flatMap { i ->
                listOf(Spot(p.first, p.second - i, true), Spot(p.first - i, p.second, false))
            }
        }.distinct().filter { fits(w, it) }

        private fun fits(w: String, s: Spot): Boolean {
            val before = at(s, -1); val after = at(s, w.length)
            if (before in letter || after in letter) return false
            var crossings = 0
            for (i in w.indices) {
                val p = at(s, i)
                val here = letter[p]
                if (here != null) {
                    if (here != w[i] || s.across in dirs[p].orEmpty()) return false
                    crossings++
                } else {
                    // An empty cell may not sit beside a letter: that would spell a word nobody asked for.
                    val side = if (s.across) listOf(p.first - 1 to p.second, p.first + 1 to p.second) else listOf(p.first to p.second - 1, p.first to p.second + 1)
                    if (side.any { it in letter }) return false
                }
            }
            return crossings in 1 until w.length
        }
    }
}
