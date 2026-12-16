package com.multilingo.app

import com.multilingo.app.audio.CharacterVoices
import com.multilingo.app.audio.VoiceSource
import com.multilingo.app.data.PackAdapter
import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.CastRoles
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** M4.3d: every cast member speaks with their own approved voice, whoever they play, and nobody speaks for anybody else. */
class CharacterVoicesTest {
    private val assets = File("src/main/assets/voices")
    private val voicesJson = File(assets, "voices.json").readText()
    private val voices = CharacterVoices.parse(voicesJson, File(assets, "fr.json").readText())
    private val roles = CastRoles.parse(File("src/main/assets/character-roles.json").readText())
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    /** Conversations of every stage pack: a conversation's level decides its pack. */
    private val scenarios = File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s[0-9]+[.]json")) }!!.sorted()
        .flatMap { PackParser.parse(it.readText()).scenarios.entries }.associate { it.key to it.value }
    private val approved = JSONObject(File("../tools/voice/voices.json").readText()).getJSONObject("voices")
    private fun clip(c: String?, t: String) = voices.source(c, t) as? VoiceSource.Clip
    private fun hash(b: ByteArray, kind: String) = MessageDigest.getInstance(kind).digest(b).joinToString("") { "%02x".format(it) }

    @Test fun theSixApprovedVoicesAndDavidIsOptionD() = assertEquals(
        mapOf("tina" to "tina.v1", "sarah" to "sarah.v1", "james" to "james.v1", "david" to "david.v2", "lucas" to "lucas.v1", "kami" to "kami.v1"),
        voices.all.mapValues { it.value.id })

    /** The reference recordings are the ones the owner approved, byte for byte. */
    @Test fun noApprovedReferenceWasChanged() {
        val sha = mapOf("tina" to "d05e9d5d42784e5c", "sarah" to "888f4daf5922d8e5", "james" to "9fa278c9b1f4d12a", "david" to "43639bc4759bcff3", "lucas" to "f6a06b48ca8bd903", "kami" to "6c1d47d6e55c4cb4")
        for ((c, want) in sha) approved.getJSONObject(c).let { v ->
            assertEquals(c, want, hash(File("../" + v.getString("reference")).readBytes(), "SHA-256").take(16))
            assertEquals(v.getString("id"), voices.all.getValue(c).id)
        }
    }

    @Test fun everyScriptedLineIsSpokenByItsCastMember() {
        var lines = 0
        var phone = 0
        for (sc in scenarios.values) for (t in sc.turns.values) for (text in listOf(t.say) + sc.retry) {
            val cast = roles.castFor(sc.id, t.by)
            assertTrue("${sc.id}/${t.by}", cast != null)
            val s = voices.source(cast, text)
            lines++
            if (s is VoiceSource.Clip) {
                assertEquals(approved.getJSONObject(cast!!).getString("id"), s.voiceId)
                // The file name is made from voice, language and text: a swapped file cannot go unnoticed.
                assertEquals("voices/fr/${hash("${s.voiceId}|fr|$text".toByteArray(), "SHA-1").take(12)}.ogg", s.asset)
                assertTrue(s.asset, File("src/main/assets/${s.asset}").length() > 1000)
            } else phone++
        }
        assertTrue("$phone of $lines lines without a recording", phone <= lines / 20)
    }

    @Test fun paulIsJamesInBothConversationsAndMarcIsDavid() {
        assertEquals("james", roles.castFor("fr.sc.restaurant-order", "waiter"))
        assertEquals("james", roles.castFor("fr.sc.restaurant-bill", "waiter"))
        assertEquals("david", roles.castFor("fr.sc.cafe-coffee", "waiter"))
        assertEquals("Marc, the waiter", scenarios.getValue("fr.sc.cafe-coffee").characters.single { it.id == "waiter" }.name)
    }

    @Test fun allSixSayTheSameDialogueWithSixDifferentRecordings() {
        assertTrue(voices.demo.isNotEmpty())
        val files = voices.all.keys.map { clip(it, voices.demo)!!.asset }
        assertEquals(6, files.map { hash(File("src/main/assets/$it").readBytes(), "SHA-1") }.toSet().size)
    }

    @Test fun theSameLineIsAlwaysTheSameRecording() {
        val again = CharacterVoices.parse(voicesJson, File(assets, "fr.json").readText())
        for (c in voices.all.keys) assertEquals(clip(c, voices.demo), again.source(c, voices.demo))
    }

    /** The AI tutor: the phone, even if the text happens to be recorded. */
    @Test fun theTutorKeepsThePhonesVoice() {
        assertNull(voices.tutor)
        for (t in scenarios.values.flatMap { s -> s.turns.values.map { it.say } } + pack.vocab.values.map { it.text } + voices.demo)
            assertEquals(VoiceSource.Device, voices.source(voices.tutor, t))
        val ui = File("src/main/java/com/multilingo/app/ui")
        val tutor = File(ui, "tutor/TutorScreen.kt").readText()
        assertTrue("speakTutor(" in tutor && "speakLine(" !in tutor && "speakNews(" !in tutor && "vm.say(" !in tutor && "vm.speak(" !in tutor)
        // Only conversations and the newsroom speak for people, and Settings to let them be heard.
        val users = ui.walkTopDown().filter { it.extension == "kt" && it.name != "AppViewModel.kt" && ("vm.speakLine(" in it.readText() || "vm.say(" in it.readText() || "vm.speakNews(" in it.readText()) }
            .map { it.name }.toSet()
        assertEquals(setOf("Scenarios.kt", "Newsroom.kt", "SettingsScreen.kt"), users)
    }

    private val course = PackAdapter.toCourse(listOf(pack))

    /** Everything a French lesson, the word page or a tile can say: recorded, in the voice of its one narrator. */
    @Test fun everythingLessonsSayIsNarrated() {
        val forms = pack.vocab.values.flatMap { listOfNotNull(it.text, it.feminine, it.plural) }
        val sentences = pack.sentences.values.map { it.text }
        val tiles = sentences.flatMap(AnswerChecker::tokenize)
        val all = (forms + sentences + tiles).toSet()
        val phone = all.filter { voices.narration(it) !is VoiceSource.Clip }
        assertTrue("${phone.size} of ${all.size} on the phone's voice: $phone", phone.size <= all.size / 50)
        for (t in all - phone.toSet()) {
            val c = voices.narration(t) as VoiceSource.Clip
            assertEquals(approved.getJSONObject(voices.narrator(t)!!).getString("id"), c.voiceId)
            assertTrue(t, File("src/main/assets/${c.asset}").length() > 800)
        }
    }

    /** What the generator really makes, for every lesson: everything it would speak is French and has a narrator. */
    @Test fun everyExerciseSpeaksWithANarrator() {
        val gen = ExerciseGenerator(course, kotlin.random.Random(5))
        val phone = sortedSetOf<String>()
        for (l in course.lessons) for (e in gen.forLesson(l)) {
            val said = when (e) {
                is Exercise.PictureSelect -> e.options.map { it.target }
                is Exercise.SelectTranslation -> if (e.fromTarget) listOf(e.prompt) else emptyList()
                is Exercise.MatchPairs -> e.pairs.map { it.first }
                is Exercise.WordBank -> if (e.buildTarget) e.bank else listOf(e.prompt)
                is Exercise.TypeAnswer -> listOf(e.prompt)
                is Exercise.ListenTap -> listOf(e.audioText)
                is Exercise.FillBlank -> listOf(e.fullSentence)
                is Exercise.Speak -> listOf(e.text)
                is Exercise.Crossword -> e.entries.map { it.taught }
                is Exercise.TrueFalse -> listOf(e.statement)
            }
            for (t in said) if (voices.narrator(t) == null) phone += t.lowercase()
        }
        // The recordings that no take was good enough for (docs/CHARACTER_VOICES.md). Anything else missing is a mistake.
        assertTrue("$phone", phone.all { it in setOf("ans", "cherche", "en", "y", "es", "les", "n'est", "ton", "août") })
    }

    @Test fun oneTextHasOneNarratorAndCapitalsDoNotMatter() {
        val n = JSONObject(File(assets, "fr.json").readText()).getJSONObject("narrators")
        val all = n.keys().asSequence().flatMap { c -> n.getJSONArray(c).let { a -> List(a.length(), a::getString) } }.toList()
        assertEquals(all.size, all.toSet().size)
        assertEquals(setOf("sarah", "james", "tina", "david"), n.keys().asSequence().toSet())
        assertEquals(voices.narration("bonjour"), voices.narration("Bonjour"))
    }

    /** Spanish and German have no recordings: their lessons keep the phone's voice, and French words are never mixed in. */
    @Test fun otherLanguagesKeepThePhone() = CharacterVoices.parse(voicesJson, null).let {
        assertEquals(VoiceSource.Device, it.narration("bonjour"))
        assertTrue(!it.narrates)
    }

    @Test fun theTutorsVoiceIsConfigurable() =
        assertEquals("kami", CharacterVoices.parse(voicesJson.replace("\"tutor\": \"device\"", "\"tutor\": \"kami\""), null).tutor)

    @Test fun withoutARecordingNobodySpeaksForSomeoneElse() {
        for (c in listOf("james", "nobody", null)) assertEquals(VoiceSource.Device, voices.source(c, "Une phrase sans enregistrement."))
        val other = CharacterVoices.parse(voicesJson, null) // a language without recordings
        assertEquals(6, other.all.size)
        assertEquals(VoiceSource.Device, other.source("james", voices.demo))
        assertEquals("", other.demo)
    }

    @Test fun damagedFilesOnlyCostTheRecordings() {
        assertTrue(CharacterVoices.parse("{broken", "{broken").all.isEmpty())
        assertEquals(VoiceSource.Device, CharacterVoices.parse(voicesJson, "{broken").source("tina", voices.demo))
        assertEquals(VoiceSource.Device, CharacterVoices().source("tina", voices.demo))
    }

    /** Every file belongs to a line and every line has its file; another language would be one more folder and json. */
    @Test fun noFileIsMissingOrLeftOver() {
        val c = JSONObject(File(assets, "fr.json").readText()).getJSONObject("clips")
        val named = c.keys().asSequence().flatMap { k -> c.getJSONObject(k).let { t -> t.keys().asSequence().map(t::getString) } }.toList()
        assertTrue(named.isNotEmpty())
        assertEquals(named.size, named.toSet().size)
        assertEquals(named.map { "$it.ogg" }.toSet(), File(assets, "fr").list()!!.toSet())
    }
}
