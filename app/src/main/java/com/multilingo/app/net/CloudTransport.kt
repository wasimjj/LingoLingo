package com.multilingo.app.net

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.applyRemote
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.Base64
import java.util.UUID

/**
 * Accounts on Firebase's free plan, until there is a server of our own: answers [ApiClient]'s calls the way that server does (server/api/auth.py, sync.py).
 * Every sync adds one entry { at, c: "[changes]" } to the learner's log. The website shares the accounts and the log (web/js/cloud.js): change both.
 * The key is public by design; deploy/firestore.rules protect the data.
 */
class CloudTransport(private val key: String, project: String, private val http: ApiClient.Transport = HttpTransport(),
                     private val now: () -> Long = System::currentTimeMillis) : ApiClient.Transport {
    private val docs = "projects/$project/databases/(default)/documents"

    private class Refused(val status: Int, val why: String) : Exception()

    override fun send(method: String, url: String, body: String?, bearer: String?): Pair<Int, String> {
        val path = url.removePrefix(BASE)
        val o = body?.let(::JSONObject) ?: JSONObject()
        return try {
            200 to when {
                path == "/v1/auth/register" -> session(login("signUp", credentials(o).put("displayName", o.optString("display_name"))), o.optString("display_name"))
                path == "/v1/auth/login" -> session(login("signInWithPassword", credentials(o)))
                path == "/v1/auth/google" -> session(login("signInWithIdp", JSONObject().put("requestUri", "http://localhost").put("returnSecureToken", true)
                    .put("postBody", "id_token=" + URLEncoder.encode(o.getString("id_token"), "UTF-8") + "&providerId=google.com")))
                path == "/v1/auth/refresh" -> session(renew(o.getString("refresh_token")))
                path == "/v1/auth/forgot" -> login("sendOobCode", JSONObject().put("requestType", "PASSWORD_RESET").put("email", o.getString("email")))
                path == "/v1/auth/logout" -> JSONObject() // nothing to end there
                path == "/v1/me" && method == "DELETE" -> erase(signedIn(bearer))
                path.startsWith("/v1/profiles/") && path.endsWith("/sync") -> sync(signedIn(bearer), o)
                path == "/health" -> JSONObject()
                else -> throw Refused(404, "Not found")
            }.toString()
        } catch (e: Refused) {
            e.status to JSONObject().put("detail", e.why).toString()
        } catch (_: JSONException) {
            502 to "" // an answer that isn't Firebase's, such as a hotel's login page
        }
    }

    // --- accounts ---

    private fun login(what: String, body: JSONObject) = call("https://identitytoolkit.googleapis.com/v1/accounts:$what?key=$key", body)
    private fun credentials(o: JSONObject) = JSONObject().put("email", o.getString("email")).put("password", o.getString("password")).put("returnSecureToken", true)
    private fun renew(refresh: String): JSONObject = try {
        call("https://securetoken.googleapis.com/v1/token?key=$key", JSONObject().put("grant_type", "refresh_token").put("refresh_token", refresh))
    } catch (e: Refused) {
        throw if (e.status == 400) Refused(401, e.why) else e // withdrawn or deleted: sign in again
    }

    private fun session(o: JSONObject, name: String = ""): JSONObject {
        val token = o.optString("idToken").ifEmpty { o.optString("id_token") }
        if (token.isEmpty()) throw Refused(409, "This email already has an account with a password. Sign in with the password.")
        val who = claims(token)
        val id = who.getString("user_id")
        val email = who.optString("email")
        val shown = who.optString("name").ifEmpty { o.optString("displayName") }.ifEmpty { name }.ifEmpty { email.substringBefore('@') }
        return JSONObject().put("access_token", token).put("refresh_token", o.optString("refreshToken").ifEmpty { o.optString("refresh_token") })
            .put("account", JSONObject().put("id", id).put("email", email)
                .put("profiles", JSONArray().put(JSONObject().put("id", id).put("display_name", shown))))
    }

    private fun claims(token: String) = JSONObject(String(Base64.getUrlDecoder().decode(token.split('.')[1]), Charsets.UTF_8))
    private fun signedIn(bearer: String?) = bearer?.ifEmpty { null } ?: throw Refused(401, "Please sign in again")

    private fun erase(token: String): JSONObject {
        // Firebase wants a sign-in from the last 5 minutes. Ask for it before anything is deleted.
        if (now() / 1000 - claims(token).getLong("auth_time") > 240) throw Refused(403, SIGN_IN_FIRST)
        entries(token, 0, "at") { page -> commit(token, JSONArray(page.map { JSONObject().put("delete", it.getString("name")) })) }
        return login("delete", JSONObject().put("idToken", token))
    }

    // --- progress ---

    private fun sync(token: String, o: JSONObject): JSONObject {
        val since = o.getLong("since")
        val changes = o.getJSONArray("changes").let { a -> List(a.length(), a::getJSONObject) }
        val there = InMemoryRecordStore() // what the account has: all entries together, by the usual rules
        var seq = since
        var time = entries(token, maxOf(0, since - OVERLAP), "at", "c") { page ->
            for (d in page) {
                val f = d.getJSONObject("fields")
                val c = JSONArray(f.getJSONObject("c").getString("stringValue"))
                for (i in 0 until c.length()) there.applyRemote(c.getJSONObject(i))
                seq = maxOf(seq, millis(f.getJSONObject("at").getString("timestampValue")))
            }
        }
        val known = there.everything().map { it.kind to it.key }.toSet()
        // Send only what the account doesn't have yet, in entries the rules accept.
        val writes = JSONArray()
        val entry = StringBuilder()
        fun close() {
            if (entry.isEmpty()) return
            writes.put(JSONObject()
                .put("update", JSONObject().put("name", "$docs/u/${uid(token)}/log/${UUID.randomUUID()}")
                    .put("fields", JSONObject().put("c", JSONObject().put("stringValue", "[$entry]"))))
                .put("updateTransforms", JSONArray().put(JSONObject().put("fieldPath", "at").put("setToServerValue", "REQUEST_TIME")))
                .put("currentDocument", JSONObject().put("exists", false)))
            entry.clear()
        }
        for (c in changes) if (there.applyRemote(c)) {
            val text = c.toString()
            if (entry.length + text.length > ENTRY) close()
            if (entry.isNotEmpty()) entry.append(',')
            entry.append(text)
        }
        close()
        if (writes.length() > 0) time = maxOf(time, millis(commit(token, writes).getString("commitTime")))
        val out = JSONArray()
        for ((kind, k) in known) there.get(kind, k)?.let {
            out.put(JSONObject().put("kind", kind).put("key", k).put("data", it.data).put("deleted", it.deleted).put("ts", it.ts))
        }
        return JSONObject().put("seq", seq).put("changes", out).put("more", false).put("server_time", time)
    }

    private fun uid(token: String) = claims(token).getString("user_id")
    private fun millis(at: String) = Instant.parse(at).toEpochMilli()

    /** The log from [since] on, oldest first, page by page. Returns the server's clock. */
    private fun entries(token: String, since: Long, vararg fields: String, each: (List<JSONObject>) -> Unit): Long {
        var last: JSONObject? = null
        var time = 0L
        while (true) {
            fun field(name: String) = JSONObject().put("fieldPath", name)
            val query = JSONObject().put("select", JSONObject().put("fields", JSONArray(fields.map(::field))))
                .put("from", JSONArray().put(JSONObject().put("collectionId", "log")))
                .put("where", JSONObject().put("fieldFilter", JSONObject().put("field", field("at")).put("op", "GREATER_THAN_OR_EQUAL")
                    .put("value", JSONObject().put("timestampValue", Instant.ofEpochMilli(since).toString()))))
                .put("orderBy", JSONArray(listOf("at", "__name__").map { JSONObject().put("field", field(it)) })).put("limit", PAGE)
            last?.let {
                query.put("startAt", JSONObject().put("before", false).put("values", JSONArray().put(it.getJSONObject("fields").getJSONObject("at"))
                    .put(JSONObject().put("referenceValue", it.getString("name")))))
            }
            val rows = JSONArray(post("https://firestore.googleapis.com/v1/$docs/u/${uid(token)}:runQuery", JSONObject().put("structuredQuery", query), token))
            val page = ArrayList<JSONObject>()
            for (i in 0 until rows.length()) rows.getJSONObject(i).let { r ->
                r.optString("readTime").ifEmpty { null }?.let { time = maxOf(time, millis(it)) }
                r.optJSONObject("document")?.let(page::add)
            }
            if (page.isNotEmpty()) each(page)
            if (page.size < PAGE) return time
            last = page.last()
        }
    }

    private fun commit(token: String, writes: JSONArray) = JSONObject(post("https://firestore.googleapis.com/v1/$docs:commit", JSONObject().put("writes", writes), token))

    private fun call(url: String, body: JSONObject) = JSONObject(post(url, body, null))
    private fun post(url: String, body: JSONObject, token: String?): String {
        val (status, text) = http.send("POST", url, body.toString(), token)
        if (status in 200..299) return text
        val error = runCatching { if (text.trimStart().startsWith("[")) JSONArray(text).getJSONObject(0) else JSONObject(text) }.getOrNull()?.optJSONObject("error")
        val code = error?.optString("message").orEmpty().substringBefore(' ')
        throw Refused(status, WHY[code] ?: WHY[error?.optString("status")] ?: "Something went wrong. Try again later.")
    }

    companion object {
        /** API_BASE_URL of a build whose accounts are on Firebase. */
        const val BASE = "firebase"
        private const val PAGE = 100
        private const val ENTRY = 150_000
        /** Read the last minute again: entries can become visible slightly out of order, and applying one twice changes nothing. */
        private const val OVERLAP = 60_000L
        private const val WRONG = "Wrong email or password."
        private const val SIGN_IN_FIRST = "To delete your account, sign out, sign in again and press Delete account once more."
        private val WHY = mapOf(
            "EMAIL_EXISTS" to "This email already has an account. Sign in instead.", "INVALID_LOGIN_CREDENTIALS" to WRONG, "EMAIL_NOT_FOUND" to WRONG, "INVALID_PASSWORD" to WRONG,
            "INVALID_EMAIL" to "This email address isn't valid.", "WEAK_PASSWORD" to "Choose a longer password.", "USER_DISABLED" to "This account is switched off.",
            "TOO_MANY_ATTEMPTS_TRY_LATER" to "Too many attempts. Wait a few minutes and try again.", "CREDENTIAL_TOO_OLD_LOGIN_AGAIN" to SIGN_IN_FIRST,
            "RESOURCE_EXHAUSTED" to "Syncing is resting until tomorrow. Your progress is safe on this phone.",
        )
    }
}
