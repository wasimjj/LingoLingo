package com.multilingo.app.audio

/** What the phone can do for speech in one language. */
enum class SpeechSupport {
    /** Recognized on the phone, offline: nothing is uploaded. */
    READY,
    /** The phone's free offline model for this language is not installed, but can be downloaded. */
    DOWNLOAD,
    /** That model is being downloaded. */
    DOWNLOADING,
    /** No on-device recognizer for this language: the phone's own speech dialog is the only way (Android before 13, or other phones). */
    DIALOG,
}

/** Why listening ended without words. None of these is a wrong answer. DICTATION_OFF is iPhone only. */
enum class SpeechProblem { NOTHING_HEARD, NOT_UNDERSTOOD, NO_LANGUAGE, MIC_BUSY, DICTATION_OFF, FAILED }

/** Rules about what recognizers send, the same on every phone. */
internal object SpeechRules {
    /**
     * The recognizer began a new piece after a pause instead of revising the last one. Measured on the DOOGEE N55 Pro:
     * "connecter Jean voudrais une deuxième" then "les", and the final result was only "les gens". A one-word piece is
     * still being revised ("V" then "j'y vais"), and a revision keeps its first word or grows.
     */
    fun newPiece(previous: String, next: String): Boolean {
        val a = previous.trim().split(Regex("\\s+")); val b = next.trim().split(Regex("\\s+"))
        return a.size >= 2 && b.size < a.size && !a[0].equals(b[0], ignoreCase = true)
    }

    /** Same language and, when both name one, same country: "fr-FR" is "fr-FR" or "fr", not "fr-CA". */
    fun same(a: String, b: String): Boolean {
        val x = a.lowercase().replace('_', '-').split('-'); val y = b.lowercase().replace('_', '-').split('-')
        return x[0] == y[0] && (x.size < 2 || y.size < 2 || x[1] == y[1])
    }
}
