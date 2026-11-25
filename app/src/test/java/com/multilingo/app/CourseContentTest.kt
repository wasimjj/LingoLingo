package com.multilingo.app

import com.multilingo.app.data.Course
import com.multilingo.app.data.CourseFormatException
import com.multilingo.app.data.CourseParser
import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.LessonStatus
import com.multilingo.app.data.lessonStatus
import com.multilingo.app.data.nextLesson
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Validates every bundled course, and checks that each generated exercise accepts its own correct answer. */
class CourseContentTest {
    private val dir = File("src/main/assets/courses")
    private val courses: List<Course> by lazy {
        CourseParser.parseIndex(File(dir, "index.json").readText()).map { CourseParser.parseCourse(File(dir, it).readText()) }
    }

    @Test fun allCoursesParse() {
        assertEquals(3, courses.size)
        courses.forEach { assertTrue(it.lessons.isNotEmpty()) }
    }

    @Test(expected = CourseFormatException::class)
    fun invalidCourseRejected() {
        CourseParser.parseCourse("""{"id":"x","title":"X","units":[]}""")
    }

    @Test fun generatedExercisesAcceptCorrectAnswers() {
        for (course in courses) for (seed in 0 until 25) {
            val gen = ExerciseGenerator(course, Random(seed))
            for (lesson in course.lessons) {
                val exercises = gen.forLesson(lesson, GeneratorOptions(listening = seed % 2 == 0))
                assertTrue("${lesson.id} produced too few exercises", exercises.size >= lesson.words.size + 3)
                exercises.forEach { assertAcceptsOwnAnswer(lesson.id, it) }
                val refs = lesson.words.indices.map { ItemRef(lesson.id, ItemKind.WORD, it) } +
                    lesson.sentences.indices.map { ItemRef(lesson.id, ItemKind.SENTENCE, it) }
                val review = gen.forItems(refs)
                assertTrue(review.isNotEmpty())
                review.forEach { assertAcceptsOwnAnswer(lesson.id, it) }
            }
        }
    }

    private fun assertAcceptsOwnAnswer(lessonId: String, ex: Exercise) {
        val answer: UserAnswer = when (ex) {
            is Exercise.PictureSelect -> { assertDistinct(ex.options.map { it.target }); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.SelectTranslation -> { assertDistinct(ex.options); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.FillBlank -> { assertDistinct(ex.options); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.TypeAnswer -> UserAnswer.Text(ex.accepted.first())
            is Exercise.WordBank -> { assertTokensAvailable(ex.bank, ex.accepted.first()); UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first())) }
            is Exercise.ListenTap -> { assertTokensAvailable(ex.bank, ex.accepted.first()); UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first())) }
            is Exercise.MatchPairs -> {
                assertDistinct(ex.pairs.map { it.first }); assertDistinct(ex.pairs.map { it.second })
                UserAnswer.MatchResult(emptySet())
            }
        }
        assertTrue("$lessonId: $ex should accept its answer", Grader.grade(ex, answer).correct)
    }

    @Test fun unlockOrder() {
        val c = courses.first { it.id == "es" }
        val empty = CourseProgress()
        assertEquals(LessonStatus.AVAILABLE, lessonStatus(c, empty, c.lessons[0].id))
        assertEquals(LessonStatus.LOCKED, lessonStatus(c, empty, c.lessons[1].id))
        val one = CourseProgress(mapOf(c.lessons[0].id to LessonRecord(1, 90)))
        assertEquals(LessonStatus.COMPLETED, lessonStatus(c, one, c.lessons[0].id))
        assertEquals(LessonStatus.AVAILABLE, lessonStatus(c, one, c.lessons[1].id))
        assertEquals(c.lessons[1], nextLesson(c, one))
        // "I know some basics" opens unit 2 and keeps unit 1 open.
        val skip = CourseProgress(startUnit = 1)
        assertEquals(LessonStatus.AVAILABLE, lessonStatus(c, skip, c.units[1].lessons[0].id))
        assertEquals(LessonStatus.AVAILABLE, lessonStatus(c, skip, c.units[0].lessons[2].id))
        assertEquals(LessonStatus.LOCKED, lessonStatus(c, skip, c.units[1].lessons[1].id))
        assertEquals(c.units[1].lessons[0], nextLesson(c, skip))
    }

    private fun assertDistinct(values: List<String>) {
        val norm = values.map { AnswerChecker.normalize(it) }
        assertEquals("Duplicate options in $values", norm.size, norm.toSet().size)
    }

    private fun assertTokensAvailable(bank: List<String>, answer: String) {
        val pool = bank.toMutableList()
        AnswerChecker.tokenize(answer).forEach { t -> assertTrue("Missing tile '$t' in $bank", pool.remove(t)) }
    }
}
