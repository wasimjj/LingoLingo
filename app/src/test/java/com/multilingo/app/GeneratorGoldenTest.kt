package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.Word
import com.multilingo.app.domain.CourseTexts
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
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
 */
class GeneratorGoldenTest {
    private fun fingerprint(pack: String): String {
        val course = PackAdapter.toCourse(listOf(PackParser.parse(javaClass.classLoader!!.getResource("packs/$pack.json")!!.readText())))
        val noRule = object : CourseTexts(course) {
            override fun rivals(a: Word, b: Word) = false
            override fun rivalTiles(a: String, b: String, native: Boolean) = false
        }
        val md = MessageDigest.getInstance("SHA-256")
        for (seed in 1..4) for (lesson in course.lessons) for (listening in listOf(true, false)) {
            val o = GeneratorOptions(listening = listening)
            val gen = ExerciseGenerator(course, Random(seed), noRule)
            gen.forLesson(lesson, o).forEach { md.update(it.toString().toByteArray()) }
            val refs = lesson.words.indices.map { ItemRef(lesson.id, ItemKind.WORD, it) } + lesson.sentences.indices.map { ItemRef(lesson.id, ItemKind.SENTENCE, it) }
            gen.forItems(refs, o.copy(maxReviewItems = 20)).forEach { md.update(it.toString().toByteArray()) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(32)
    }

    @Test fun french() = assertEquals("8eb2d44fb38b741a63f11c23697fcad7", fingerprint("legacy-fr-en-s01"))
    @Test fun german() = assertEquals("a54d2a2d89b2577cbe70af3e850cf32b", fingerprint("legacy-de-en-s01"))
    @Test fun spanish() = assertEquals("170bde16261770231163b4d2d3a8cd07", fingerprint("legacy-es-en-s01"))
}
