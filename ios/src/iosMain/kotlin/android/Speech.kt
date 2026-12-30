package android.speech

/** iOS has no speech window of its own, so nothing answers this; the screens then say that speech is not available. */
object RecognizerIntent {
    const val ACTION_RECOGNIZE_SPEECH = "speech"
    const val EXTRA_LANGUAGE_MODEL = "model"
    const val LANGUAGE_MODEL_FREE_FORM = "free"
    const val EXTRA_LANGUAGE = "language"
    const val EXTRA_PROMPT = "prompt"
    const val EXTRA_RESULTS = "results"
}
