package com.multilingo.app.audio

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.SystemClock
import android.util.Log
import com.multilingo.app.BuildConfig
import androidx.annotation.RequiresApi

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

/** Why listening ended without words. None of these is a wrong answer. */
enum class SpeechProblem { NOTHING_HEARD, NOT_UNDERSTOOD, NO_LANGUAGE, MIC_BUSY, FAILED }

/**
 * Speaking practice on the phone, without uploading anything: Android's on-device recognizer listens.
 * Callbacks arrive on the main thread.
 * One attempt at a time; [stop] ends listening early, [release] ends everything (call when the screen goes).
 */
class SpeechInput(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var recording = false
    @Volatile private var gone = false
    private var recognizer: SpeechRecognizer? = null

    private fun ask(locale: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    fun check(locale: String, done: (SpeechSupport) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return done(SpeechSupport.DIALOG)
        check33(locale, done)
    }

    @RequiresApi(33)
    private fun check33(locale: String, done: (SpeechSupport) -> Unit) {
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        r.checkRecognitionSupport(ask(locale), context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(s: RecognitionSupport) {
                r.destroy()
                done(when {
                    s.installedOnDeviceLanguages.any { same(it, locale) } -> SpeechSupport.READY
                    s.pendingOnDeviceLanguages.any { same(it, locale) } -> SpeechSupport.DOWNLOADING
                    s.supportedOnDeviceLanguages.any { same(it, locale) } -> SpeechSupport.DOWNLOAD
                    else -> SpeechSupport.DIALOG
                })
            }
            override fun onError(error: Int) { r.destroy(); done(SpeechSupport.DIALOG) }
        })
    }

    /** Asks the phone's speech service to download its free offline model; the phone asks the learner to confirm. */
    fun download(locale: String, done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT >= 34) {
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            r.triggerModelDownload(ask(locale), context.mainExecutor, object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) {}
                override fun onSuccess() { r.destroy(); done(true) }
                override fun onScheduled() { r.destroy(); done(true) }
                override fun onError(error: Int) { r.destroy(); done(false) }
            })
        } else if (Build.VERSION.SDK_INT >= 33) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply { triggerModelDownload(ask(locale)); destroy() }
            done(true)
        } else done(false)
    }

    /**
     * Listens until the learner stops speaking (or [stop], or 8 s). [level] is 0..1. [heard] gets the recognized text,
     * or a [SpeechProblem]. Android's on-device recognizer records the microphone itself. Measured on a DOOGEE N55 Pro:
     * it understood a quiet voice live, but nothing when handed the app's own recording (EXTRA_AUDIO_SOURCE), and the
     * phone silences it while the app records too, so the learner can't play their attempt back.
     */
    fun listen(locale: String, level: (Float) -> Unit, ready: () -> Unit = {}, heard: (String?, SpeechProblem?) -> Unit) {
        if (recording || Build.VERSION.SDK_INT < 33) return
        recording = true
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer?.destroy(); recognizer = it }
        var answered = false
        var partial: String? = null
        val t0 = SystemClock.elapsedRealtime()
        fun answer(text: String?, p: SpeechProblem?) {
            if (answered) return
            answered = true; recording = false; level(0f)
            r.destroy(); if (recognizer === r) recognizer = null
            if (!gone) heard(text, p)
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) {
                val t = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull { it.isNotBlank() } ?: partial
                answer(t, if (t == null) SpeechProblem.NOT_UNDERSTOOD else null)
            }
            override fun onError(error: Int) = if (partial != null) answer(partial, null) else answer(null, when (error) {
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechProblem.NOTHING_HEARD
                SpeechRecognizer.ERROR_NO_MATCH -> SpeechProblem.NOT_UNDERSTOOD
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> SpeechProblem.NO_LANGUAGE
                SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechProblem.MIC_BUSY
                else -> SpeechProblem.FAILED
            })
            // The microphone only hears from here: before this, the start of a phrase is lost.
            override fun onReadyForSpeech(p: Bundle?) {
                if (BuildConfig.DEBUG) Log.i("Speech", "ready after ${SystemClock.elapsedRealtime() - t0} ms")
                if (!answered) ready()
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) { if (!answered) level(((v + 2f) / 12f).coerceIn(0f, 1f)) } // roughly -2..10 dB
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull { it.isNotBlank() }?.let { partial = it }
            }
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        r.startListening(ask(locale).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        main.postDelayed({ if (!answered) r.stopListening() }, MAX_MS.toLong())
    }

    /** Ends listening early; what was said so far is still recognized. */
    fun stop() { if (recording) recognizer?.stopListening() }

    fun release() {
        gone = true; recording = false
        recognizer?.destroy(); recognizer = null
    }

    companion object {
        private const val MAX_MS = 8000

        /** Same language and, when both name one, same country: "fr-FR" is "fr-FR" or "fr", not "fr-CA". */
        fun same(a: String, b: String): Boolean {
            val x = a.lowercase().replace('_', '-').split('-'); val y = b.lowercase().replace('_', '-').split('-')
            return x[0] == y[0] && (x.size < 2 || y.size < 2 || x[1] == y[1])
        }
    }
}
