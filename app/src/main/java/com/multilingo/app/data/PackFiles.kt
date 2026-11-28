package com.multilingo.app.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The folder of downloaded packs. A file appears here complete and verified, or not at all: the old copy stays in place
 * until the new one is fully written.
 *
 * The verification rules (check size and SHA-256 before accepting, remove a bad partial file, report every failure) are
 * adapted from Handy's model downloader, MIT License, Copyright (c) 2025 CJ Pais. See docs/THIRD_PARTY_NOTICES.md.
 */
class PackFiles(private val dir: File) {
    private val safeName = Regex("[A-Za-z0-9][A-Za-z0-9._-]*[.]json")

    /** Names come from the server's index, so a name that could leave the folder is refused. */
    private fun file(name: String): File? = if (safeName.matches(name)) File(dir, name) else null

    fun read(name: String): String? = file(name)?.takeIf { it.isFile }?.readText(Charsets.UTF_8)

    fun storeVerified(name: String, bytes: ByteArray, sha256: String, size: Long? = null): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        if (size != null && size != bytes.size.toLong()) return false
        if (!digest.equals(sha256, ignoreCase = true)) return false
        return replace(name, bytes)
    }

    /** False when the file could not be replaced; the previous content is then untouched. */
    fun replace(name: String, bytes: ByteArray): Boolean {
        val target = file(name) ?: return false
        val partial = File(dir, "$name.partial")
        return try {
            dir.mkdirs()
            FileOutputStream(partial).use { it.write(bytes); it.fd.sync() }
            try {
                Files.move(partial.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(partial.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } catch (e: IOException) {
            false
        } finally {
            partial.delete()
        }
    }
}
