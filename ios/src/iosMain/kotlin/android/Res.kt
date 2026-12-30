@file:Suppress("UNUSED_PARAMETER")
package android.content.res

import com.multilingo.app.i18n.Texts

class Configuration() { constructor(from: Configuration) : this(); fun setLocale(l: java.util.Locale) {}; fun setLayoutDirection(l: java.util.Locale) {} }

object Resources {
    val configuration = Configuration()
    fun getQuantityString(id: Int, count: Int, vararg args: Any): String = Texts.plural(id, count, args)
}
