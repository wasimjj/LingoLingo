package com.multilingo.app.domain

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.Lesson
import com.multilingo.app.data.LessonKind

/** One sitting of a lesson: which of its words and sentences (by position) are asked. */
data class LessonPart(val index: Int, val words: List<Int>, val sentences: List<Int>) {
    fun items(lessonId: String): Set<ItemRef> =
        (words.map { ItemRef(lessonId, ItemKind.WORD, it) } + sentences.map { ItemRef(lessonId, ItemKind.SENTENCE, it) }).toSet()
}

/** A part as it was answered. The first answers of all parts together are the accuracy of the lesson. */
data class PartScore(val correct: Int, val total: Int, val millis: Long)

/**
 * Splits a lesson into parts. Worked out from the content alone, so a lesson always has the same parts. No question is dropped:
 * all parts together ask everything the lesson asks.
 */
object LessonParts {
    /** New words and sentences in one part: 6 in level 1, one more per level, 15 at most. */
    fun items(level: Int) = (5 + level).coerceAtMost(15)

    /** Questions in one part, so long repetition lessons are split too. */
    fun steps(level: Int) = (12 + level).coerceAtMost(18)

    /** Lessons that introduce content; the others repeat it. */
    fun teaches(kind: LessonKind) = kind == LessonKind.LEARN || kind == LessonKind.PRACTICE || kind == LessonKind.SPEAKING

    fun of(lesson: Lesson, level: Int): List<LessonPart> {
        val order = order(lesson)
        var n = 1
        while (true) {
            val parts = cut(order, n)
            val fits = parts.indices.all { i ->
                (!teaches(lesson.kind) || parts[i].words.size + parts[i].sentences.size <= items(level)) && count(lesson, parts, i) <= steps(level)
            }
            if (fits || n >= order.size) return parts
            n++
        }
    }

    /** How many questions a part asks (see ExerciseGenerator). */
    fun count(lesson: Lesson, parts: List<LessonPart>, i: Int): Int {
        val w = parts[i].words.size
        val s = parts[i].sentences.size
        if (lesson.kind == LessonKind.SPEAKING) return 2 * s + w
        return w + (if (matchWords(parts, i).isEmpty()) 0 else 1) + (if (teaches(lesson.kind)) 2 else 1) * s + minOf(2, w)
    }

    /** The only part of a lesson that may ask a crossword: the first with a matching exercise. One crossword per lesson at most. */
    fun crosswordPart(parts: List<LessonPart>): Int = parts.indices.firstOrNull { matchWords(parts, it).isNotEmpty() } ?: -1

    /** Words of the matching exercise: those of this part, filled up with the latest earlier ones. Empty if there are not three yet. */
    fun matchWords(parts: List<LessonPart>, i: Int): List<Int> {
        if (parts[i].words.isEmpty() && i < parts.lastIndex) return emptyList()
        return (parts[i].words + parts.take(i).flatMap { it.words }.reversed()).take(5).takeIf { it.size >= 3 }.orEmpty()
    }

    private fun cut(order: List<Pair<ItemKind, Int>>, n: Int): List<LessonPart> {
        var at = 0
        return List(n) { p ->
            val size = order.size / n + if (p < order.size % n) 1 else 0
            val chunk = order.subList(at, at + size)
            at += size
            LessonPart(p, chunk.filter { it.first == ItemKind.WORD }.map { it.second }, chunk.filter { it.first == ItemKind.SENTENCE }.map { it.second })
        }
    }

    /** The order of the lesson; each sentence follows the last of the lesson's words it uses. */
    private fun order(lesson: Lesson): List<Pair<ItemKind, Int>> {
        val key = lesson.words.map { w -> AnswerChecker.tokenize(AnswerChecker.normalize(w.target)).maxByOrNull { it.length }.orEmpty() }
        val after = lesson.sentences.map { s ->
            val t = AnswerChecker.tokenize(AnswerChecker.normalize(s.target)).toSet()
            key.indices.lastOrNull { key[it] in t } ?: -1
        }
        val out = ArrayList<Pair<ItemKind, Int>>()
        fun sentences(word: Int) = after.forEachIndexed { i, a -> if (a == word) out += ItemKind.SENTENCE to i }
        lesson.words.indices.forEach { w -> out += ItemKind.WORD to w; sentences(w) }
        sentences(-1)
        return out
    }
}
