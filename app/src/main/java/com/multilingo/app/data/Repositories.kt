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

    private companion object {
        const val KEY = "profile_v1"
    }
}
