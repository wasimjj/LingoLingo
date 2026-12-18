package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.Word
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.LessonParts
import org.junit.Assert.assertEquals
import org.junit.Test
import java.security.MessageDigest
import kotlin.random.Random

/**
 * M4.0: exercise generation was made faster. These fingerprints were recorded from the code BEFORE that change, over frozen
 * packs, so every exercise, option and order must still be exactly what it was for the same seed.
 *
 * M4.4: two words with a common meaning are no longer offered together. The fingerprints are taken with that one rule switched
 * off, so they prove that nothing else changed. [AnswerRivalsTest] checks the rule.
 *
 * M5: listening, review and checkpoint lessons ask one question per sentence instead of two (RevisitLessonTest). The fingerprints
 * cover the lessons that teach and practice from items only, recorded before that change: those stay exactly as they were.
 */
class GeneratorGoldenTest {
    // An exercise as recorded before "Say it another way": a tile exercise without a rewrite prints as it did then.
    private fun golden(e: Exercise) = e.toString().replace(", rewrite=null)", ")")

    private fun fingerprint(pack: String): String {
        val course = PackAdapter.toCourse(listOf(PackParser.parse(javaClass.classLoader!!.getResource("packs/$pack.json")!!.readText())))
        val noRule = object : CourseTexts(course) {
            override fun rivals(a: Word, b: Word) = false
            override fun rivalTiles(a: String, b: String, native: Boolean) = false
        }
        val md = MessageDigest.getInstance("SHA-256")
        for (seed in 1..4) for (lesson in course.lessons.filter { LessonParts.teaches(it.kind) }) for (listening in listOf(true, false)) {
            val o = GeneratorOptions(listening = listening, crosswords = false)
            val gen = ExerciseGenerator(course, Random(seed), noRule)
            gen.forLesson(lesson, o).forEach { md.update(golden(it).toByteArray()) }
            val refs = lesson.words.indices.map { ItemRef(lesson.id, ItemKind.WORD, it) } + lesson.sentences.indices.map { ItemRef(lesson.id, ItemKind.SENTENCE, it) }
            gen.forItems(refs, o.copy(maxReviewItems = 20)).forEach { md.update(golden(it).toByteArray()) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(32)
    }

    @Test fun french() = assertEquals("08482508d8f7bfa806650e473f3a4ee2", fingerprint("legacy-fr-en-s01"))
    @Test fun german() = assertEquals("d877475522377261301d8825a0893a4c", fingerprint("legacy-de-en-s01"))
    @Test fun spanish() = assertEquals("5378a0ec1921120643c6e5d31b90a9ca", fingerprint("legacy-es-en-s01"))
}
