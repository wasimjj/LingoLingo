package com.multilingo.app.debug

import android.app.Activity
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.multilingo.app.audio.Speaker
import org.json.JSONObject

/** A cast member's voice. [id] belongs to the character (james.v1), never to whoever the character plays (Paul). */
data class CharacterVoice(val character: String, val id: String, val engine: String, val model: String, val languages: List<String>, val clips: Map<String, String>)

sealed interface VoiceSource {
    /** A recording made beforehand, in this character's voice. */
    data class Clip(val asset: String, val voiceId: String) : VoiceSource
    /** The phone's own voice in the right language: correct pronunciation, but nobody's identity. Never another character's voice. */
    data object Device : VoiceSource
    /** Nothing can say it: the text stays readable and the learner can skip. */
    data object None : VoiceSource
}

/** PROTOTYPE of the character voice system (docs/CHARACTER_VOICES.md). Debug builds only; the app's audio is unchanged. */
class CharacterVoices(val all: Map<String, CharacterVoice>) {
    /** Who speaks is decided by the cast member; what is said, by language and text. The same input always gives the same answer. */
    fun source(character: String?, language: String, text: String, deviceSpeaks: Boolean): VoiceSource {
        val v = all[character]
        val clip = v?.takeIf { language in it.languages }?.clips?.get("$language|$text")
        return when {
            clip != null -> VoiceSource.Clip(clip, v.id)
            deviceSpeaks -> VoiceSource.Device
            else -> VoiceSource.None
        }
    }

    companion object {
        /** A damaged file costs the recordings only. */
        fun parse(json: String): CharacterVoices = runCatching {
            val o = JSONObject(json).getJSONObject("voices")
            CharacterVoices(o.keys().asSequence().associateWith { c ->
                o.getJSONObject(c).let { v ->
                    val l = v.getJSONArray("languages")
                    val clips = v.getJSONObject("clips")
                    CharacterVoice(c, v.getString("id"), v.getString("engine"), v.getString("model"), List(l.length(), l::getString), clips.keys().asSequence().associateWith(clips::getString))
                }
            })
        }.getOrDefault(CharacterVoices(emptyMap()))
    }
}

/** adb shell am start -n <app>/com.multilingo.app.debug.VoiceDemoActivity : plays each voice and logs how long it takes to start. */
@android.annotation.SuppressLint("SetTextI18n")
class VoiceDemoActivity : Activity() {
    private var player: MediaPlayer? = null
    private lateinit var speaker: Speaker

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        speaker = Speaker(this).apply { setLanguage("fr-FR") }
        val voices = CharacterVoices.parse(assets.open("voice-demo/manifest.json").bufferedReader().readText())
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 160, 40, 80) }
        column.addView(TextView(this).apply { text = DEMO })
        for (v in voices.all.values) column.addView(Button(this).apply { text = v.id; setOnClickListener { play(voices, v.character, DEMO) } })
        column.addView(Button(this).apply { text = "fallback"; setOnClickListener { play(voices, "james", "Une phrase sans enregistrement.") } })
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun play(voices: CharacterVoices, character: String, text: String) {
        player?.release(); player = null
        val t = SystemClock.elapsedRealtimeNanos()
        when (val s = voices.source(character, "fr", text, speaker.canSpeak)) {
            is VoiceSource.Clip -> player = MediaPlayer().apply {
                assets.openFd(s.asset).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setOnPreparedListener {
                    it.start()
                    Log.i(TAG, "${s.voiceId} started after ${(SystemClock.elapsedRealtimeNanos() - t) / 1_000_000} ms, ${it.duration} ms long, native heap ${Debug.getNativeHeapAllocatedSize() / 1024} KB")
                }
                setOnCompletionListener { Log.i(TAG, "${s.voiceId} finished") }
                setOnErrorListener { _, a, b -> Log.e(TAG, "${s.voiceId} error $a/$b"); true }
                prepareAsync()
            }
            VoiceSource.Device -> { speaker.speak(text); Log.i(TAG, "$character: device voice") }
            VoiceSource.None -> Log.i(TAG, "$character: no voice, text only")
        }
    }

    override fun onDestroy() {
        player?.release()
        speaker.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "VoiceDemo"
        const val DEMO = "Bonjour ! Enchanté de vous rencontrer. Vous allez bien ? Moi, je voudrais un café et un croissant, s'il vous plaît. Merci beaucoup, et à bientôt !"
    }
}
