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
                exercises.forEach { ExerciseChecks.assertAcceptsOwnAnswer(lesson.id, it) }
                val refs = lesson.words.indices.map { ItemRef(lesson.id, ItemKind.WORD, it) } +
                    lesson.sentences.indices.map { ItemRef(lesson.id, ItemKind.SENTENCE, it) }
                val review = gen.forItems(refs)
                assertTrue(review.isNotEmpty())
                review.forEach { ExerciseChecks.assertAcceptsOwnAnswer(lesson.id, it) }
            }
        }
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
}
