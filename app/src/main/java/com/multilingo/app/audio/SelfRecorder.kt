package com.multilingo.app.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * "Record and listen": the learner records a few seconds and hears them back. Separate from speech recognition, which needs
 * the microphone to itself; never run both at once. The recording is a temporary file on this phone, deleted once played.
 */
class SelfRecorder(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var recording = false
    private var player: MediaPlayer? = null
    private var file: File? = null

    /** Records until [stop] or [MAX_MS], then plays it back; [playing] when playback starts, [done] when it ends (false: failed). */
    fun recordThenPlay(level: (Float) -> Unit, playing: () -> Unit, done: (Boolean) -> Unit) {
        if (recording || player != null) return
        recording = true
        thread(name = "self-record") {
            val pcm = runCatching { record(level) }.getOrNull()
            recording = false
            main.post {
                level(0f)
                if (pcm == null || pcm.size < RATE / 2) return@post done(false) // under 0.25 s: nothing to play
                runCatching { play(wav(pcm), playing, done) }.onFailure { clean(); done(false) }
            }
        }
    }

    fun stop() { recording = false }

    fun release() {
        recording = false
        player?.let { runCatching { it.release() } }; player = null
        clean()
    }

    private fun record(level: (Float) -> Unit): ByteArray {
        check(androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) // withdrawn meanwhile: nothing is recorded
        val size = maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE / 5)
        val r = AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        check(r.state == AudioRecord.STATE_INITIALIZED)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(RATE / 10 * 2) // 100 ms
        val end = System.currentTimeMillis() + MAX_MS
        try {
            r.startRecording()
            while (recording && System.currentTimeMillis() < end) {
                val n = r.read(buf, 0, buf.size)
                if (n <= 0) continue
                out.write(buf, 0, n)
                val s = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                var peak = 0
                while (s.hasRemaining()) peak = maxOf(peak, kotlin.math.abs(s.get().toInt()))
                val p = peak / 32768f
                main.post { level(p) }
            }
        } finally { runCatching { r.stop() }; r.release() }
        return out.toByteArray()
    }

    private fun wav(pcm: ByteArray): File {
        clean()
        val f = File.createTempFile("self", ".wav", context.cacheDir).also { file = it }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            .putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size)
        f.outputStream().use { it.write(h.array()); it.write(pcm) }
        return f
    }

    private fun play(f: File, playing: () -> Unit, done: (Boolean) -> Unit) {
        val p = MediaPlayer().also { player = it }
        p.setDataSource(f.path)
        p.setOnCompletionListener { finish(p); done(true) }
        p.setOnErrorListener { _, _, _ -> finish(p); done(false); true }
        p.prepare()
        p.start()
        playing()
    }

    private fun finish(p: MediaPlayer) {
        if (player === p) player = null
        runCatching { p.release() }
        clean()
    }

    private fun clean() { file?.delete(); file = null }

    companion object {
        private const val RATE = 16000
        private const val MAX_MS = 5000L
    }
}
