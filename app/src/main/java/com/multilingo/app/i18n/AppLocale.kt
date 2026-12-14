package com.multilingo.app.i18n

import android.content.Context
import android.content.res.Configuration
import com.multilingo.app.BuildConfig
import java.util.Locale

/**
 * Per-app interface language, without an AppCompat dependency.
 *
 * The learner's interface language lives in their profile (`LanguagePrefs.ui`, synced like other prefs).
 * This object mirrors it into a small SharedPreferences file so [wrap] can apply it in
 * `attachBaseContext`, before anything is drawn. Only the interface changes: the learning language,
 * explanation language and course data are separate settings and are never touched here.
 *
 * A language is applied only when the app has interface translations for it ([translated]); other
 * choices are kept in the profile and take effect once a translation ships. This avoids, for example,
 * switching the layout to right-to-left while every string is still English.
 */
object AppLocale {
    private const val PREFS = "app_locale"
    private const val KEY = "ui"

    /** Interface languages with string resources (values-xx). English is the base. The others are unreviewed AI drafts: test builds only. */
    val translated: List<String> = listOf("en") + if (BuildConfig.DEBUG) listOf("fr", "de", "es", "ur", "ar", "fa") else emptyList()

    /** Debug builds add Android pseudo-locales to prove nothing is hardcoded (en-XA long text, ar-XB RTL). */
    val pseudo: List<String> = if (BuildConfig.DEBUG) listOf("en-XA", "ar-XB") else emptyList()

    val selectable: List<String> get() = translated + pseudo

    /** The locale tag to apply for a profile's interface language: itself if translated, else English. */
    fun effective(uiLang: String): String =
        selectable.firstOrNull { it.equals(uiLang, ignoreCase = true) }
            ?: translated.firstOrNull { it == uiLang.substringBefore('-') }
            ?: "en"

    fun stored(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)

    /** Saves the profile's interface language. Returns true if the applied locale changed (recreate the activity). */
    fun save(context: Context, uiLang: String): Boolean {
        val before = stored(context)?.let(::effective) ?: "en"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, uiLang).apply()
        return effective(uiLang) != before
    }

    /** A context whose resources use the saved interface language. Call from attachBaseContext. */
    fun wrap(base: Context): Context {
        val tag = effective(stored(base) ?: "en")
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale) // dates and numbers (week chart, relative times) follow the interface
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
