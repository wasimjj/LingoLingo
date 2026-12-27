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

    @Test fun aPartialResultFillsTheWordsSaidSoFar() =
        assertEquals(listOf("un", "café"), missed("Je voudrais un café.", "je voudrais"))

    @Test fun aWordHeardAsSomethingElseDiffersFromOneNotHeard() {
        val st = SpeechFeedback.words("Je voudrais un café.", "je voudrais en").map { it.state }
        assertEquals(listOf(SpeechFeedback.State.HEARD, SpeechFeedback.State.HEARD, SpeechFeedback.State.DIFFERENT, SpeechFeedback.State.MISSING), st)
    }

    @Test fun aWordHeardDifferentlyIsTheOneItSoundsLike() {
        val st = SpeechFeedback.words("J'ai vingt ans.", "an").map { it.state }
        assertEquals(listOf(SpeechFeedback.State.MISSING, SpeechFeedback.State.MISSING, SpeechFeedback.State.DIFFERENT), st)
    }

    @Test fun aWordSaidRightOnceStaysSaidOnTheNextTry() {
        val m = SpeechFeedback.merged("Je voudrais un café.", listOf("je voudrais", "un café"))
        assertEquals(listOf(true, true, true, true), m.map { it.heard })
    }

    @Test fun aLaterTryNeverUnfillsAWordAndAWrongWordIsNotLocked() {
        val m = SpeechFeedback.merged("Je voudrais un café.", listOf("je voudrais on", "je"))
        assertEquals(listOf(true, true, false, false), m.map { it.heard })
    }

    @Test fun oneWordHeardOnAnyTryIsEnoughEvenIfTheLastTryWasSilent() {
        assertEquals(true, SpeechFeedback.anyHeard("C'est la série que je regarde.", listOf("la", "euh", "")))
        assertEquals(false, SpeechFeedback.anyHeard("C'est la série que je regarde.", listOf("bonjour", "", "")))
    }

    @Test fun nothingHeardMarksEverything() = assertEquals(listOf("Merci", "beaucoup"), missed("Merci beaucoup.", ""))

    @Test fun aWrongAttemptShowsTheSentenceAskedNotAVariant() {
        val ex = com.multilingo.app.domain.Exercise.Speak(com.multilingo.app.data.ItemRef("l", com.multilingo.app.data.ItemKind.SENTENCE, 0),
            "Où est la gare, s'il vous plaît ?", "Where is the station, please?", listOf("Où est la gare, s'il vous plaît ?", "Excusez-moi, où est la gare ?"))
        val g = com.multilingo.app.domain.Grader.grade(ex, com.multilingo.app.domain.UserAnswer.Text("où est la gare"))
        assertEquals(false, g.correct)
        assertEquals("Où est la gare, s'il vous plaît ?", g.correctAnswer)
    }

    @Test fun aWordStillBeingRecognisedIsNeverShownWrong() {
        val live = SpeechFeedback.live("Je m'appelle Léa.", emptyList(), "je m'appelle lé")
        assertEquals(listOf(SpeechFeedback.State.HEARD, SpeechFeedback.State.HEARD, SpeechFeedback.State.MISSING), live.map { it.state })
        assertEquals(SpeechFeedback.State.DIFFERENT, SpeechFeedback.words("Je m'appelle Léa.", "je m'appelle lé")[2].state)
    }

    @Test fun whileSpeakingEarlierTriesKeepTheirWords() {
        val live = SpeechFeedback.live("Je m'appelle Léa, et toi ?", listOf("je m'appelle léa"), "et")
        assertEquals(listOf(true, true, true, true, false), live.map { it.heard })
    }
}
