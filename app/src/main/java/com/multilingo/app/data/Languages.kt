package com.multilingo.app.data

import org.json.JSONArray
import java.util.Locale

/** One entry of the language registry (content/languages.yaml, shipped inside the content index). */
data class LanguageInfo(
    val code: String,
    val name: String,
    val nativeName: String,
    val script: String,
    val rtl: Boolean,
    val ttsLocale: String,
    val pronunciationSystem: String,
) {
    /** The language's name written in [displayLang], e.g. "French" in English or "فرانسیسی" in Urdu. */
    fun displayName(displayLang: String): String {
        val shown = Locale.forLanguageTag(code).getDisplayName(Locale.forLanguageTag(displayLang))
        return if (shown.isBlank() || shown == code) name else shown.replaceFirstChar { it.titlecase(Locale.forLanguageTag(displayLang)) }
    }
}

class LanguageRegistry(languages: List<LanguageInfo>) {
    private val byCode = languages.associateBy { it.code }
    val all: List<LanguageInfo> = languages

    operator fun get(code: String): LanguageInfo? = byCode[code]
    fun contains(code: String) = code in byCode

    companion object {
        fun parse(json: JSONArray): LanguageRegistry = LanguageRegistry((0 until json.length()).map { i ->
            val o = json.getJSONObject(i)
            LanguageInfo(
                code = o.getString("code"), name = o.optString("name"), nativeName = o.optString("native_name"),
                script = o.optString("script"), rtl = o.optString("direction") == "rtl",
                ttsLocale = o.optString("tts", o.getString("code")), pronunciationSystem = o.optString("pronunciation", "ipa"),
            )
        })
    }
}

/**
 * The learner's language roles. They are independent: e.g. learning French, native Urdu,
 * interface English, translations English, pronunciation guides Urdu.
 * Null translation/pronunciation means "same as native".
 */
data class LanguagePrefs(
    val native: String = "en",
    val ui: String = "en",
    val translation: String? = null,
    val pronunciation: String? = null,
) {
    val translationLang: String get() = translation ?: native
    val pronunciationLang: String get() = pronunciation ?: native

    /**
     * Picks the explanation language for a course: the preferred translation language if a complete
     * pack exists, else the native language, else the interface language, else English, else the first available one.
     */
    fun explainLangFor(available: List<String>, target: String): String? =
        listOf(translationLang, native, ui, "en").firstOrNull { it in available && it != target }
            ?: available.firstOrNull { it != target }
}

/** Language-specific answer-checking rules. Languages without an entry use none. */
object LanguageRules {
    private val articles = mapOf(
        "en" to listOf("the ", "a ", "an "),
        "fr" to listOf("le ", "la ", "les ", "l'", "l’", "un ", "une ", "des "),
        "es" to listOf("el ", "la ", "los ", "las ", "un ", "una ", "unos ", "unas "),
        "de" to listOf("der ", "die ", "das ", "ein ", "eine ", "einen ", "einem ", "einer "),
        "it" to listOf("il ", "lo ", "la ", "i ", "gli ", "le ", "l'", "un ", "uno ", "una ", "un'"),
        "pt" to listOf("o ", "a ", "os ", "as ", "um ", "uma "),
    )

    /** Optional leading articles: "the apple" also accepts "apple", and "apple" accepts "the apple". */
    fun articles(lang: String): List<String> = articles[lang.substringBefore('-')] ?: emptyList()
}
