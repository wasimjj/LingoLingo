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
}
