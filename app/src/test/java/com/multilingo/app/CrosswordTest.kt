package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.CrossEntry
import com.multilingo.app.domain.Crosswords
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class CrosswordTest {
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    private val course = PackAdapter.toCourse(listOf(pack, PackParser.parse(File("../content-packs/build/fr-en-s02.json").readText()))) // every French stage
    private val texts = CourseTexts(course) // shared, as in the app: working it out for every lesson took minutes

    /** Every word crosses another, no two words touch except where they cross, and crossing letters agree. */
    private fun assertValid(entries: List<CrossEntry>) {
        val grid = HashMap<Pair<Int, Int>, Char>()
        val dirs = HashMap<Pair<Int, Int>, MutableSet<Boolean>>()
        for (e in entries) e.cells.forEachIndexed { i, p ->
            grid[p]?.let { assertEquals("letters agree at $p", it, e.letters[i]) }
            grid[p] = e.letters[i]; dirs.getOrPut(p) { HashSet() } += e.across
        }
        // Each run of letters in a row or column is exactly one word.
        val words = entries.map { it.cells.toSet() }
        for ((p, d) in dirs) for (across in listOf(true, false)) {
            val next = if (across) p.first to p.second + 1 else p.first + 1 to p.second
            if (next in grid) assertTrue("cells $p and $next touch without a word", words.any { p in it && next in it })
        }
        assertTrue(entries.all { e -> entries.any { o -> o !== e && o.cells.any { it in e.cells } } })
        assertTrue(grid.keys.maxOf { it.first } < Crosswords.MAX_SIZE && grid.keys.maxOf { it.second } < Crosswords.MAX_SIZE)
        assertTrue(grid.keys.minOf { it.first } == 0 && grid.keys.minOf { it.second } == 0)
    }

    @Test fun startsWithTwoWordsAndNeverGoesAboveSix() {
        assertEquals(2, Crosswords.size(1))
        assertEquals(listOf(2, 3, 3, 4, 4, 4, 5, 5, 5, 5, 5, 6), (1..12).map { Crosswords.size(it) })
        assertEquals(6, Crosswords.size(20))
    }

    @Test fun wordsAreWrittenWithoutAccentsAndArticlesAreKeptAsHints() {
        assertEquals("ETE" to null, Crosswords.term("été")?.let { Crosswords.letters(it.first) to it.second })
        assertEquals("gare" to "la", Crosswords.term("la gare"))
        assertEquals("enfant" to "l'", Crosswords.term("l'enfant"))
        assertNull(Crosswords.term("s'il vous plaît"))
        assertNull(Crosswords.term("à droite"))
    }

    @Test fun layoutCrossesEveryWord() {
        val spots = Crosswords.layout(listOf("VINGT", "TROIS", "SIX", "DIX"), 4, Random(1))
        assertNotNull(spots)
        assertEquals(4, spots!!.count { it != null })
    }

    /** "the lesson" is la leçon and le cours, five letters each: the letter that tells them apart is there from the start. */
    @Test fun aClueWithTwoAnswersShowsALetter() {
        assertEquals(setOf(0), Crosswords.telling("LECON", listOf("COURS", "LECON", "CLASSE")))
        assertEquals(setOf(2), Crosswords.telling("QUE", listOf("QUI")))
        assertEquals(setOf(0), Crosswords.telling("PARTIR", listOf("SORTIR", "VENDRE"))) // one letter is enough for both
        assertEquals(emptySet<Int>(), Crosswords.telling("GARE", emptyList()))
    }

    @Test fun wordsWithNoLetterInCommonDoNotFit() = assertNull(Crosswords.layout(listOf("ABC", "XYZ"), 2, Random(1)))

    /** Every checkpoint and review lesson of the course, every part, several seeds and levels: a valid crossword of the right size. */
    @Test fun everyRevisitLessonGetsAValidCrosswordOfWordsAlreadyMet() {
        var made = 0
        val lessons = course.lessons.filter { it.kind == LessonKind.CHECKPOINT || it.kind == LessonKind.REVIEW }
        for (lesson in lessons) for (level in 1..5) for (seed in 1..3) {
            val parts = LessonParts.of(lesson, level)
            for (at in parts.indices) {
                val ex = ExerciseGenerator(course, Random(seed), texts).forLesson(lesson, GeneratorOptions(level = level), parts, at)
                val cw = ex.filterIsInstance<Exercise.Crossword>()
                if (LessonParts.matchWords(parts, at).isEmpty() && parts.size > 1) continue
                cw.forEach { c ->
                    made++
                    assertEquals(Crosswords.size(level), c.entries.size)
                    assertValid(c.entries)
                    // Met already: this lesson or one before it.
                    val upTo = course.lessons.takeWhile { it.id != lesson.id }.map { it.id }.toSet() + lesson.id
                    assertTrue(c.entries.all { it.ref.lessonId in upTo })
                    assertEquals("one clue, one answer", c.entries.size, c.entries.map { it.clue.lowercase() }.distinct().size)
                }
            }
        }
        assertTrue("crosswords were made ($made)", made > lessons.size)
    }

    /** A lesson (a sublevel on Home) is all its parts together: never more than one crossword, and the other parts keep their pairs. */
    @Test fun noLessonAsksMoreThanOneCrossword() {
        var withOne = 0
        for (lesson in course.lessons) for (level in 1..8) for (seed in 1..3) {
            val parts = LessonParts.of(lesson, level)
            val all = parts.indices.map { ExerciseGenerator(course, Random(seed), texts).forLesson(lesson, GeneratorOptions(level = level), parts, it) }
            val n = all.sumOf { ex -> ex.count { it is Exercise.Crossword } }
            assertTrue("${lesson.id} level $level seed $seed: $n crosswords", n <= 1)
            if (n == 1) withOne++
            all.forEachIndexed { i, ex ->
                if (ex.none { it is Exercise.Crossword } && LessonParts.matchWords(parts, i).isNotEmpty()) assertTrue(ex.any { it is Exercise.MatchPairs })
            }
        }
        assertTrue("crosswords are still in the course ($withOne)", withOne > 0)
        // Reviews of mixed items: one at most too.
        for (seed in 1..20) assertTrue(ExerciseGenerator(course, Random(seed), texts).forItems(course.lessons.take(6).flatMap { l -> l.words.indices.map { ItemRef(l.id, ItemKind.WORD, it) } })
            .count { it is Exercise.Crossword } <= 1)
    }

    @Test fun eachWordIsGradedOnItsOwn() {
        val lesson = course.lessons.first { it.kind == LessonKind.CHECKPOINT }
        val cw = ExerciseGenerator(course, Random(2)).forLesson(lesson, GeneratorOptions(level = 3)).filterIsInstance<Exercise.Crossword>().first()
        assertTrue(Grader.grade(cw, UserAnswer.MatchResult(emptySet())).correct)
        val one: ItemRef = cw.entries[1].ref
        val g = Grader.grade(cw, UserAnswer.MatchResult(setOf(one)))
        assertFalse(g.correct)
        assertEquals(cw.entries[1].taught, g.correctAnswer)
    }

    @Test fun lessonsThatTeachKeepTheirPairs() {
        val lesson = course.lessons.first { it.kind == LessonKind.LEARN && it.words.size >= 3 }
        val ex = ExerciseGenerator(course, Random(1)).forLesson(lesson, GeneratorOptions(level = 3))
        assertTrue(ex.none { it is Exercise.Crossword })
    }
}
