package com.multilingo.app.debug

import android.app.Activity
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Debug builds only. What the phone offers for speech recognition, logged under tag SpeechProbe:
 *   adb shell am start -n com.multilingo.app.qa/com.multilingo.app.debug.SpeechProbeActivity
 *     [--es lang fr-FR] [--ez dialog true] [--ez download true] [--es loop voices/fr/<clip>.ogg [--ef speed 0.65]]
 * loop: records the microphone while the app's ClipPlayer plays the clip aloud (at speed), saves files/probe.wav, then gives that
 * recording to the on-device recognizer (EXTRA_AUDIO_SOURCE) and logs what it heard.
 */
class SpeechProbeActivity : Activity() {
    private val lang by lazy { intent.getStringExtra("lang") ?: "fr-FR" }
    private val ask by lazy {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        log("sdk=${Build.VERSION.SDK_INT} available=${SpeechRecognizer.isRecognitionAvailable(this)}" +
            (if (Build.VERSION.SDK_INT >= 31) " onDevice=${SpeechRecognizer.isOnDeviceRecognitionAvailable(this)}" else ""))
        log("dialog handler=${ask.resolveActivity(packageManager)}")
        if (Build.VERSION.SDK_INT >= 33) {
            support("default", SpeechRecognizer.createSpeechRecognizer(this))
            if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) support("onDevice", SpeechRecognizer.createOnDeviceSpeechRecognizer(this))
        }
        if (intent.getBooleanExtra("dialog", false)) startActivityForResult(ask, 1)
        if (intent.getBooleanExtra("download", false) && Build.VERSION.SDK_INT >= 34) {
            val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            r.triggerModelDownload(ask, mainExecutor, object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) { log("download $completedPercent%") }
                override fun onSuccess() { log("download success"); r.destroy() }
                override fun onScheduled() { log("download scheduled"); r.destroy() }
                override fun onError(error: Int) { log("download error=$error"); r.destroy() }
            })
        }
        intent.getStringExtra("loop")?.let { loop(it) }
        intent.getStringExtra("rec")?.toIntOrNull()?.let { rec(it) }
        // pcm: recognizes files/<name> (16 kHz mono 16-bit, pushed with run-as), as SpeechInput would.
        intent.getStringExtra("pcm")?.let { recognize(File(filesDir, it).readBytes(), 16000) }
        // live: the on-device recognizer records the microphone itself (no EXTRA_AUDIO_SOURCE).
        if (intent.getBooleanExtra("live", false)) recognize(null, 16000)
        // input: the app's own SpeechInput, as a speaking exercise uses it; it logs (tag Speech) how long the microphone takes to be ready.
        if (intent.getBooleanExtra("input", false)) com.multilingo.app.audio.SpeechInput(this).listen(lang, {}, ready = { log("input ready") }) { t, p -> log("input heard=$t problem=$p") }
    }

    /** rec: records the microphone for that many seconds and logs the loudness (RMS) of every 100 ms. */
    private fun rec(seconds: Int) = thread {
        val rate = 16000
        val r = @Suppress("MissingPermission") AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32000)
        val f = ByteArray(rate / 10 * 2); val out = java.io.ByteArrayOutputStream(); val line = StringBuilder()
        r.startRecording()
        repeat(seconds * 10) { val n = r.read(f, 0, f.size); out.write(f, 0, n); line.append(rms(f, n).toInt()).append(' ') }
        r.stop(); r.release()
        log("rms per 100 ms: $line")
        File(filesDir, "rec.wav").writeBytes(wav(out.toByteArray(), rate))
    }

    @androidx.annotation.RequiresApi(33)
    private fun support(name: String, r: SpeechRecognizer) = r.checkRecognitionSupport(ask, mainExecutor, object : RecognitionSupportCallback {
        override fun onSupportResult(s: RecognitionSupport) {
            log("$name installed=${s.installedOnDeviceLanguages} pending=${s.pendingOnDeviceLanguages} online=${s.onlineLanguages.take(40)}")
            r.destroy()
        }
        override fun onError(error: Int) { log("$name checkRecognitionSupport error=$error"); r.destroy() }
    })

    private fun loop(asset: String) = thread {
        val rate = 16000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            @Suppress("MissingPermission") AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 4)
        } catch (e: SecurityException) { log("record: no permission $e"); return@thread }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { log("record: not initialized"); return@thread }
        val pcm = java.io.ByteArrayOutputStream()
        val buf = ByteArray(min)
        rec.startRecording()
        log("record: started, source=VOICE_RECOGNITION rate=$rate")
        val speed = intent.getFloatExtra("speed", 1f)
        val player = com.multilingo.app.audio.ClipPlayer(this) // the app's own player, at the given speed
        Thread.sleep(400); player.play(asset, speed) { log("clip failed") }
        val end = System.currentTimeMillis() + 2500
        while (System.currentTimeMillis() < end) { val n = rec.read(buf, 0, buf.size); if (n > 0) pcm.write(buf, 0, n) }
        rec.stop(); rec.release(); player.stop()
        val bytes = pcm.toByteArray()
        var peak = 0
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().let { s -> while (s.hasRemaining()) peak = maxOf(peak, kotlin.math.abs(s.get().toInt())) }
        log("record: ${bytes.size / 2 / rate.toFloat()} s, peak=$peak of 32767")
        File(filesDir, "probe.wav").writeBytes(wav(bytes, rate))
        runOnUiThread { recognize(bytes, rate) }
    }

    private fun recognize(pcm: ByteArray?, rate: Int) {
        if (Build.VERSION.SDK_INT < 33) return
        val r = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle) {
                log("heard=${b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)} all=${b.keySet().associateWith { @Suppress("DEPRECATION") b.get(it) }}"); r.destroy()
            }
            override fun onError(error: Int) { log("recognize error=$error"); r.destroy() }
            override fun onReadyForSpeech(p: Bundle?) { log("recognize ready") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) { log("partial=${b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)}") }
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        if (pcm == null) return r.startListening(Intent(ask).putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        val (read, write) = ParcelFileDescriptor.createPipe()
        r.startListening(Intent(ask).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, rate))
        thread { FileOutputStream(write.fileDescriptor).use { it.write(pcm); it.write(ByteArray(rate)) }; write.close() }
    }

    private fun wav(pcm: ByteArray, rate: Int): ByteArray = ByteBuffer.allocate(44 + pcm.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
        putInt(rate); putInt(rate * 2); putShort(2); putShort(16); put("data".toByteArray()); putInt(pcm.size); put(pcm)
    }.array()

    @Deprecated("Activity result API is enough for a probe")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        log("dialog result=$resultCode extras=${data?.extras?.keySet()}")
    }

    private fun rms(b: ByteArray, n: Int): Double {
        val s = ByteBuffer.wrap(b, 0, n).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var sum = 0.0; val k = s.remaining(); while (s.hasRemaining()) { val v = s.get().toDouble(); sum += v * v }
        return if (k == 0) 0.0 else kotlin.math.sqrt(sum / k)
    }

    private fun log(s: String) { Log.i("SpeechProbe", s) }
}
