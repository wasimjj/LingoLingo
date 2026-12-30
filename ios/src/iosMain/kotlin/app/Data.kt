package com.multilingo.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.os.SystemClock
import java.io.File
import java.io.IOException
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.json.JSONObject
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithURL
import platform.UIKit.UIApplication
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import java.io.toByteArray

/** Usage statistics need Firebase's iOS library and an iOS app in the Firebase project; until then nothing is asked or sent. */
@Suppress("UNUSED_PARAMETER")
class Analytics {
    val available = false
    fun allow(yes: Boolean, crashes: Boolean = yes) {}
    fun send(event: String, data: Map<String, Any>) {}
}

/** Forced updates, as on Android: the App Store is asked for its version. No answer: the app opens as usual. */
class Updates {
    var needed by mutableStateOf(false)
        private set
    private var leftAt: Long? = null
    private var page: String? = null

    fun opened() {
        val left = leftAt
        if (!needed && left != null && SystemClock.elapsedRealtime() - left < 30 * 60_000L) return
        val url = NSURL.URLWithString("https://itunes.apple.com/lookup?bundleId=" + NSBundle.mainBundle.bundleIdentifier) ?: return
        NSURLSession.sharedSession.dataTaskWithURL(url) { data, _, _ ->
            val app = runCatching { JSONObject(data!!.toByteArray().decodeToString()).optJSONArray("results")?.optJSONObject(0) }.getOrNull() ?: return@dataTaskWithURL
            val mine = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: return@dataTaskWithURL
            dispatch_async(dispatch_get_main_queue()) { page = app.optString("trackViewUrl"); needed = newer(app.optString("version"), mine) }
        }.resume()
    }

    fun left() { leftAt = SystemClock.elapsedRealtime() }
    fun install() { page?.let(NSURL::URLWithString)?.let { UIApplication.sharedApplication.openURL(it, emptyMap<Any?, Any>(), null) } }

    companion object {
        /** "1.10.0" is newer than "1.9". */
        internal fun newer(store: String, mine: String): Boolean {
            fun parts(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
            val a = parts(store); val b = parts(mine)
            for (i in 0 until maxOf(a.size, b.size)) (a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }).let { if (it != 0) return it > 0 }
            return false
        }
    }
}

/** The folder of downloaded packs; the same rules as Android's PackFiles. */
class PackFiles(private val dir: File) {
    private val safeName = Regex("[A-Za-z0-9][A-Za-z0-9._-]*[.]json")
    private fun file(name: String): File? = if (safeName.matches(name)) File(dir, name) else null

    fun read(name: String): String? = file(name)?.takeIf { it.isFile }?.readText()

    fun storeVerified(name: String, bytes: ByteArray, sha256: String, size: Long? = null): Boolean {
        if (size != null && size != bytes.size.toLong()) return false
        if (!sha256(bytes).equals(sha256, ignoreCase = true)) return false
        return replace(name, bytes)
    }

    fun replace(name: String, bytes: ByteArray): Boolean {
        val target = file(name) ?: return false
        return try { dir.mkdirs(); target.writeBytes(bytes); true } catch (e: IOException) { false }
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun sha256(b: ByteArray): String {
        val out = UByteArray(CC_SHA256_DIGEST_LENGTH)
        val input = if (b.isEmpty()) ByteArray(1) else b
        input.usePinned { i -> out.usePinned { o -> CC_SHA256(i.addressOf(0), b.size.toUInt(), o.addressOf(0)) } }
        return out.joinToString("") { it.toString(16).padStart(2, '0') }
    }
}
