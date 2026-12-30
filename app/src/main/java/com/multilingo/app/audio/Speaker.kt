package com.multilingo.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log
import com.multilingo.app.BuildConfig
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The phone's own text-to-speech: lessons, words, AI replies, and every line without a recording (see CharacterVoices).
 * Listening exercises depend on the device's TTS voices. If a language is missing, [status] reports it and the UI offers a skip.
 */
class Speaker(context: Context) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "speaker") }
    private fun run(block: () -> Unit) { if (!worker.isShutdown) worker.execute { runCatching(block) } }

    var status by mutableStateOf(SpeechStatus.INITIALIZING)
        private set

    @Volatile private var engineReady = false
    @Volatile private var currentLocale: Locale? = null
    /** The phone's voice is saying something now (a call shows who is talking). */
    var speaking by mutableStateOf(false)
        private set

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { code ->
        engineReady = code == TextToSpeech.SUCCESS
        status = if (engineReady) SpeechStatus.READY else SpeechStatus.UNAVAILABLE
        currentLocale?.let { l -> run { applyLocale(l) } }
    }.apply {
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking = true }
            override fun onDone(id: String?) { speaking = false }
            override fun onStop(id: String?, interrupted: Boolean) { speaking = false }
            @Deprecated("Android's own") override fun onError(id: String?) { speaking = false }
        })
    }

    fun setLanguage(tag: String) {
        val locale = Locale.forLanguageTag(tag)
        currentLocale = locale
        if (engineReady) run { applyLocale(locale) }
    }

    private fun applyLocale(locale: Locale) {
        val r = runCatching { tts.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        status = when (r) {
            TextToSpeech.LANG_MISSING_DATA, TextToSpeech.LANG_NOT_SUPPORTED -> SpeechStatus.LANGUAGE_MISSING
            else -> SpeechStatus.READY
        }
    }

    val canSpeak: Boolean get() = status == SpeechStatus.READY

    fun speak(text: String, rate: Float = 1f) {
        if (BuildConfig.DEBUG) Log.i("Voice", "phone${if (canSpeak) "" else " (cannot speak)"}: $text")
        if (!canSpeak) return
        run {
            tts.setSpeechRate(rate)
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
        }
    }

    fun stop() = run { tts.stop() }

    fun shutdown() {
        run { tts.stop(); tts.shutdown() }
        worker.shutdown()
    }
}
