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

    @Test fun curlyApostrophesMatch() = assertTrue(AnswerChecker.check("I’m a man", listOf("I'm a man")).correct)

    @Test fun tokenizeStripsPunctuationKeepsApostrophes() {
        assertEquals(listOf("Dónde", "está", "el", "parque"), AnswerChecker.tokenize("¿Dónde está el parque?"))
        assertEquals(listOf("Une", "pomme", "s'il", "vous", "plaît"), AnswerChecker.tokenize("Une pomme, s'il vous plaît"))
    }

    @Test fun germanSharpS() = assertTrue(AnswerChecker.check("Das Haus ist gross", listOf("Das Haus ist groß")).correct)
}
