package com.multilingo.app

import com.multilingo.app.data.PackParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The sounds guide (G3): every section has examples the pack can show and say, and "est" is taught as /ɛ/. */
class SoundsTest {
    private val pack = PackParser.parse(File("../content-packs/build/fr-en-s01.json").readText())

    @Test fun everySectionHasWordsOfThisPack() {
        assertTrue(pack.sounds.size >= 8)
        for (s in pack.sounds) {
            assertTrue(s.id, s.groups.isNotEmpty())
            for ((label, ids) in s.groups) {
                assertTrue("${s.id}/$label", ids.isNotEmpty())
                ids.forEach { assertTrue("${s.id}: $it", pack.vocab[it]?.ipa != null) }
            }
        }
    }

    @Test fun theBeginnerTopicsAreAllThere() =
        assertEquals(setOf("nasal-an", "nasal-on", "nasal-in", "nasal-un", "u-ou", "e-sounds", "silent-endings", "est"), pack.sounds.map { it.id }.toSet())

    @Test fun estIsTaughtAsOpenE() = assertEquals(listOf("sɛ", "i.lɛ"), listOf("fr.v.c-est", "fr.v.il-est").map { pack.vocab[it]!!.ipa })

    @Test fun nothingIsMarkedCheckedYet() = assertTrue(pack.sounds.all { it.review == "draft_ai" })
}
