package com.multilingo.app

import com.multilingo.app.domain.AnswerChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerCheckerTest {
    private val accepted = listOf("Thank you, goodbye", "Thanks, bye")

    @Test fun exactIgnoringCaseAndPunctuation() {
        val g = AnswerChecker.check("  thank YOU goodbye!! ", accepted)
        assertTrue(g.correct)
        assertNull(g.note)
    }

    @Test fun alternativeAccepted() = assertTrue(AnswerChecker.check("thanks bye", accepted).correct)

    @Test fun contractionsAndFullFormsAreEqual() {
        assertTrue(AnswerChecker.check("I am Karim.", listOf("I'm Karim.")).correct)
        assertTrue(AnswerChecker.check("I’m Karim", listOf("I am Karim.")).correct) // curly apostrophe
        assertTrue(AnswerChecker.check("I do not understand", listOf("I don't understand")).correct)
        assertTrue(AnswerChecker.check("It is Monday today.", listOf("It's Monday today.")).correct)
        assertTrue(AnswerChecker.check("You're my friend", listOf("You are my friend.")).correct)
        assertTrue(AnswerChecker.check("I can't", listOf("I cannot")).correct)
        assertNull(AnswerChecker.check("I am Karim", listOf("I'm Karim")).note) // the same answer, not a typo
    }

    @Test fun contractionsDoNotChangeMeaning() {
        // "I'd" may be "I would" or "I had": not expanded, so the other reading is not accepted by accident.
        assertFalse(AnswerChecker.check("I had like a coffee", listOf("I'd like a coffee")).correct)
        // A possessive 's stays: "Paul's" is not "Paul is".
        assertFalse(AnswerChecker.check("Paul is book", listOf("Paul's book")).correct)
        // French elisions are untouched.
        assertTrue(AnswerChecker.check("c'est", listOf("c'est")).correct)
        assertFalse(AnswerChecker.check("I am not Karim", listOf("I'm Karim")).correct)
    }

    @Test fun missingAccentAcceptedWithNote() {
        val g = AnswerChecker.check("Tu bebes agua", listOf("Tú bebes agua"))
        assertTrue(g.correct)
        assertNotNull(g.note)
    }

    @Test fun smallTypoAcceptedWithNote() {
        val g = AnswerChecker.check("Thank you, goodbey", accepted)
        assertTrue(g.correct)
        assertEquals(com.multilingo.app.domain.GradeNote.TYPO, g.note)
    }

    @Test fun shortWordsHaveNoTypoTolerance() = assertFalse(AnswerChecker.check("rad", listOf("red")).correct)

    @Test fun wrongAnswerReturnsFirstAccepted() {
        val g = AnswerChecker.check("good night", accepted)
        assertFalse(g.correct)
        assertEquals("Thank you, goodbye", g.correctAnswer)
    }

    @Test fun emptyIsWrong() = assertFalse(AnswerChecker.check("   ", accepted).correct)

    @Test fun conjunctionThatIsOptional() {
        assertTrue(AnswerChecker.check("It is obvious that the situation has changed", listOf("It's obvious the situation has changed.")).correct)
        assertTrue(AnswerChecker.check("I'm convinced we can succeed", listOf("I'm convinced that we can succeed.")).correct)
        assertFalse(AnswerChecker.check("proves I was right", listOf("That proves I was right.")).correct)
    }

    @Test fun curlyApostrophesMatch() = assertTrue(AnswerChecker.check("I’m a man", listOf("I'm a man")).correct)

    @Test fun tokenizeStripsPunctuationKeepsApostrophes() {
        assertEquals(listOf("Dónde", "está", "el", "parque"), AnswerChecker.tokenize("¿Dónde está el parque?"))
        assertEquals(listOf("Une", "pomme", "s'il", "vous", "plaît"), AnswerChecker.tokenize("Une pomme, s'il vous plaît"))
    }

    @Test fun germanSharpS() = assertTrue(AnswerChecker.check("Das Haus ist gross", listOf("Das Haus ist groß")).correct)

    // --- numbers: digits and words are the same answer, in English and French ---
    private fun ok(given: String, vararg expected: String) = assertTrue("$given ≠ ${expected.toList()}", AnswerChecker.check(given, expected.toList()).correct)
    private fun no(given: String, vararg expected: String) = assertFalse("$given = ${expected.toList()}", AnswerChecker.check(given, expected.toList()).correct)

    @Test fun digitsAndEnglishWordsAreEqual() {
        ok("4", "four"); ok("four", "4"); ok("5", "five"); ok("6", "six"); ok("10", "ten"); ok("21", "twenty-one"); ok("twenty one", "21")
        ok("1", "one"); ok("Six", "6"); ok("0", "zero"); ok("6", "six")
    }
    @Test fun digitsAndTaughtFrenchNumbersAreEqual() {
        ok("4", "quatre"); ok("quatre", "4"); ok("0", "zéro"); ok("9, 10", "Nine, ten!"); ok("6", "six"); ok("9", "neuf"); ok("1", "un"); ok("15", "quinze"); ok("20", "vingt"); ok("30", "trente")
        ok("21", "vingt et un"); ok("31", "trente-et-un"); ok("17", "dix-sept"); ok("22", "vingt-deux")
    }
    @Test fun numbersInsideSentences() {
        ok("I am 20 years old", "I am twenty years old"); ok("j'ai 20 ans", "J'ai vingt ans"); ok("2 coffees please", "two coffees, please")
        ok("I'm 8", "I am eight"); ok("I am 20 yeers old", "I am twenty years old") // a typo elsewhere is still a typo
    }
    @Test fun wrongNumbersStayWrong() {
        no("5", "four"); no("4", "five"); no("14", "four"); no("40", "four"); no("12", "twenty-one"); no("21", "twelve"); no("7", "dix-sept")
        no("8", "huit ans"); no("16", "six")
    }
    /** "un café" is "a coffee", not "1 coffee"; "neuf" in a sentence is usually "new". Alone they are numbers. */
    @Test fun articlesAndNeufInSentencesAreNotNumbers() {
        no("1 coffee", "a coffee"); no("a coffee", "one coffee"); no("un 9 livre", "un livre neuf")
        assertEquals("un café", AnswerChecker.numbers("un café")); assertEquals("un livre neuf", AnswerChecker.numbers("un livre neuf"))
    }
    @Test fun ordinaryWordsAndTyposAreUnchanged() {
        ok("sevn", "seven"); no("rad", "red"); no("for", "four")
        assertEquals("le chat noir", AnswerChecker.numbers("le chat noir"))
    }

    @Test fun urduPunctuationAndArabicKeyboardLetters() {
        ok("میں تھکا ہوا ہوں", "میں تھکا ہوا ہوں۔")
        ok("کیا آپ انگریزی بولتے ہیں", "کیا آپ انگریزی بولتے ہیں؟")
        ok("كيا آپ انگريزی بولتے ہيں؟", "کیا آپ انگریزی بولتے ہیں؟") // Arabic kaf and yeh
        no("میں تھکی ہوئی ہوں", "میں تھکا ہوا ہوں۔")
        assertEquals(listOf("جی", "ہاں", "شکریہ"), AnswerChecker.tokenize("جی ہاں، شکریہ۔"))
    }

    @Test fun arabicHamzaTaMarbutaAndTatweelAreLenient() {
        ok("انا متعب", "أنا متعب.")
        ok("هل تتكلم الانجليزية", "هل تتكلم الإنجليزية؟")
        ok("قهوه واحده من فضلك", "قهوة واحدة من فضلك.")
        ok("شكــرًا", "شكرًا")
        no("أنا سعيد", "أنا متعب.")
    }

    @Test fun persianHalfSpaceIsOptional() {
        ok("خسته میشوم", "خسته می\u200cشوم.")
        ok("خسته می شوم", "خسته می\u200cشوم.")
        no("خوشحالم", "خسته‌ام.")
    }
}
