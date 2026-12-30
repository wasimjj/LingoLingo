package com.multilingo.app.i18n

import android.content.Assets
import com.multilingo.app.R
import java.io.File
import org.json.JSONObject

/** The Android app's own strings.xml texts, one JSON file per interface language (tools/ios/bundle.py). */
object Texts {
    private class Table(o: JSONObject) {
        val strings = o.getJSONArray("strings").let { a -> Array(a.length()) { a.getString(it) } }
        val plurals = o.getJSONArray("plurals").let { a -> Array(a.length()) { i -> a.getJSONObject(i).let { p -> p.keys().asSequence().associateWith(p::getString) } } }
    }

    private var lang = ""
    private var table: Table? = null
    private fun table() = table ?: use("en").let { table!! }

    fun use(tag: String) {
        val l = tag.substringBefore('-').takeIf { File(Assets.path("strings/$it.json")).exists() } ?: "en"
        if (l == lang) return
        table = Table(JSONObject(File(Assets.path("strings/$l.json")).readText())); lang = l
    }

    // Like Android: without arguments the text is shown as written, "%" included.
    fun string(id: Int, args: Array<out Any>): String = table().strings[id - R.STRINGS].let { if (args.isEmpty()) it else it.format(*args) }

    fun plural(id: Int, n: Int, args: Array<out Any>): String =
        table().plurals[id - R.PLURALS].let { it[category(n)] ?: it.getValue("other") }.let { if (args.isEmpty()) it else it.format(*args) }

    /** CLDR plural rules for whole numbers, for the languages the app has. */
    private fun category(n: Int): String = when (lang) {
        "fr", "fa" -> if (n == 0 || n == 1) "one" else "other"
        "ar" -> when { n == 0 -> "zero"; n == 1 -> "one"; n == 2 -> "two"; n % 100 in 3..10 -> "few"; n % 100 in 11..99 -> "many"; else -> "other" }
        else -> if (n == 1) "one" else "other"
    }
}
