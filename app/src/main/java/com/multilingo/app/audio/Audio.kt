package com.multilingo.app.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log
import com.multilingo.app.BuildConfig
import java.util.Locale
import java.util.concurrent.Executors

enum class SpeechStatus { INITIALIZING, READY, LANGUAGE_MISSING, UNAVAILABLE }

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
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { code ->
        engineReady = code == TextToSpeech.SUCCESS
        status = if (engineReady) SpeechStatus.READY else SpeechStatus.UNAVAILABLE
        currentLocale?.let { l -> run { applyLocale(l) } }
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

/** Short tones made by the system tone generator, so no sound assets are needed. */
class SoundEffects {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tones") }
    private val tone: ToneGenerator? by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull() }

    fun correct() = play(ToneGenerator.TONE_PROP_ACK, 120)
    fun wrong() = play(ToneGenerator.TONE_PROP_NACK, 200)
    fun complete() = play(ToneGenerator.TONE_CDMA_CONFIRM, 400)

    private fun play(type: Int, ms: Int) {
        if (!worker.isShutdown) worker.execute { runCatching { tone?.startTone(type, ms) } }
    }

    fun release() {
        worker.execute { runCatching { tone?.release() } }
        worker.shutdown()
    }
}
