package com.multilingo.app.net
import com.multilingo.app.i18n.UiText
import com.multilingo.app.R
import com.multilingo.app.domain.Board
import com.multilingo.app.domain.BoardRow

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.time.LocalDate

/** Result of a server call. Messages are safe to show to the learner. */
sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Failure(val status: Int, val message: UiText, val body: JSONObject? = null) : ApiResult<Nothing>
    /** No connection, timeout or server not running. */
    data class Offline(val message: UiText) : ApiResult<Nothing>
}

data class Session(val accountId: String, val email: String, val profileId: String, val profileName: String,
                   val accessToken: String, val refreshToken: String)

data class ServerStatus(val reachable: Boolean, val aiAvailable: Boolean, val aiProvider: String, val aiReason: String?)

data class Snapshot(val version: Int, val schema: String, val data: JSONObject)

/** Stores the refresh token; the access token lives only in memory. */
interface TokenStore {
    fun load(): Session?
    fun save(session: Session?)
}

/**
 * Minimal JSON-over-HTTP client for the MultiLingo API (no third-party HTTP library).
 * Retries an authenticated call once after refreshing an expired access token.
 */
class ApiClient(
    private val baseUrl: String,
    private val tokens: TokenStore,
    private val transport: Transport = HttpTransport(),
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()
    /** Our own server, which also has the tutor and the leaderboard; accounts on Firebase have neither. */
    val ownServer: Boolean get() = isConfigured && baseUrl != CloudTransport.BASE
    private val refreshLock = Mutex()

    @Volatile var session: Session? = tokens.load()
        private set

    fun interface Transport {
        /** Returns (status, body). Throws IOException when the server can't be reached. */
        fun send(method: String, url: String, body: String?, bearer: String?): Pair<Int, String>
    }

    suspend fun status(): ServerStatus = when (val r = call("GET", "/health")) {
        is ApiResult.Ok -> {
            val ai = r.value.optJSONObject("ai") ?: JSONObject()
            ServerStatus(true, ai.optBoolean("available"), ai.optString("provider", "none"), ai.optString("reason").ifBlank { null })
        }
        else -> ServerStatus(false, false, "none", null)
    }

    suspend fun register(email: String, password: String, name: String, nativeLang: String): ApiResult<Session> =
        authCall("/v1/auth/register", JSONObject().put("email", email).put("password", password)
            .put("display_name", name).put("native_lang", nativeLang))

    suspend fun login(email: String, password: String): ApiResult<Session> =
        authCall("/v1/auth/login", JSONObject().put("email", email).put("password", password))

    suspend fun google(idToken: String, nativeLang: String): ApiResult<Session> =
        authCall("/v1/auth/google", JSONObject().put("id_token", idToken).put("native_lang", nativeLang))

    /** Sends an email with a link to choose a new password. Only accounts on Firebase have it. */
    suspend fun forgot(email: String): ApiResult<JSONObject> = call("POST", "/v1/auth/forgot", JSONObject().put("email", email))

    suspend fun logout() {
        val s = session ?: return
        setSession(null)
        call("POST", "/v1/auth/logout", JSONObject().put("refresh_token", s.refreshToken)) // best effort
    }

    /** Deletes the account and everything the server keeps for it (server api/auth.py `DELETE /v1/me`); the session ends. */
    suspend fun deleteAccount(): ApiResult<JSONObject> =
        authed("DELETE", "/v1/me").also { if (it is ApiResult.Ok) setSession(null) }

    suspend fun getProgress(): ApiResult<Snapshot> {
        val pid = session?.profileId ?: return ApiResult.Failure(401, UiText.res(R.string.net_not_signed_in))
        return authed("GET", "/v1/profiles/$pid/progress").map(::snapshot)
    }

    /** Conflicts come back as Failure(409) with the server copy in [ApiResult.Failure.body]. */
    suspend fun putProgress(baseVersion: Int, schema: String, data: JSONObject): ApiResult<Snapshot> {
        val pid = session?.profileId ?: return ApiResult.Failure(401, UiText.res(R.string.net_not_signed_in))
        val body = JSONObject().put("base_version", baseVersion).put("schema", schema).put("data", data)
        return authed("PUT", "/v1/profiles/$pid/progress", body).map(::snapshot)
    }

    /** Granular progress sync (see server api/sync.py). */
    suspend fun syncRecords(since: Long, changes: JSONArray): ApiResult<JSONObject> {
        val pid = session?.profileId ?: return ApiResult.Failure(401, UiText.res(R.string.net_not_signed_in))
        return authed("POST", "/v1/profiles/$pid/sync", JSONObject().put("since", since).put("changes", changes))
    }

    /** This week's leaderboard; with [join], joins or leaves it first (see server api/leaderboard.py). */
    suspend fun board(join: Boolean? = null): ApiResult<Board> {
        val pid = session?.profileId ?: return ApiResult.Failure(401, UiText.res(R.string.net_not_signed_in))
        val r = if (join == null) authed("GET", "/v1/leaderboard/$pid") else authed("PUT", "/v1/leaderboard/$pid", JSONObject().put("joined", join))
        return when (r) {
            is ApiResult.Ok -> runCatching { parseBoard(r.value) }.fold({ ApiResult.Ok(it) }) { ApiResult.Failure(500, UiText.res(R.string.net_unexpected_response)) }
            is ApiResult.Failure -> r
            is ApiResult.Offline -> r
        }
    }

    /** Raw authenticated POST for feature endpoints (tutor, scenarios). */
    suspend fun postJson(path: String, body: JSONObject): ApiResult<JSONObject> = authed("POST", path, body)

    // --- internals --------------------------------------------------------------------------------

    private fun snapshot(o: JSONObject) = Snapshot(o.optInt("version"), o.optString("schema"), o.optJSONObject("data") ?: JSONObject())

    private suspend fun authCall(path: String, body: JSONObject): ApiResult<Session> =
        when (val r = call("POST", path, body)) {
            is ApiResult.Ok -> parseSession(r.value)?.let { setSession(it); ApiResult.Ok(it) }
                ?: ApiResult.Failure(500, UiText.res(R.string.net_unexpected_response))
            is ApiResult.Failure -> r
            is ApiResult.Offline -> r
        }

    private fun parseSession(o: JSONObject): Session? {
        val acct = o.optJSONObject("account") ?: return null
        val profile = acct.optJSONArray("profiles")?.optJSONObject(0) ?: return null
        return Session(acct.optString("id"), acct.optString("email"), profile.optString("id"),
            profile.optString("display_name"), o.optString("access_token"), o.optString("refresh_token"))
    }

    private fun setSession(s: Session?) {
        session = s
        tokens.save(s)
    }

    private suspend fun authed(method: String, path: String, body: JSONObject? = null): ApiResult<JSONObject> {
        val before = session ?: return ApiResult.Failure(401, UiText.res(R.string.net_not_signed_in))
        val first = call(method, path, body, before.accessToken)
        if (first !is ApiResult.Failure || first.status != 401) return first
        if (!refresh(before)) return ApiResult.Failure(401, UiText.res(R.string.net_sign_in_again))
        return call(method, path, body, session?.accessToken)
    }

    private suspend fun refresh(stale: Session): Boolean = refreshLock.withLock {
        val current = session ?: return false
        if (current.accessToken != stale.accessToken) return true // another call already refreshed
        when (val r = call("POST", "/v1/auth/refresh", JSONObject().put("refresh_token", current.refreshToken))) {
            is ApiResult.Ok -> parseSession(r.value)?.let { setSession(it); true } ?: false
            is ApiResult.Failure -> { if (r.status == 401) setSession(null); false }
            is ApiResult.Offline -> false
        }
    }

    private suspend fun call(method: String, path: String, body: JSONObject? = null, bearer: String? = null): ApiResult<JSONObject> {
        if (!isConfigured) return ApiResult.Offline(UiText.res(R.string.net_not_configured))
        return withContext(Dispatchers.IO) {
            try {
                val (code, text) = transport.send(method, baseUrl.trimEnd('/') + path, body?.toString(), bearer)
                val json = text.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
                if (code in 200..299) ApiResult.Ok(json) else ApiResult.Failure(code, errorMessage(code, json), json)
            } catch (e: SocketTimeoutException) {
                ApiResult.Offline(UiText.res(R.string.net_timeout))
            } catch (e: IOException) {
                ApiResult.Offline(UiText.res(R.string.net_unreachable))
            }
        }
    }

    /** Server-written messages (validation, auth) are shown as sent; local fallbacks are resources. */
    private fun errorMessage(code: Int, json: JSONObject): UiText {
        when (val d = json.opt("detail")) {
            is String -> return UiText.Raw(d)
            is JSONArray -> d.optJSONObject(0)?.optString("msg")?.takeIf { it.isNotBlank() }?.let { return UiText.Raw(it.removePrefix("Value error, ")) }
        }
        return when (code) {
            429 -> UiText.res(R.string.net_rate_limited)
            in 500..599 -> UiText.res(R.string.net_server_error)
            else -> UiText.res(R.string.net_request_failed, code)
        }
    }
}

internal fun parseBoard(o: JSONObject): Board {
    val rows = o.getJSONArray("rows")
    return Board(o.getBoolean("joined"), LocalDate.parse(o.getString("week_start")), LocalDate.parse(o.getString("week_end")),
        if (o.isNull("to_next")) null else o.getInt("to_next"),
        (0 until rows.length()).map { rows.getJSONObject(it) }.map { BoardRow(it.getString("id"), it.getInt("rank"), it.getString("name"), it.getInt("xp"), it.getBoolean("me")) })
}

private inline fun <T, R> ApiResult<T>.map(f: (T) -> R): ApiResult<R> = when (this) {
    is ApiResult.Ok -> ApiResult.Ok(f(value))
    is ApiResult.Failure -> this
    is ApiResult.Offline -> this
}

class HttpTransport(private val connectTimeoutMs: Int = 5_000, private val readTimeoutMs: Int = 20_000) : ApiClient.Transport {
    override fun send(method: String, url: String, body: String?, bearer: String?): Pair<Int, String> {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.setRequestProperty("Accept", "application/json")
            bearer?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }
}
