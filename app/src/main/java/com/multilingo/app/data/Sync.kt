package com.multilingo.app.data

import android.content.Context
import androidx.core.content.edit
import com.multilingo.app.net.Session
import com.multilingo.app.net.TokenStore

/**
 * Keeps the signed-in session in app-private storage. The access token is short-lived (15 min);
 * the refresh token is rotated on every use and revoked server-side on sign-out.
 */
class PrefsTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("multilingo_account", Context.MODE_PRIVATE)

    override fun load(): Session? {
        val refresh = prefs.getString("refresh", null) ?: return null
        return Session(
            accountId = prefs.getString("account", "") ?: "",
            email = prefs.getString("email", "") ?: "",
            profileId = prefs.getString("profile", "") ?: "",
            profileName = prefs.getString("name", "") ?: "",
            accessToken = "", // forces a refresh on first use
            refreshToken = refresh,
        ).takeIf { it.profileId.isNotBlank() }
    }

    override fun save(session: Session?) = prefs.edit {
        if (session == null) clear()
        else putString("account", session.accountId).putString("email", session.email).putString("profile", session.profileId)
            .putString("name", session.profileName).putString("refresh", session.refreshToken)
    }

    var lastSyncedVersion: Int
        get() = prefs.getInt("synced_version", 0)
        set(v) = prefs.edit { putInt("synced_version", v) }

    var lastSyncedAt: Long
        get() = prefs.getLong("synced_at", 0L)
        set(v) = prefs.edit { putLong("synced_at", v) }
}
