package com.multilingo.app

import com.multilingo.app.data.Course
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.Word
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.LessonParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Two valid translations are never offered against each other. The oracle here reads the glosses itself, apart from the generator's code. */
class AnswerRivalsTest {
    private val packs = File("../content-packs/build").listFiles { f -> f.name.endsWith("-s01.json") }!!.map { PackParser.parse(it.readText()) }
    private val french = PackAdapter.toCourse(packs.filter { it.courseId == "fr" && it.explain == "en" })
    private fun norm(s: String) = AnswerChecker.normalize(s)

    private class Oracle(course: Course) {
        val means = HashMap<String, MutableSet<String>>()
        init { course.lessons.flatMap { it.words }.forEach { w -> means.getOrPut(AnswerChecker.normalize(w.target)) { HashSet() } += w.acceptedNative.map(AnswerChecker::normalize) } }
        /** Can the French [target] be translated by [native]? */
        fun valid(target: String, native: String) = AnswerChecker.normalize(native) in means[AnswerChecker.normalize(target)].orEmpty()
    }

    private fun everything(course: Course, seeds: IntRange, check: (Exercise) -> Unit) {
        val texts = CourseTexts(course)
        for (seed in seeds) for ((n, l) in course.lessons.withIndex()) {
            val gen = ExerciseGenerator(course, Random(seed * 1000 + n), texts)
            val parts = LessonParts.of(l, 1 + n / 20)
            parts.indices.forEach { i -> gen.forLesson(l, parts = parts, at = i).forEach(check) }
            gen.forItems(l.words.indices.map { ItemRef(l.id, ItemKind.WORD, it) }).forEach(check)
        }
    }

    @Test fun noSecondRightAnswer() = packs.groupBy { it.courseId to it.explain }.values.forEach { p ->
        val course = PackAdapter.toCourse(p)
        val o = Oracle(course)
        everything(course, 1..20) { ex ->
            when (ex) {
                is Exercise.PictureSelect -> assertEquals("$ex", listOf(ex.correctIndex), ex.options.indices.filter { o.valid(ex.options[it].target, ex.prompt) })
                is Exercise.SelectTranslation -> assertEquals("$ex", listOf(ex.correctIndex), ex.options.indices.filter {
                    if (ex.fromTarget) o.valid(ex.prompt, ex.options[it]) else o.valid(ex.options[it], ex.prompt)
                })
                is Exercise.MatchPairs -> {
                    assertTrue("$ex", ex.pairs.size >= 2)
                    ex.pairs.forEach { (t, _) -> assertEquals("$ex: $t", 1, ex.pairs.count { o.valid(t, it.second) }) }
                }
                is Exercise.FillBlank -> {
                    val right = o.means[norm(ex.options[ex.correctIndex])].orEmpty()
                    ex.options.filterIndexed { i, _ -> i != ex.correctIndex }.forEach { d -> assertTrue("$ex", o.means[norm(d)].orEmpty().none { it in right }) }
                }
                is Exercise.WordBank -> if (ex.buildTarget) {
                    val answer = AnswerChecker.tokenize(ex.accepted.first()).map(::norm)
                    ex.bank.map(::norm).filter { it !in answer }.forEach { d ->
                        assertTrue("$ex: $d", answer.none { a -> o.means[a].orEmpty().any { it in o.means[d].orEmpty() } })
                    }
                }
                else -> {}
            }
        }
    }

    @Test fun salutIsNeverOfferedForHelloOrBonjourForHi() {
        val words = french.lessons.flatMap { it.words }
        fun word(t: String): Word = words.first { it.target == t }
        val texts = CourseTexts(french)
        assertTrue(texts.rivals(word("bonjour"), word("salut")))
        assertTrue(texts.rivals(word("pardon"), word("excusez-moi")))
        assertTrue(texts.rivals(word("s'il te plaît"), word("s'il vous plaît")))
        assertFalse(texts.rivals(word("bonjour"), word("bonsoir")))
        assertTrue(texts.rivalTiles("Salut", "bonjour", native = false))
        assertTrue(texts.rivalTiles("Hi", "hello", native = true))
        assertFalse(texts.rivalTiles("madame", "bonjour", native = false))
    }

    /** The rule may leave fewer wrong answers than usual, never too few to ask. */
    @Test fun thereIsStillAChoice() = everything(french, 1..20) { ex ->
        when (ex) {
            is Exercise.PictureSelect -> assertEquals("$ex", 4, ex.options.size)
            is Exercise.SelectTranslation -> assertEquals("$ex", 4, ex.options.size)
            is Exercise.FillBlank -> assertEquals("$ex", 3, ex.options.size)
            else -> {}
        }
    }
}
