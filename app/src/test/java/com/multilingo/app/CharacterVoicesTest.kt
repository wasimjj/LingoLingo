package com.multilingo.app

import com.multilingo.app.debug.CharacterVoices
import com.multilingo.app.debug.VoiceSource
import com.multilingo.app.domain.CastRoles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The voice prototype: one voice per cast member, whoever they play, and an honest fallback. */
class CharacterVoicesTest {
    private val voices = CharacterVoices.parse(File("src/debug/assets/voice-demo/manifest.json").readText())
    private val text = voices.all.values.first().clips.keys.first().substringAfter('|')
    private fun id(c: String?) = (voices.source(c, "fr", text, true) as? VoiceSource.Clip)?.voiceId

    @Test fun everyCharacterHasItsOwnVoice() {
        assertEquals(setOf("tina", "sarah", "james", "david", "lucas", "kami"), voices.all.keys)
        assertEquals(6, voices.all.keys.map { id(it) }.toSet().size)
        assertEquals(6, voices.all.keys.map { File("src/debug/assets/voice-demo/$it.ogg").readBytes().contentHashCode() }.toSet().size)
    }

    /** Paul is played by James in two conversations, and speaks with James's voice in both; the name Paul plays no part. */
    @Test fun theVoiceFollowsTheCastMemberInEveryConversation() {
        val roles = CastRoles.parse(File("src/main/assets/character-roles.json").readText())
        roles.entries.forEach { (_, _, cast) -> assertEquals("$cast.v1", id(cast)) }
        assertEquals(id(roles.castFor("fr.sc.restaurant-order", "waiter")), id(roles.castFor("fr.sc.restaurant-bill", "waiter")))
        repeat(50) { assertEquals("david.v1", id("david")) }
    }

    @Test fun withoutARecordingNobodySpeaksForSomeoneElse() {
        assertEquals(VoiceSource.Device, voices.source("james", "fr", "autre phrase", deviceSpeaks = true))
        assertEquals(VoiceSource.None, voices.source("james", "fr", "autre phrase", deviceSpeaks = false))
        assertEquals(VoiceSource.Device, voices.source("james", "ja", text, deviceSpeaks = true)) // language without this voice
        assertEquals(VoiceSource.Device, voices.source(null, "fr", text, deviceSpeaks = true)) // nobody assigned
        assertEquals(VoiceSource.Device, voices.source("nobody", "fr", text, deviceSpeaks = true))
    }

    @Test fun aDamagedFileOnlyCostsTheRecordings() = assertTrue(CharacterVoices.parse("{broken").all.isEmpty())

    @Test fun nothingOfItIsInTheReleaseApp() = File("src/main").walkTopDown().filter { it.isFile }
        .forEach { assertTrue(it.name, it.extension != "ogg" && (it.extension != "kt" || "CharacterVoices" !in it.readText())) }
}
