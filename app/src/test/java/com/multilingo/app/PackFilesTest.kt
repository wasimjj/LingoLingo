package com.multilingo.app

import com.multilingo.app.data.PackFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class PackFilesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir by lazy { tmp.newFolder("packs") }
    private val files by lazy { PackFiles(dir) }
    private val new = "nouveau é".toByteArray()
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun existing() = assertTrue(files.replace("a.json", "old".toByteArray()))
    private fun nothingLeftBehind() = assertEquals(listOf("a.json"), dir.list()!!.toList())

    @Test fun verifiedPackReplacesTheOldOne() {
        existing()
        assertTrue(files.storeVerified("a.json", new, sha(new).uppercase(), new.size.toLong()))
        assertEquals("nouveau é", files.read("a.json"))
        nothingLeftBehind()
    }

    @Test fun wrongHashOrSizeKeepsTheOldPack() {
        existing()
        assertFalse(files.storeVerified("a.json", new, sha("other".toByteArray())))
        assertFalse(files.storeVerified("a.json", new, sha(new), new.size + 1L))
        assertEquals("old", files.read("a.json"))
        nothingLeftBehind()
    }

    @Test fun namesThatLeaveTheFolderAreRefused() {
        File(tmp.root, "x.json").writeText("secret")
        for (bad in listOf("../x.json", "..\\x.json", "sub/x.json", "/x.json", "C:x.json", "", ".json", "x.txt", "a.json.partial")) {
            assertFalse(bad, files.storeVerified(bad, new, sha(new)))
            assertNull(bad, files.read(bad))
        }
        assertEquals("secret", File(tmp.root, "x.json").readText())
    }

    @Test fun aFailedReplaceIsReportedAndLeavesNoPartialFile() {
        File(dir, "a.json").mkdirs()
        File(dir, "a.json/blocker").writeText("in the way") // a non-empty folder cannot be replaced
        assertFalse(files.storeVerified("a.json", new, sha(new)))
        nothingLeftBehind()
    }

    @Test fun aPartialFileFromAnInterruptedRunIsNeverRead() {
        existing()
        File(dir, "a.json.partial").writeText("half")
        assertEquals("old", files.read("a.json"))
        assertTrue(files.storeVerified("a.json", new, sha(new)))
        nothingLeftBehind()
    }

    @Test fun everyBundledFileNameIsAccepted() {
        for (n in listOf("index.json", "fr-en-s01.json", "v1-map-fr.json", "pt-BR-en-s02.json")) assertTrue(n, files.replace(n, new))
    }
}
