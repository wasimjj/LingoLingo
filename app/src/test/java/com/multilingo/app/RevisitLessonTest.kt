package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.LessonParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Listening, review and checkpoint lessons go over a whole unit: one question per sentence, so no sentence is drilled 6 to 8 times. */
class RevisitLessonTest {
    private val packs = listOf("fr-en-s01", "es-en-s01", "de-en-s01", "fr-en-s02").map { PackParser.parse(File("../content-packs/build/$it.json").readText()) }

    private fun sentenceQuestions(e: List<Exercise>) = e.filter { it !is Exercise.MatchPairs }.flatMap { it.items }
        .filter { it.kind == ItemKind.SENTENCE }.groupingBy { it.index }.eachCount()

    @Test fun revisitingLessonsAskOncePerSentenceAndTeachingLessonsTwice() {
        for (p in packs) {
            val course = PackAdapter.toCourse(listOf(p))
            val texts = CourseTexts(course)
            for (lv in p.levels) for (u in lv.units) {
                val meetings = HashMap<String, Int>()
                for (k in u.lessons) {
                    val l = course.lesson(k.id)!!
                    val per = sentenceQuestions(ExerciseGenerator(course, Random(3), texts).forLesson(l))
                    val want = if (LessonParts.teaches(k.kind)) 2 else 1
                    assertEquals(k.id, l.sentences.indices.associateWith { want }, per)
                    l.sentences.forEach { s -> meetings.merge(s.id ?: s.target, want, Int::plus) }
                }
                // A first-try run through the unit: the most any one sentence is asked. Was 8 (tools/content/repetition.py UNIT_LIMIT).
                assertTrue("${u.id}: ${meetings.maxByOrNull { it.value }}", (meetings.values.maxOrNull() ?: 0) <= 6)
            }
        }
    }
}
