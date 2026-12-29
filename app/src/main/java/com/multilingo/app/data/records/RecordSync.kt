package com.multilingo.app.data.records
import com.multilingo.app.i18n.UiText

import com.multilingo.app.net.ApiClient
import com.multilingo.app.net.ApiResult
import org.json.JSONArray
import org.json.JSONObject

sealed interface RecordSyncResult {
    data class Done(val pushed: Int, val pulled: Int) : RecordSyncResult
    data class Failed(val message: UiText, val offline: Boolean) : RecordSyncResult
}

/**
 * Push local changes, then pull remote ones, repeating until the server has nothing more.
 * Remote changes are applied with the same rule as the server (newer timestamp wins), and never
 * overwrite a local change that is newer and not yet pushed.
 */
class RecordSync(private val api: ApiClient, private val store: RecordStore) {
    /** The server's clock at the last sync (0 before any): a floor for "now", so boosts keep time even on a wrong phone clock. */
    @Volatile var serverTime: Long = 0L
        private set

    /** Applies one answer from the server. A cached store saves it as a single unit and keeps other writers out meanwhile. */
    private fun <T> together(block: () -> T): T = (store as? CachedRecordStore)?.batch(block) ?: block()

    suspend fun sync(): RecordSyncResult {
        var pushed = 0
        var pulled = 0
        repeat(20) { // bounded: each round sends ≤500 and receives ≤1000 records
            val outgoing = store.dirty(500)
            val body = JSONArray().apply {
                outgoing.forEach { r ->
                    put(JSONObject().put("kind", r.kind).put("key", r.key).put("data", r.data).put("deleted", r.deleted).put("ts", r.ts))
                }
            }
            when (val res = api.syncRecords(store.cursor(), body)) {
                is ApiResult.Offline -> return RecordSyncResult.Failed(res.message, offline = true)
                is ApiResult.Failure -> return RecordSyncResult.Failed(res.message, offline = false)
                is ApiResult.Ok -> {
                    val changes = res.value.optJSONArray("changes") ?: JSONArray()
                    serverTime = maxOf(serverTime, res.value.optLong("server_time"))
                    together {
                        store.markClean(outgoing)
                        pushed += outgoing.size
                        for (i in 0 until changes.length()) {
                            val c = changes.getJSONObject(i)
                            if (applyRemote(c)) pulled++
                        }
                        store.setCursor(res.value.optLong("seq", store.cursor()))
                    }
                    if (!res.value.optBoolean("more") && store.dirty(1).isEmpty()) return RecordSyncResult.Done(pushed, pulled)
                }
            }
        }
        return RecordSyncResult.Done(pushed, pulled)
    }

    fun applyRemote(c: JSONObject): Boolean = store.applyRemote(c)
}

/** One change from elsewhere, by the rules of [RecordSync]. Returns true if it was stored. */
internal fun RecordStore.applyRemote(c: JSONObject): Boolean {
    val store = this
    val kind = c.getString("kind")
    val key = c.getString("key")
    val ts = c.getLong("ts")
    val local = store.get(kind, key)
    val remoteData = c.optJSONObject("data") ?: JSONObject()
    if (local != null && !local.deleted && !c.optBoolean("deleted") && RecordMerge.isMerged(kind)) {
        val merged = if (ts >= local.ts) RecordMerge.merge(kind, local.data, remoteData) else RecordMerge.merge(kind, remoteData, local.data)
        if (RecordMerge.same(merged, local.data)) {
            // Nothing new for us; if we hold better values than the server, make sure they get pushed.
            if (!RecordMerge.same(merged, remoteData) && !local.dirty) store.put(local.copy(dirty = true))
            return false
        }
        store.put(Record(kind, key, merged, false, maxOf(local.ts, ts), dirty = !RecordMerge.same(merged, remoteData)))
        return true
    }
    if (local != null) {
        if (kind == "xp") return false // append-only
        if (local.ts > ts) return false // our newer change will be pushed
        if (local.ts == ts && !local.dirty) return false // already have it
    }
    store.put(Record(kind, key, c.optJSONObject("data") ?: JSONObject(), c.optBoolean("deleted"), ts, dirty = false))
    return true
}
