package com.multilingo.app.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class SpeechStatus { INITIALIZING, READY, LANGUAGE_MISSING, UNAVAILABLE }

/**
 * On-device text-to-speech. No audio files ship with the app, so listening exercises depend on the
 * device's TTS voices. If a language is missing, [status] reports it and the UI offers a skip.
 */
class Speaker(context: Context) {
    var status by mutableStateOf(SpeechStatus.INITIALIZING)
        private set

    private var engineReady = false
    private var currentLocale: Locale? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { code ->
        engineReady = code == TextToSpeech.SUCCESS
        status = if (engineReady) SpeechStatus.READY else SpeechStatus.UNAVAILABLE
        currentLocale?.let { applyLocale(it) }
    }

    fun setLanguage(tag: String) {
        val locale = Locale.forLanguageTag(tag)
        currentLocale = locale
        if (engineReady) applyLocale(locale)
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
        if (!canSpeak) return
        tts.setSpeechRate(rate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    fun shutdown() {
        runCatching { tts.stop(); tts.shutdown() }
    }
}

/** Short tones made by the system tone generator, so no sound assets are needed. */
class SoundEffects {
    private val tone: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull()

    fun correct() = play(ToneGenerator.TONE_PROP_ACK, 120)
    fun wrong() = play(ToneGenerator.TONE_PROP_NACK, 200)
    fun complete() = play(ToneGenerator.TONE_CDMA_CONFIRM, 400)

    private fun play(type: Int, ms: Int) {
        runCatching { tone?.startTone(type, ms) }
    }

    fun release() {
        runCatching { tone?.release() }
    }
}
