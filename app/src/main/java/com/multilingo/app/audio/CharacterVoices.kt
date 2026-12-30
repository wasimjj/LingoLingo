package com.multilingo.app.audio

import android.content.Context
import org.json.JSONObject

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
