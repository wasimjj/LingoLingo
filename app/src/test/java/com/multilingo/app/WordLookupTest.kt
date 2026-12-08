package com.multilingo.app

import com.multilingo.app.data.PackParser
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.WordLookup
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WordLookupTest {
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())
    private val look = WordLookup(pack.vocab.values, pack.words.values)

    private val names = setOf("Ali", "Claire", "Diallo", "Hugo", "Inès", "Karim", "Léa", "Lyon", "Marseille", "Martin", "Paris", "Paul", "Sam", "Sarah", "h")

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

    @Test fun englishAndNamesStayPlain() = assertEquals(emptyList<String>(), taps("Karim, Lyon").map { it.first })

    /** Every word of every sentence and conversation line can be tapped, except names and numbers. */
    @Test fun everyFrenchWordInTheCourseHasAMeaning() {
        val texts = pack.sentences.values.flatMap { listOf(it.text) + it.alt } +
            pack.scenarios.values.flatMap { sc -> sc.turns.values.map { it.say } + sc.retry }
        val missing = sortedSetOf<String>()
        for (t in texts) {
            val covered = look.spans(t)
            for (p in Regex("""[\p{L}\p{M}\d]+['’]?""").findAll(t))
                if (covered.none { p.range.first >= it.start && p.range.first < it.end } && p.value !in names && !p.value[0].isDigit()) missing += p.value
        }
        assertEquals(emptySet<String>(), missing)
    }

    /** A long press on any answer tile finds its meaning: tiles are the words of the course's sentences. */
    @Test fun everyAnswerTileHasAMeaning() {
        val tiles = pack.sentences.values.flatMap { AnswerChecker.tokenize(it.text) }.toSortedSet()
        val missing = tiles.filter { t -> t !in names && look.spans(t).singleOrNull()?.let { it.start == 0 && it.end == t.length } != true }
        assertEquals(emptyList<String>(), missing)
    }
}
