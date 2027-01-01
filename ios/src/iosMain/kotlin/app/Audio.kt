@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
package com.multilingo.app.audio

import android.content.Assets
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multilingo.app.Permissions
import com.multilingo.app.R
import java.io.File
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.AVSpeechUtteranceDefaultSpeechRate
import platform.AVFAudio.setActive
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.NSError
import platform.Foundation.NSLocale
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.localeIdentifier
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import kotlin.math.abs
import kotlin.math.pow

private fun main(block: () -> Unit) = dispatch_async(dispatch_get_main_queue()) { block() }
private fun later(ms: Long, block: () -> Unit) = dispatch_after(dispatch_time(DISPATCH_TIME_NOW, ms * NSEC_PER_MSEC.toLong()), dispatch_get_main_queue()) { block() }

/** Playing: heard with the ring switch off too, other apps' music gets quieter. Recording needs the other category. */
private fun session(record: Boolean) = AVAudioSession.sharedInstance().run {
    if (record) setCategory(AVAudioSessionCategoryPlayAndRecord, AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetoothA2DP, null)
    else setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionDuckOthers, null)
    setAllowHapticsAndSystemSoundsDuringRecording(true, null) // otherwise iOS drops every vibration once the microphone was used
    setActive(true, null)
}

private fun player(path: String): AVAudioPlayer? = if (File(path).exists()) AVAudioPlayer(NSURL.fileURLWithPath(path), null) else null

/** The phone's own text-to-speech; see Android's Speaker. */
@Suppress("UNUSED_PARAMETER")
class Speaker(context: Context) {
    var status by mutableStateOf(SpeechStatus.INITIALIZING)
        private set
    var speaking by mutableStateOf(false)
        private set
    private var voice: AVSpeechSynthesisVoice? = null
    private val tts = AVSpeechSynthesizer()
    private val watch = object : NSObject(), AVSpeechSynthesizerDelegateProtocol {
        @kotlinx.cinterop.ObjCSignatureOverride
        override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didStartSpeechUtterance: AVSpeechUtterance) { speaking = true }
        @kotlinx.cinterop.ObjCSignatureOverride
        override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didFinishSpeechUtterance: AVSpeechUtterance) { speaking = false }
        @kotlinx.cinterop.ObjCSignatureOverride
        override fun speechSynthesizer(synthesizer: AVSpeechSynthesizer, didCancelSpeechUtterance: AVSpeechUtterance) { speaking = false }
    }
    init { tts.delegate = watch }

    fun setLanguage(tag: String) {
        voice = AVSpeechSynthesisVoice.voiceWithLanguage(tag)
        status = if (voice == null) SpeechStatus.LANGUAGE_MISSING else SpeechStatus.READY
    }

    val canSpeak: Boolean get() = status == SpeechStatus.READY

    fun speak(text: String, rate: Float = 1f) {
        if (!canSpeak) return
        main {
            session(record = false)
            tts.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
            tts.speakUtterance(AVSpeechUtterance(string = text).also { it.voice = voice; it.rate = (AVSpeechUtteranceDefaultSpeechRate * rate).coerceIn(.1f, 1f) })
        }
    }

    fun stop() { main { tts.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate) } }
    fun shutdown() = stop()
}

@Suppress("UNUSED_PARAMETER")
class SoundEffects(context: Context) {
    private val players = Cue.entries.associateWith { player(Assets.path("res/" + R.files.getValue(it.res)))?.apply { prepareToPlay() } }
    fun play(cue: Cue) { players[cue]?.run { currentTime = 0.0; play() } }
    fun release() = players.values.forEach { it?.stop() }
}

/** Plays recordings from the app, one at a time. If one cannot be played, [play]'s onFailure is called once. */
@Suppress("UNUSED_PARAMETER")
class ClipPlayer(context: Context) {
    private var current: AVAudioPlayer? = null
    private var turn = 0

    fun play(asset: String, rate: Float, onFailure: () -> Unit) {
        val mine = ++turn
        main {
            if (mine != turn) return@main
            current?.stop()
            val p = player(Assets.path(asset.removeSuffix(".ogg") + ".m4a"))
            current = p
            session(record = false)
            if (p != null) { p.enableRate = true; p.rate = rate }
            if (p == null || !p.play()) { current = null; onFailure() }
        }
    }

    fun stop() { turn++; main { current?.stop(); current = null } }
    fun shutdown() = stop()
}

/** "Record and listen": a few seconds into a temporary file, played back, then deleted. Never at the same time as [SpeechInput]. */
@Suppress("UNUSED_PARAMETER")
class SelfRecorder(context: Context) {
    private val path = NSTemporaryDirectory() + "self.wav"
    private var recorder: AVAudioRecorder? = null
    private var playback: AVAudioPlayer? = null
    private var turn = 0
    private val watch = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) { playback = null; clean(); ended?.invoke(successfully); ended = null }
    }
    private var ended: ((Boolean) -> Unit)? = null

    fun recordThenPlay(level: (Float) -> Unit, playing: () -> Unit, done: (Boolean) -> Unit) {
        if (recorder != null || playback != null) return
        if (!Permissions.granted(android.Manifest.permission.RECORD_AUDIO)) return done(false)
        session(record = true)
        val r = AVAudioRecorder(NSURL.fileURLWithPath(path), mapOf<Any?, Any>(AVFormatIDKey to kAudioFormatLinearPCM.toInt(), AVSampleRateKey to 16000.0, AVNumberOfChannelsKey to 1), null)
        r.meteringEnabled = true
        if (!r.recordForDuration(MAX_MS / 1000.0)) { clean(); return done(false) }
        recorder = r
        val mine = ++turn
        var length = 0.0
        fun tick() {
            if (mine != turn) return
            if (r.recording) {
                length = r.currentTime
                r.updateMeters(); level(10f.pow(r.peakPowerForChannel(0u) / 20f).coerceIn(0f, 1f))
                return later(100) { tick() }
            }
            recorder = null; level(0f)
            session(record = false)
            val p = if (length < .25) null else player(path)
            ended = done; playback = p; p?.delegate = watch
            if (p?.play() == true) playing() else { playback = null; ended = null; clean(); done(false) }
        }
        later(100) { tick() }
    }

    fun stop() { recorder?.stop() }
    fun release() { turn++; ended = null; recorder?.stop(); recorder = null; playback?.stop(); playback = null; clean() }
    private fun clean() { File(path).delete() }

    private companion object { const val MAX_MS = 5000 }
}

/** iOS's speech files, which an app can download from iOS 26 on; Apple offers that to Swift only (ios/App/Speech.swift). */
interface SpeechModels {
    fun offered(locale: String, done: (Boolean) -> Unit)
    fun install(locale: String, done: (Boolean) -> Unit)
}
var speechModels: SpeechModels? = null

/**
 * Speaking practice with the iPhone's on-device recognizer: nothing is uploaded, so a language it can't do on the phone is "not available".
 * Callbacks arrive on the main thread. One attempt at a time.
 */
@Suppress("UNUSED_PARAMETER")
class SpeechInput(context: Context) {
    private var engine: AVAudioEngine? = null
    private var request: SFSpeechAudioBufferRecognitionRequest? = null
    private var task: SFSpeechRecognitionTask? = null
    private var turn = 0
    private var finish: (() -> Unit)? = null

    fun check(locale: String, done: (SpeechSupport) -> Unit) {
        if (recognizer(locale)?.supportsOnDeviceRecognition == true) return done(SpeechSupport.READY)
        val models = speechModels ?: return done(SpeechSupport.DIALOG)
        models.offered(locale) { done(if (it) SpeechSupport.DOWNLOAD else SpeechSupport.DIALOG) }
    }

    private fun recognizer(locale: String): SFSpeechRecognizer? =
        if (SFSpeechRecognizer.supportedLocales().any { SpeechRules.same((it as NSLocale).localeIdentifier, locale) }) SFSpeechRecognizer(NSLocale(localeIdentifier = locale)) else null

    fun download(locale: String, done: (Boolean) -> Unit) { speechModels?.install(locale, done) ?: done(false) }

    fun listen(locale: String, level: (Float) -> Unit, ready: () -> Unit = {}, partialText: (String) -> Unit = {}, giveUpMs: Long = 0,
               heard: (String?, SpeechProblem?) -> Unit) {
        if (engine != null) return
        val mine = ++turn
        val r = recognizer(locale) ?: return main { heard(null, SpeechProblem.NO_LANGUAGE) }
        val ask = SFSpeechAudioBufferRecognitionRequest().apply { shouldReportPartialResults = true; requiresOnDeviceRecognition = true }
        val e = AVAudioEngine()
        var before = ""; var partial = ""
        var changed = 0 // counts every new text, to notice silence
        fun whole() = "$before $partial".trim()
        fun answer(problem: SpeechProblem?) {
            if (mine != turn) return
            turn++; end(); level(0f)
            whole().let { if (it.isEmpty()) heard(null, problem ?: SpeechProblem.NOTHING_HEARD) else heard(it, null) }
        }
        session(record = true)
        val input = e.inputNode
        val format = input.outputFormatForBus(0u)
        if (format.sampleRate == 0.0) return main { heard(null, SpeechProblem.MIC_BUSY) } // no microphone, or a phone call has it
        input.installTapOnBus(0u, 1024u, format) { b, _ ->
            if (b != null) { ask.appendAudioPCMBuffer(b); val p = peak(b); main { if (mine == turn) level(p) } }
        }
        engine = e; request = ask
        e.prepare()
        if (!e.startAndReturnError(null)) { turn++; end(); return main { heard(null, SpeechProblem.MIC_BUSY) } }
        task = r.recognitionTaskWithRequest(ask) { result, error ->
            main {
                if (mine != turn) return@main
                val text = result?.bestTranscription?.formattedString?.trim().orEmpty()
                if (text.isNotEmpty() && text != partial) {
                    if (SpeechRules.newPiece(partial, text)) before = whole()
                    partial = text; partialText(whole())
                    val now = ++changed
                    later(SILENCE_MS) { if (mine == turn && now == changed) finish?.invoke() }
                }
                if (result?.isFinal() == true) answer(null)
                else if (error != null) answer(problem(error))
            }
        }
        // The microphone stops; the recognizer still sends its last text, or what was heard so far counts.
        finish = { finish = null; engine?.stop(); ask.endAudio(); later(1500) { answer(null) } }
        main { if (mine == turn) ready() }
        if (giveUpMs > 0) later(giveUpMs) { if (mine == turn && changed == 0) answer(SpeechProblem.NOTHING_HEARD) }
        later(MAX_MS) { if (mine == turn) finish?.invoke() }
    }

    private fun problem(e: NSError) = when {
        e.code == NO_SPEECH -> SpeechProblem.NOTHING_HEARD
        e.domain == "kLSRErrorDomain" && e.code == DICTATION_OFF -> SpeechProblem.DICTATION_OFF
        else -> SpeechProblem.FAILED
    }

    private fun peak(b: AVAudioPCMBuffer): Float {
        val samples = b.floatChannelData?.get(0) ?: return 0f
        var p = 0f
        for (i in 0 until b.frameLength.toInt() step 8) p = maxOf(p, abs(samples[i]))
        return (p * 3f).coerceIn(0f, 1f)
    }

    private fun end() {
        finish = null
        engine?.run { inputNode.removeTapOnBus(0u); stop() }; engine = null
        request?.endAudio(); request = null
        task?.cancel(); task = null
    }

    fun stop() { finish?.invoke() }
    fun release() { turn++; end() }

    companion object {
        private const val MAX_MS = 8000L
        private const val SILENCE_MS = 1500L
        private const val NO_SPEECH = 1110L
        private const val DICTATION_OFF = 201L // "Siri and Dictation are disabled"
        fun newPiece(previous: String, next: String) = SpeechRules.newPiece(previous, next)
        fun same(a: String, b: String) = SpeechRules.same(a, b)
    }
}
