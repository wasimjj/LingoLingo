@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package java.security

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH

class MessageDigest private constructor() {
    private val parts = ArrayList<ByteArray>()
    fun update(b: ByteArray) { parts += b }
    fun digest(): ByteArray {
        val all = ByteArray(parts.sumOf { it.size }); var at = 0
        for (p in parts) { p.copyInto(all, at); at += p.size }
        val out = UByteArray(CC_SHA256_DIGEST_LENGTH)
        all.usePinned { i -> out.usePinned { o -> CC_SHA256(i.addressOf(0), all.size.toUInt(), o.addressOf(0)) } }
        return out.asByteArray()
    }
    @Suppress("UNUSED_PARAMETER") companion object { fun getInstance(name: String) = MessageDigest() }
}
