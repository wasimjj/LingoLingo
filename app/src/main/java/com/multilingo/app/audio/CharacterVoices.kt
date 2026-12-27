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
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

/** A cast member's approved voice. [id] (david.v2) belongs to the cast member, never to whoever they play (Marc), and never changes meaning. */
data class CharacterVoice(val character: String, val id: String, val engine: String)

sealed interface VoiceSource {
    /** A recording in this character's own voice. */
    data class Clip(val asset: String, val voiceId: String) : VoiceSource
    /** The phone's voice, in the right language. Never another character's. */
    data object Device : VoiceSource
}

/**
 * Who says what. Read from assets/voices (made by tools/voice/record.py): voices.json, and one file per learning language. Another language
 * needs only its file. The same character and text always give the same recording.
 */
class CharacterVoices(
    val all: Map<String, CharacterVoice> = emptyMap(),
    /** Who reads the AI tutor's replies; null is the phone's voice, as it is today (owner, 2026-11-30). */
    val tutor: String? = null,
    private val clips: Map<String, Map<String, String>> = emptyMap(),
    val language: String = "",
    /** The dialogue every character has recorded; empty if there is none in this language. */
    val demo: String = "",
    private val narrators: Map<String, String> = emptyMap(),
) {
    /** Who says this word, form, sentence or tile in lessons. Each text has one narrator, so it always sounds the same. Null: nobody has recorded it. */
    fun narrator(text: String): String? = key(text)?.let(narrators::get)

    /** Tiles are written as in their sentence; "Bonjour" and "bonjour" are one recording. */
    private fun key(text: String): String? = text.takeIf { it in narrators } ?: text.lowercase().takeIf { it in narrators }

    val narrates: Boolean get() = narrators.isNotEmpty()

    fun narration(text: String): VoiceSource = key(text)?.let { source(narrators.getValue(it), it) } ?: VoiceSource.Device

    fun source(character: String?, text: String): VoiceSource {
        val voice = all[character] ?: return VoiceSource.Device
        val file = clips[character]?.get(text) ?: return VoiceSource.Device
        return VoiceSource.Clip("voices/$language/$file.ogg", voice.id)
    }

    companion object {
        /** A missing or damaged file costs recordings, never the app. [clips] is null for a language without recordings. */
        fun parse(voices: String, clips: String?): CharacterVoices = runCatching {
            val o = JSONObject(voices)
            val v = o.getJSONObject("voices")
            val all = v.keys().asSequence().associateWith { c -> v.getJSONObject(c).let { CharacterVoice(c, it.getString("id"), it.getString("engine")) } }
            fun reader(key: String) = o.optString(key).takeIf { it in all }
            val l = runCatching { JSONObject(clips!!) }.getOrNull()
            val byCharacter = l?.optJSONObject("clips")
            CharacterVoices(all, reader("tutor"),
                byCharacter?.keys()?.asSequence()?.associateWith { c -> byCharacter.getJSONObject(c).let { t -> t.keys().asSequence().associateWith(t::getString) } }.orEmpty(),
                l?.optString("language").orEmpty(), l?.optString("demo").orEmpty(),
                l?.optJSONObject("narrators")?.let { n -> n.keys().asSequence().flatMap { c -> n.getJSONArray(c).let { t -> List(t.length()) { i -> t.getString(i) to c } } }.toMap() }.orEmpty())
        }.getOrDefault(CharacterVoices())

        /** Reads files: call it from a background thread. */
        fun load(context: Context, language: String): CharacterVoices {
            fun read(f: String) = runCatching { context.assets.open("voices/$f").bufferedReader().use { it.readText() } }.getOrNull()
            return parse(read("voices.json").orEmpty(), read("$language.json"))
        }
    }
}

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
