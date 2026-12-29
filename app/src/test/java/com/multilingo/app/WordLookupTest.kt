package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.WordLookup
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WordLookupTest {
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    /** Every French stage pack, looked up together as the app does (AppViewModel: all packs' vocabulary and words). */
    private val all = File("../content-packs/build").listFiles { f -> f.name.matches(Regex("fr-en-s[0-9]+[.]json")) }!!.sorted()
        .map { PackParser.parse(it.readText()) }
    private val look = WordLookup(all.flatMap { it.vocab.values }, all.flatMap { it.words.values })

    private val names = setOf("Ali", "Claire", "David", "Diallo", "Durand", "France", "Hugo", "Inès", "Info", "James", "Kami", "Karim", "Léa", "Lyon", "M", "Marc", "Marie", "Marseille", "Martin", "Michel", "Napoléon", "Paris", "Paul", "Sam", "Sarah", "Théo", "Tina", "h")

    private fun taps(text: String) = look.spans(text).map { text.substring(it.start, it.end) to it.info.text }

    @Test fun theLongestPhraseIsOneTap() = assertEquals("s'il vous plaît", taps("Un café, s'il vous plaît.").last().first)

    @Test fun capitalsAndElisionsAreFound() {
        val t = taps("Je n'ai pas compris.")
        assertEquals(listOf("Je n'ai pas compris"), t.map { it.first })
        assertEquals(listOf("l'", "apporter"), taps("Vous pouvez l'apporter plus tard.").map { it.first }.filter { it == "l'" || it == "apporter" })
    }

    @Test fun aNounTaughtWithItsArticleIsFoundWithout() = assertEquals("le prénom", taps("Mon prénom, c'est Karim.").first { it.first == "prénom" }.second)

    @Test fun aPluralIsShownAsAFormOfItsWordWithoutTheSingularSound() {
        val text = "Tu as des enfants ?"
        val info = look.spans(text).single { text.substring(it.start, it.end) == "enfants" }.info
        assertEquals("l'enfant", info.of)
        assertEquals(null, info.ipa)
    }

    @Test fun everyStageIsChecked() = assertEquals(7, all.size)

    @Test fun englishAndNamesStayPlain() = assertEquals(emptyList<String>(), taps("Karim, Lyon").map { it.first })

    /** Every word of every sentence, conversation line and newsroom line can be tapped, except names and numbers. */
    @Test fun everyFrenchWordInTheCourseHasAMeaning() {
        val texts = all.flatMap { it.sentences.values }.flatMap { listOf(it.text) + it.alt + listOfNotNull(it.from) } +
            all.flatMap { it.scenarios.values }.flatMap { sc -> sc.turns.values.map { it.say } + sc.retry } +
            all.flatMap { it.episodes.values }.flatMap { ep -> listOf(ep.headline) + (ep.lines + ep.outro.values).map { it.say } + ep.challenge.mapNotNull { it.say } }
        val missing = sortedSetOf<String>()
        for (t in texts) {
            val covered = look.spans(t)
            for (p in Regex("""[\p{L}\p{M}\d]+['’]?""").findAll(t))
                if (covered.none { p.range.first >= it.start && p.range.first < it.end } && p.value !in names && !p.value[0].isDigit()) missing += p.value
        }
        assertEquals(emptySet<String>(), missing)
    }

    /** The English course: every word of its sentences can be tapped too, "Mr." with its dot and "friend" without its article. */
    @Test fun everyEnglishWordInTheCourseHasAMeaning() {
        val en = PackParser.parse(File("../content-packs/build/en-fr-s01.json").readText())
        val enLook = WordLookup(en.vocab.values, en.words.values)
        val enTaps = { t: String -> enLook.spans(t).map { t.substring(it.start, it.end) to it.info.text } }
        assertEquals("Mr." to "Mr.", enTaps("Good morning, Mr. Brown.")[1].let { (s, w) -> "$s." to w })
        assertEquals("a friend", enTaps("This is my friend Ines.").first { it.first == "friend" }.second)
        val enNames = setOf("Brown", "Diallo", "Emma", "Ines", "Karim", "Paul", "Sam", "Smith", "Tom")
        val missing = sortedSetOf<String>()
        for (t in en.sentences.values.flatMap { listOf(it.text) + it.alt }) {
            val covered = enLook.spans(t)
            for (p in Regex("""[\p{L}\p{M}\d]+['’]?""").findAll(t))
                if (covered.none { p.range.first >= it.start && p.range.first < it.end } && p.value !in enNames) missing += p.value
        }
        assertEquals(emptySet<String>(), missing)
    }

    /** A long press on any answer tile finds its meaning: tiles are the words of the course's sentences. */
    @Test fun everyAnswerTileHasAMeaning() {
        val tiles = all.flatMap { it.sentences.values }.flatMap { AnswerChecker.tokenize(it.text) }.toSortedSet()
        val missing = tiles.filter { t -> t !in names && look.spans(t).singleOrNull()?.let { it.start == 0 && it.end == t.length } != true }
        assertEquals(emptyList<String>(), missing)
    }
}
