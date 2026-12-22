package com.multilingo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.annotation.RawRes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.util.Log
import com.multilingo.app.BuildConfig
import com.multilingo.app.R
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

/** MultiLingo's own short sounds (res/raw, made by tools/sfx/make.py). */
enum class Cue(@RawRes val res: Int) {
    CORRECT(R.raw.sfx_correct), WRONG(R.raw.sfx_wrong),
    /** A finished session, by how it went. */
    DONE(R.raw.sfx_done), GOOD(R.raw.sfx_good), PERFECT(R.raw.sfx_perfect),
    STREAK(R.raw.sfx_streak), LEVEL(R.raw.sfx_level),
    /** An XP boost: switched on, saved for later, raised to a higher multiplier, run out. */
    BOOST_ON(R.raw.sfx_boost_on), BOOST_SAVED(R.raw.sfx_boost_saved), BOOST_UP(R.raw.sfx_boost_up), BOOST_END(R.raw.sfx_boost_end);

    companion object {
        fun finished(accuracy: Int) = when { accuracy >= 100 -> PERFECT; accuracy >= 70 -> GOOD; else -> DONE }
    }
}

class SoundEffects(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    // Loading takes a moment; a cue asked for before then is simply not heard.
    private val ids = Cue.entries.associateWith { pool.load(context, it.res, 1) }

    fun play(cue: Cue) { runCatching { pool.play(ids.getValue(cue), 1f, 1f, 1, 0, 1f) } }

    fun release() = pool.release()
}
