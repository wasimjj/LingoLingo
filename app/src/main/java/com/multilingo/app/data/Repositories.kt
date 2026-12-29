package com.multilingo.app.data

import android.content.Context
import androidx.core.content.edit

/** Saves the profile to SharedPreferences as a single JSON document. */
class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("multilingo_profile", Context.MODE_PRIVATE)

    fun load(): UserProfile = ProfileCodec.decode(prefs.getString(KEY, null))

    fun save(profile: UserProfile) {
        prefs.edit { putString(KEY, ProfileCodec.encode(profile)) }
    }

    fun clear() {
        prefs.edit { clear() }
    }

    /** The latest clock time this device has seen: "now" never goes back below it. Device only. */
    fun highestClock() = prefs.getLong("clock_high", 0L)
    fun seeClock(t: Long) { if (t > highestClock()) prefs.edit { putLong("clock_high", t) } }

    /** Boost offers sent by this phone's notifications. Device only: offers are about this phone, not the account. */
    fun offers(): List<com.multilingo.app.domain.Offer> = runCatching {
        val a = org.json.JSONArray(prefs.getString("offers", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { com.multilingo.app.domain.Offer(it.getLong("at"), it.getInt("mult"), it.getInt("min"), it.optBoolean("claimed")) }
    }.getOrDefault(emptyList())
    fun saveOffers(list: List<com.multilingo.app.domain.Offer>) = prefs.edit {
        putString("offers", org.json.JSONArray(list.takeLast(20).map { org.json.JSONObject().put("at", it.at).put("mult", it.mult).put("min", it.minutes).put("claimed", it.claimed) }).toString())
    }
    var offersOn: Boolean
        get() = prefs.getBoolean("offers_on", false)
        set(v) = prefs.edit { putBoolean("offers_on", v) }

    var remindersOn: Boolean
        get() = prefs.getBoolean("reminders_on", false)
        set(v) = prefs.edit { putBoolean("reminders_on", v) }
    /** The day of the last streak reminder, so there is one a day at most. */
    var reminded: String?
        get() = prefs.getString("reminded", null)
        set(v) = prefs.edit { putString("reminded", v) }

    /** One-time tips: kept on this device only, never synced. */
    fun tipSeen(tip: String) = prefs.getBoolean("tip_$tip", false)
    fun markTip(tip: String) = prefs.edit { putBoolean("tip_$tip", true) }

    /** Where the learner stood when they last looked at the weekly board; null when they are not on it. */
    var boardSeen: com.multilingo.app.domain.BoardSeen?
        get() = com.multilingo.app.domain.BoardSeen.parse(prefs.getString("board_seen", null))
        set(v) = prefs.edit { putString("board_seen", v?.toString()) }

    private companion object {
        const val KEY = "profile_v1"
    }
}
