package com.multilingo.app

import com.multilingo.app.data.CoursePack
import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.data.LanguageRegistry
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackFormatException
import com.multilingo.app.data.PackParser
import com.multilingo.app.data.ProfileCodec
import com.multilingo.app.data.UserProfile
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** WP1: one engine for any learning/explanation language pair. */
class MultilingualEngineTest {
    private val build = File("../content-packs/build")

    private fun realPack(id: String): CoursePack {
        val f = File(build, "$id.json")
        assertTrue("Missing $f: run `server/.venv/Scripts/python tools/content/compile.py` first", f.exists())
        return PackParser.parse(f.readText())
    }

    private fun fixture(name: String): CoursePack =
        PackParser.parse(javaClass.classLoader!!.getResource("packs/$name.json")!!.readText())

    @Test fun realFrenchForEnglishPackParsesWithFullDetail() {
        val p = realPack("fr-en-s01")
        assertEquals("fr", p.target)
        assertEquals("en", p.explain)
        assertTrue(p.complete)
        val bonjour = p.vocab.getValue("fr.v.bonjour")
        assertEquals("bɔ̃.ʒuʁ", bonjour.ipa)
        assertEquals(listOf("bon", "jour"), bonjour.syllables)
        assertEquals("bohn-ZHOOR", bonjour.respelling)
        assertEquals("hello", bonjour.gloss.first())
        assertTrue(bonjour.examples.all { it in p.sentences })
        val level = p.levels.first()
        assertTrue(level.units.flatMap { it.lessons }.any { it.kind == LessonKind.CHECKPOINT })
        // Checkpoints and listening lessons are resolved to concrete items by the compiler.
        level.units.flatMap { it.lessons }.forEach { assertTrue("${it.id} is empty", it.vocab.isNotEmpty() || it.sentences.isNotEmpty()) }
        assertTrue(level.test.vocab.size >= 30)
        assertNotNull(p.grammar["fr.g.tu-vous"]?.body)
    }

    @Test fun everyLessonOfTheRealPackIsPlayable() {
        val course = PackAdapter.toCourse(listOf(realPack("fr-en-s01")))
        assertEquals("fr-FR", course.locale)
        for (seed in 0 until 15) {
            val gen = ExerciseGenerator(course, Random(seed))
            for (lesson in course.lessons) {
                val exercises = gen.forLesson(lesson, GeneratorOptions(listening = seed % 2 == 0))
                assertTrue("${lesson.id} produced no exercises", exercises.isNotEmpty())
                exercises.forEach { ExerciseChecks.assertAcceptsOwnAnswer(lesson.id, it) }
            }
        }
    }

    @Test fun reversedPairUsesTheSameEngine() {
        // A French speaker learning English: answers in French, French articles are optional.
        val pack = fixture("en-fr-s01")
        val course = PackAdapter.toCourse(listOf(pack))
        assertEquals("en-US", course.locale)
        val cat = course.lessons.flatMap { it.words }.first { it.id == "en.v.the-cat" }
        assertEquals("fr", cat.nativeLang)
        assertTrue("le chat" in cat.acceptedNative && "chat" in cat.acceptedNative)
        assertTrue(AnswerChecker.check("chat", cat.acceptedNative).correct)
        for (seed in 0 until 15) {
            val gen = ExerciseGenerator(course, Random(seed))
            course.lessons.forEach { lesson ->
                gen.forLesson(lesson, GeneratorOptions()).forEach { ExerciseChecks.assertAcceptsOwnAnswer(lesson.id, it) }
            }
        }
    }

    @Test fun englishArticlesAreNotAppliedToOtherLanguages() {
        val pack = realPack("fr-en-s01")
        val friend = PackAdapter.toCourse(listOf(pack)).lessons.flatMap { it.words }.first { it.id == "fr.v.un-ami" }
        assertTrue("friend" in friend.acceptedNative) // "a friend" -> "friend" with English rules
        val fr = fixture("en-fr-s01")
        val hello = PackAdapter.toCourse(listOf(fr)).lessons.flatMap { it.words }.first { it.id == "en.v.hello" }
        assertFalse(hello.acceptedNative.any { it == "jour" }) // nothing stripped from "bonjour"
    }

    @Test fun languageRolesAreIndependentAndPersist() {
        val prefs = LanguagePrefs(native = "ur", ui = "en", translation = "en", pronunciation = "ur")
        val decoded = ProfileCodec.decode(ProfileCodec.encode(UserProfile(languages = prefs)))
        assertEquals(prefs, decoded.languages)
        assertEquals("en", decoded.languages.translationLang)
        assertEquals("ur", decoded.languages.pronunciationLang)
        // Old (M1) saved profiles have no "langs": defaults apply.
        assertEquals(LanguagePrefs(), ProfileCodec.decode("""{"v":1,"onboarded":true,"totalXp":5}""").languages)
    }

    @Test fun explanationLanguageFallsBackSensibly() {
        val urduSpeaker = LanguagePrefs(native = "ur", ui = "en")
        // French course: Urdu not available yet -> interface language English.
        assertEquals("en", urduSpeaker.explainLangFor(listOf("en"), target = "fr"))
        assertEquals("ur", urduSpeaker.explainLangFor(listOf("en", "ur"), target = "fr"))
        // A French speaker learning English never gets explanations in English.
        val frenchSpeaker = LanguagePrefs(native = "fr", ui = "fr")
        assertEquals("fr", frenchSpeaker.explainLangFor(listOf("fr", "en"), target = "en"))
        // A German speaker with a Spanish interface: neither has French explanations, so English, not the first listed.
        assertEquals("en", LanguagePrefs(native = "de", ui = "es").explainLangFor(listOf("ar", "en", "fa", "ur"), target = "fr"))
    }

    @Test fun registryComesFromTheCompiledIndex() {
        val index = JSONObject(File(build, "index.json").readText())
        val reg = LanguageRegistry.parse(index.getJSONArray("languages"))
        assertTrue(reg.contains("fr") && reg.contains("ur") && reg.contains("ja"))
        assertTrue(reg["ur"]!!.rtl)
        assertEquals("fr-FR", reg["fr"]!!.ttsLocale)
    }

    @Test fun oldFormatsAreRejectedClearly() {
        assertTrue(runCatching { PackParser.parse("""{"format":2,"packs":[]}""") }.exceptionOrNull() is PackFormatException)
    }
}
