package com.multilingo.app

import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.data.ProfileCodec
import com.multilingo.app.data.UserProfile
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.GradeNote
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.i18n.AppLocale
import com.multilingo.app.ui.me.achievementTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** WP9a: interface-language rules, domain codes and the string resources themselves. */
class LocalizationTest {

    // --- interface language -------------------------------------------------------------------------

    @Test fun englishIsTheDefaultAndUntranslatedChoicesFallBackToIt() {
        assertEquals("en", AppLocale.effective("en"))
        assertEquals("en", AppLocale.effective("en-GB"))
        // Urdu interface strings are a draft offered by test builds only (unit tests run the debug variant).
        assertEquals("ur", AppLocale.effective("ur"))
        assertEquals("ar", AppLocale.effective("ar"))
        assertEquals("fa", AppLocale.effective("fa"))
        assertEquals("fr", AppLocale.effective("fr-CA"))
        assertEquals("de", AppLocale.effective("de"))
        assertEquals("es", AppLocale.effective("es"))
        assertEquals("en", AppLocale.effective("xx"))
    }

    @Test fun debugBuildsOfferPseudoLocalesForTesting() {
        // Unit tests run against the debug variant.
        assertEquals(listOf("en-XA", "ar-XB"), AppLocale.pseudo)
        assertEquals("en-XA", AppLocale.effective("en-XA"))
        assertEquals("ar-XB", AppLocale.effective("ar-xb"))
    }

    @Test fun interfaceLanguageIsIndependentOfTheOtherRoles() {
        val before = LanguagePrefs(native = "ur", ui = "en", translation = "en", pronunciation = "ur")
        val after = before.copy(ui = "en-XA")
        assertEquals(before.native, after.native)
        assertEquals(before.translationLang, after.translationLang)
        assertEquals(before.pronunciationLang, after.pronunciationLang)
        // The French course is explained in the same language before and after (English pack available).
        assertEquals(before.explainLangFor(listOf("en", "ur"), "fr"), after.explainLangFor(listOf("en", "ur"), "fr"))
    }

    @Test fun interfaceLanguageSurvivesARestart() {
        // The profile is the source of truth (synced as a pref); it round-trips through storage unchanged.
        val p = UserProfile(onboarded = true, activeCourseId = "fr", totalXp = 120, languages = LanguagePrefs(native = "ur", ui = "en-XA"))
        val restored = ProfileCodec.decode(ProfileCodec.encode(p))
        assertEquals("en-XA", restored.languages.ui)
        assertEquals("ur", restored.languages.native)
        assertEquals("fr", restored.activeCourseId)
        assertEquals(120, restored.totalXp)
    }

    // --- domain codes ---------------------------------------------------------------------------------

    @Test fun gradingReturnsCodesNotEnglish() {
        assertEquals(GradeNote.ACCENTS, AnswerChecker.check("cafe", listOf("café")).note)
        assertEquals(GradeNote.TYPO, AnswerChecker.check("bonjourr", listOf("bonjour")).note)
        val pairs = Exercise.MatchPairs(listOf("a" to "b"), emptyList(), listOf(0), listOf(0))
        assertEquals(GradeNote.PAIRS, Grader.grade(pairs, UserAnswer.MatchResult(setOf(com.multilingo.app.data.ItemRef("fr.l1", com.multilingo.app.data.ItemKind.WORD, 0)))).note)
    }

    @Test fun everyAchievementHasATitle() {
        val ids = Achievements.all.map { it.id }
        val titles = ids.map { achievementTitle(it) }
        assertEquals("duplicate titles", titles.size, titles.toSet().size)
    }

    // --- resources --------------------------------------------------------------------------------------

    private val values = File("src/main/res/values/strings.xml")

    private fun parse(): org.w3c.dom.Document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(values)

    private val placeholder = Regex("""%(\d+\$)?[sdf]""")

    @Test fun placeholdersAreNumberedSoTranslationsCanReorderThem() {
        val bad = mutableListOf<String>()
        val doc = parse()
        fun check(name: String, text: String) {
            val found = placeholder.findAll(text).toList()
            if (found.size > 1 && found.any { it.groupValues[1].isEmpty() }) bad += name
        }
        doc.getElementsByTagName("string").let { l -> for (i in 0 until l.length) (l.item(i) as Element).let { check(it.getAttribute("name"), it.textContent) } }
        doc.getElementsByTagName("item").let { l -> for (i in 0 until l.length) (l.item(i) as Element).let { check((it.parentNode as Element).getAttribute("name"), it.textContent) } }
        assertTrue("Unnumbered placeholders: $bad", bad.isEmpty())
    }

    @Test fun pluralFormsUseTheSamePlaceholders() {
        val doc = parse()
        val plurals = doc.getElementsByTagName("plurals")
        val bad = mutableListOf<String>()
        for (i in 0 until plurals.length) {
            val p = plurals.item(i) as Element
            val items = p.getElementsByTagName("item")
            val sets = (0 until items.length).map { j -> placeholder.findAll(items.item(j).textContent).map { it.value }.toSet() }
            if (sets.toSet().size > 1) bad += p.getAttribute("name")
            val quantities = (0 until items.length).map { j -> (items.item(j) as Element).getAttribute("quantity") }
            if ("other" !in quantities) bad += p.getAttribute("name") + " (no 'other')"
        }
        assertTrue("Plural problems: $bad", bad.isEmpty())
    }

    @Test fun everyStringResourceIsUsed() {
        val doc = parse()
        val code = File("src").walkTopDown().filter { it.isFile && it.extension == "kt" }.joinToString("\n") { it.readText() } +
            File("src/main").walkTopDown().filter { it.isFile && it.extension == "xml" && it != values }.joinToString("\n") { it.readText() }
        val unused = mutableListOf<String>()
        listOf("string" to "R.string.", "plurals" to "R.plurals.").forEach { (tag, prefix) ->
            val l = doc.getElementsByTagName(tag)
            for (i in 0 until l.length) {
                val name = (l.item(i) as Element).getAttribute("name")
                if ("$prefix$name" !in code && "@$tag/$name" !in code && "@string/$name" !in code) unused += name
            }
        }
        assertTrue("Unused resources: $unused", unused.isEmpty())
    }

    @Test fun resourcesHoldInterfaceTextOnly() {
        // Course content must not leak into interface strings (it lives in content packs per language).
        val text = values.readText()
        assertNotEquals(-1, text.indexOf("name=\"app_name\""))
        assertTrue("No course vocabulary in interface strings", "croissant" !in text && "boulangerie" !in text)
    }
}
