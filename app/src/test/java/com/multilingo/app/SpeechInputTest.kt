package com.multilingo.app

import com.multilingo.app.audio.SpeechInput
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechInputTest {
    @Test fun localesMatchByLanguageAndCountry() {
        assertTrue(SpeechInput.same("fr-FR", "fr_fr"))
        assertTrue(SpeechInput.same("fr", "fr-FR"))
        assertFalse(SpeechInput.same("fr-CA", "fr-FR"))
        assertFalse(SpeechInput.same("en-US", "fr-FR"))
    }

    /** From the owner's phone test (2026-12-16): only a new piece after a pause counts, not a revision of the same one. */
    @Test fun newPieceAfterAPauseOnly() {
        assertTrue(SpeechInput.newPiece("connecter Jean voudrais une deuxième", "les"))
        assertTrue(SpeechInput.newPiece("j'en voudrais", " on"))
        assertFalse(SpeechInput.newPiece("V", "j'y vais"))
        assertFalse(SpeechInput.newPiece("d'ozen", "dou"))
        assertFalse(SpeechInput.newPiece("j'y vais le", "j'y vais le samedi"))
        assertFalse(SpeechInput.newPiece("Jean voudrais", "j'en voudrais une"))
    }
}
