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
        // Wait longer before deciding the learner has finished: beginners pause between words. Measured on the DOOGEE N55 Pro
        // without this: about 0.9 s of silence ended a sentence at its comma. Recognizers may ignore it; SpeakView then listens on.
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MS)
        .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MS)

    fun check(locale: String, done: (SpeechSupport) -> Unit) {
        // QA: scripted speech needs no recognizer, so the speaking screen also works on an emulator.
        if (BuildConfig.DEBUG && java.io.File(context.filesDir, "qa_speech").exists()) return done(SpeechSupport.READY)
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
     * Listens until the learner stops speaking (or [stop], or 8 s). [level] is 0..1. [partialText]: the words so far, when the phone's
     * recognizer sends them while the learner speaks (some send only the final text). [heard] gets the recognized text,
     * or a [SpeechProblem]. Android's on-device recognizer records the microphone itself. Measured on a DOOGEE N55 Pro:
     * it understood a quiet voice live, but nothing when handed the app's own recording (EXTRA_AUDIO_SOURCE), and the
     * phone silences it while the app records too, so the learner can't play their attempt back.
     */
    fun listen(locale: String, level: (Float) -> Unit, ready: () -> Unit = {}, partialText: (String) -> Unit = {}, giveUpMs: Long = 0,
               heard: (String?, SpeechProblem?) -> Unit) {
        if (recording || Build.VERSION.SDK_INT < 33) return
        if (BuildConfig.DEBUG && scripted(level, ready, partialText, heard)) return
        recording = true
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer?.destroy(); recognizer = it }
        var answered = false
        var partial: String? = null
        var before = "" // pieces the recognizer finished earlier in this try: at a pause it starts afresh and its result drops them
        fun whole(t: String) = "$before $t".trim()
        var loud = false
        var began = false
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
                if (BuildConfig.DEBUG) Log.i("Speech", "final at ${SystemClock.elapsedRealtime() - t0} ms: $t")
                answer(t?.let(::whole), if (t == null) SpeechProblem.NOT_UNDERSTOOD else null)
            }
            override fun onError(error: Int) = also { if (BuildConfig.DEBUG) Log.i("Speech", "error $error at ${SystemClock.elapsedRealtime() - t0} ms, last partial: $partial") }.let { if (partial != null) answer(whole(partial!!), null) else answer(null, when (error) {
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechProblem.NOTHING_HEARD
                SpeechRecognizer.ERROR_NO_MATCH -> SpeechProblem.NOT_UNDERSTOOD
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> SpeechProblem.NO_LANGUAGE
                SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechProblem.MIC_BUSY
                else -> SpeechProblem.FAILED
            }) }
            // The microphone only hears from here: before this, the start of a phrase is lost.
            override fun onReadyForSpeech(p: Bundle?) {
                if (BuildConfig.DEBUG) Log.i("Speech", "ready after ${SystemClock.elapsedRealtime() - t0} ms")
                if (!answered) ready()
                // Listening on after a pause: if nothing more is said soon, the try ends with what was heard before.
                if (giveUpMs > 0) main.postDelayed({
                    if (!began && !answered) { if (BuildConfig.DEBUG) Log.i("Speech", "nothing more after ${SystemClock.elapsedRealtime() - t0} ms"); r.cancel(); answer(null, SpeechProblem.NOTHING_HEARD) }
                }, giveUpMs)
            }
            override fun onBeginningOfSpeech() { began = true; if (BuildConfig.DEBUG) Log.i("Speech", "speech began at ${SystemClock.elapsedRealtime() - t0} ms") }
            override fun onRmsChanged(v: Float) {
                if (!answered) level(((v + 2f) / 12f).coerceIn(0f, 1f)) // roughly -2..10 dB
                // QA: when the voice starts and stops, to see what a pause between words does to recognition.
                if (BuildConfig.DEBUG && (v > 4f) != loud) { loud = v > 4f; Log.i("Speech", "${if (loud) "voice" else "quiet"} at ${SystemClock.elapsedRealtime() - t0} ms") }
            }
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() { if (BuildConfig.DEBUG) Log.i("Speech", "speech ended at ${SystemClock.elapsedRealtime() - t0} ms") }
            override fun onPartialResults(b: Bundle?) {
                b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull { it.isNotBlank() }?.let {
                    if (BuildConfig.DEBUG) Log.i("Speech", "partial at ${SystemClock.elapsedRealtime() - t0} ms: $it")
                    partial?.let { p -> if (newPiece(p, it)) before = whole(p) }
                    partial = it; if (!answered && !gone) partialText(whole(it))
                }
            }
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        r.startListening(ask(locale).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        main.postDelayed({ if (!answered) r.stopListening() }, MAX_MS.toLong())
    }

    /**
     * QA only (debug builds): when files/qa_speech exists, each listen takes its next line instead of the microphone, so every
     * state of the speaking screen can be shown on a phone without speaking. A line is "partial | partial | final"; an empty
     * final is "nothing heard". Never in a release build.
     */
    private fun scripted(level: (Float) -> Unit, ready: () -> Unit, partialText: (String) -> Unit, heard: (String?, SpeechProblem?) -> Unit): Boolean {
        val f = java.io.File(context.filesDir, "qa_speech")
        if (!f.exists()) return false
        val lines = f.readLines().filter { it.isNotBlank() }
        val steps = lines.getOrNull(scriptAt++ % lines.size.coerceAtLeast(1))?.split('|')?.map { it.trim() } ?: return false
        recording = true
        main.postDelayed({ if (!gone) ready() }, 300)
        steps.dropLast(1).forEachIndexed { i, p -> main.postDelayed({ if (!gone) { level(.6f); partialText(p) } }, 900L + 900L * i) }
        main.postDelayed({
            recording = false; level(0f)
            if (!gone) steps.last().let { if (it.isEmpty()) heard(null, SpeechProblem.NOTHING_HEARD) else heard(it, null) }
        }, 900L + 900L * steps.size)
        return true
    }

    /** Ends listening early; what was said so far is still recognized. */
    fun stop() { if (recording) recognizer?.stopListening() }

    fun release() {
        gone = true; recording = false
        recognizer?.destroy(); recognizer = null
    }

    companion object {
        private const val MAX_MS = 8000
        private const val SILENCE_MS = 1500
        private var scriptAt = 0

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
}
