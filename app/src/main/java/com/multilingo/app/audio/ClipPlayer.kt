package com.multilingo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import com.google.android.play.core.assetpacks.AssetPackManagerFactory
import com.google.android.play.core.assetpacks.AssetPackStateUpdateListener
import com.multilingo.app.BuildConfig
import java.io.File
import java.io.FileNotFoundException

/**
 * Plays recordings from the app's assets or from the downloaded pack (tools/voice/split.py), one at a time, on its own thread: the screen never waits. Only the recording that plays is
 * open. If it cannot be played, [onFailure] is called once, so the caller can fall back.
 */
class ClipPlayer(private val context: Context) {
    private val thread = HandlerThread("clips").apply { start() }
    private val handler = Handler(thread.looper)
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    // Another app's call or music takes over: our recording stops.
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ if (it < 0) release() }, handler).build()
    private var player: MediaPlayer? = null
    private val packs = AssetPackManagerFactory.getInstance(context)

    // Looks unused, but Google Play reports a finished download only to a registered listener, and that report is what unpacks the voices.
    private val unpack = AssetPackStateUpdateListener { }

    // Google Play fetches the pack by itself after an install; this asks again if that failed. Not installed from Play: nothing happens.
    init { handler.post { runCatching { if (packs.getPackLocation(PACK) == null) { packs.registerListener(unpack); packs.fetch(listOf(PACK)) } } } }

    private fun open(p: MediaPlayer, asset: String) = try {
        context.assets.openFd(asset).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
    } catch (e: FileNotFoundException) {
        p.setDataSource(File(packs.getPackLocation(PACK)?.assetsPath() ?: throw e, asset).path)
    }

    /** Every play and stop makes the ones before it void, so quick taps never overlap. */
    @Volatile private var turn = 0

    fun play(asset: String, rate: Float, onFailure: () -> Unit) {
        val mine = ++turn
        val t0 = SystemClock.elapsedRealtime()
        handler.post {
            release()
            if (mine != turn) return@post
            val p = MediaPlayer()
            player = p
            runCatching {
                p.setAudioAttributes(attributes)
                open(p, asset)
                p.setOnCompletionListener {
                    if (BuildConfig.DEBUG) Log.i("Voice", "clip $asset finished")
                    if (player === p) release()
                }
                p.setOnErrorListener { _, _, _ -> if (player === p) { release(); if (mine == turn) onFailure() }; true }
                p.prepare()
                if (mine != turn) return@runCatching release()
                manager.requestAudioFocus(focus)
                // Setting a speed on a prepared player starts it at that speed, so even the first syllable is slowed. Slower, not lower.
                if (rate != 1f) p.playbackParams = p.playbackParams.setSpeed(rate).setPitch(1f)
                if (!p.isPlaying) p.start() // phones that keep the speed but wait for start()
                if (BuildConfig.DEBUG) Log.i("Voice", "clip $asset started after ${SystemClock.elapsedRealtime() - t0} ms at ${rate}x")
            }.onFailure { if (player === p) release(); if (mine == turn) onFailure() }
        }
    }

    fun stop() {
        turn++
        handler.post { release() }
    }

    private fun release() {
        val p = player ?: return
        player = null
        if (BuildConfig.DEBUG) Log.i("Voice", "clip released")
        runCatching { p.release() }
        manager.abandonAudioFocusRequest(focus)
    }

    fun shutdown() {
        turn++
        handler.post { release(); packs.unregisterListener(unpack); thread.quitSafely() }
    }

    private companion object { const val PACK = "voices" }
}
