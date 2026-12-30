package java.util

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleIdentifier
import platform.Foundation.currentLocale
import platform.Foundation.localeIdentifier
import kotlin.io.encoding.Base64 as KBase64
import kotlin.io.encoding.ExperimentalEncodingApi

class Locale private constructor(val tag: String) {
    val language: String get() = tag.substringBefore('-')
    internal val ns: NSLocale get() = NSLocale(localeIdentifier = tag)
    fun getDisplayName(inLocale: Locale): String = inLocale.ns.displayNameForKey(NSLocaleIdentifier, tag).orEmpty()
    fun toLanguageTag() = tag
    override fun equals(other: Any?) = other is Locale && other.tag == tag
    override fun hashCode() = tag.hashCode()

    companion object {
        val ROOT = Locale("en-US-POSIX")
        private var default = Locale(NSLocale.currentLocale.localeIdentifier.replace('_', '-').substringBefore('@'))
        fun forLanguageTag(tag: String) = Locale(tag)
        fun getDefault() = default
        fun setDefault(l: Locale) { default = l }
    }
}

class UUID private constructor(private val text: String) {
    override fun toString() = text
    companion object { fun randomUUID() = UUID(platform.Foundation.NSUUID().UUIDString.lowercase()) }
}

@OptIn(ExperimentalEncodingApi::class)
object Base64 {
    class Decoder { fun decode(s: String): ByteArray = KBase64.UrlSafe.withPadding(KBase64.PaddingOption.ABSENT_OPTIONAL).decode(s) }
    class Encoder { fun withoutPadding() = this; fun encodeToString(b: ByteArray) = KBase64.UrlSafe.withPadding(KBase64.PaddingOption.ABSENT).encode(b) }
    fun getUrlDecoder() = Decoder()
    fun getUrlEncoder() = Encoder()
}

/** A map that lists its values in key order. */
class TreeMap<K : Comparable<K>, V> {
    private val map = HashMap<K, V>()
    private var sorted: List<K>? = null
    operator fun get(key: K): V? = map[key]
    operator fun set(key: K, value: V) { if (key !in map) sorted = null; map[key] = value }
    val values: List<V> get() = (sorted ?: map.keys.sorted().also { sorted = it }).map(map::getValue)
}
