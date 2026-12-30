package java.text

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

object Normalizer {
    enum class Form { NFC, NFD }
    @OptIn(BetaInteropApi::class)
    fun normalize(s: CharSequence, form: Form): String = NSString.create(string = s.toString()).let {
        if (form == Form.NFD) it.decomposedStringWithCanonicalMapping else it.precomposedStringWithCanonicalMapping
    }
}
