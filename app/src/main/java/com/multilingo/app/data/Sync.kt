package com.multilingo.app.data

import android.content.Context
import androidx.core.content.edit
import com.multilingo.app.net.ApiClient
import com.multilingo.app.net.ApiResult
import com.multilingo.app.net.Session
import com.multilingo.app.net.TokenStore
import org.json.JSONObject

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

sealed interface SyncOutcome {
    data class Synced(val profile: UserProfile, val version: Int) : SyncOutcome
    data class Failed(val message: String, val offline: Boolean) : SyncOutcome
}

/** Pull, merge, push with optimistic concurrency; retries a few times if another device writes meanwhile. */
class ProgressSync(private val api: ApiClient) {
    suspend fun sync(local: UserProfile): SyncOutcome {
        val remote = when (val r = api.getProgress()) {
            is ApiResult.Ok -> r.value
            is ApiResult.Failure -> return SyncOutcome.Failed(r.message, offline = false)
            is ApiResult.Offline -> return SyncOutcome.Failed(r.message, offline = true)
        }
        var base = remote.version
        var merged = if (remote.version > 0 && remote.schema == SCHEMA) ProfileMerge.merge(local, ProfileCodec.decode(remote.data.toString())) else local
        repeat(3) {
            when (val put = api.putProgress(base, SCHEMA, JSONObject(ProfileCodec.encode(merged)))) {
                is ApiResult.Ok -> return SyncOutcome.Synced(merged, put.value.version)
                is ApiResult.Offline -> return SyncOutcome.Failed(put.message, offline = true)
                is ApiResult.Failure -> {
                    val body = put.body
                    if (put.status != 409 || body == null) return SyncOutcome.Failed(put.message, offline = false)
                    base = body.optInt("version")
                    body.optJSONObject("data")?.let { merged = ProfileMerge.merge(merged, ProfileCodec.decode(it.toString())) }
                }
            }
        }
        return SyncOutcome.Failed("Progress is changing on another device. Try again.", offline = false)
    }

    companion object {
        const val SCHEMA = "profile_v1"
    }
}
