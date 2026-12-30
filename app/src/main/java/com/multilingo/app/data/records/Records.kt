package com.multilingo.app.data.records

import org.json.JSONObject

/**
 * One granular progress record (mirrors the server's progress_record). Kinds:
 * lesson, level_test, xp, srs, mistake, achievement, scenario, pref, enrollment.
 * [dirty] = changed locally and not yet acknowledged by the server.
 */
data class Record(
    val kind: String,
    val key: String,
    val data: JSONObject,
    val deleted: Boolean,
    val ts: Long,
    val dirty: Boolean,
)

/** Local record storage. Implementations must be safe to call from one background thread at a time. */
interface RecordStore {
    fun get(kind: String, key: String): Record?
    fun all(kind: String, includeDeleted: Boolean = false): List<Record>
    fun put(record: Record)
    fun dirty(limit: Int = 500): List<Record>
    /** Marks records clean only if they haven't changed since they were sent. */
    fun markClean(sent: List<Record>)
    fun cursor(): Long
    fun setCursor(seq: Long)
    fun clear()
    /** Every row of every kind, deleted ones included. */
    fun everything(): List<Record>
    /** Runs [block] as one unit: after a crash, all of its changes exist or none do. */
    fun atomically(block: () -> Unit) = block()
}

class InMemoryRecordStore : RecordStore {
    private val rows = LinkedHashMap<Pair<String, String>, Record>()
    private var seq = 0L
    override fun get(kind: String, key: String) = synchronized(this) { rows[kind to key] }
    override fun all(kind: String, includeDeleted: Boolean) = synchronized(this) {
        rows.values.filter { it.kind == kind && (includeDeleted || !it.deleted) }
    }
    override fun put(record: Record): Unit = synchronized(this) { rows[record.kind to record.key] = record }
    override fun dirty(limit: Int) = synchronized(this) { rows.values.filter { it.dirty }.take(limit) }
    override fun markClean(sent: List<Record>) {
        synchronized(this) {
            for (s in sent) rows[s.kind to s.key]?.let { if (it.ts == s.ts) rows[s.kind to s.key] = it.copy(dirty = false) }
        }
    }
    override fun cursor() = synchronized(this) { seq }
    override fun setCursor(seq: Long): Unit = synchronized(this) { this.seq = seq }
    override fun clear(): Unit = synchronized(this) { rows.clear(); seq = 0 }
    override fun everything() = synchronized(this) { rows.values.toList() }
}
