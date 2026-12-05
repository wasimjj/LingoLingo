package com.multilingo.app

import com.multilingo.app.domain.SpeechFeedback
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechFeedbackTest {
    private fun missed(expected: String, heard: String) = SpeechFeedback.words(expected, heard).filter { !it.heard }.map { it.text }

    @Test fun everyWordHeardIgnoringCaseAccentsAndPunctuation() =
        assertEquals(emptyList<String>(), missed("Où est la gare ?", "ou est la gare"))

    @Test fun aMissingFirstWordIsTheOnlyOneMarked() = assertEquals(listOf("Je"), missed("Je cherche la banque.", "cherche la banque"))

    @Test fun aWrongWordIsMarkedAndTheRestStayInPlace() = assertEquals(listOf("lundi"), missed("Aujourd'hui, on est lundi.", "aujourd'hui on est mardi"))

    @Test fun extraWordsDoNotShiftTheMatch() = assertEquals(emptyList<String>(), missed("Tournez à droite.", "euh tournez à droite merci"))

    @Test fun nothingHeardMarksEverything() = assertEquals(listOf("Merci", "beaucoup"), missed("Merci beaucoup.", ""))
}
