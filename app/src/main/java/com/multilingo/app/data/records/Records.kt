package com.multilingo.app.data.records

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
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
    @Synchronized override fun get(kind: String, key: String) = rows[kind to key]
    @Synchronized override fun all(kind: String, includeDeleted: Boolean) =
        rows.values.filter { it.kind == kind && (includeDeleted || !it.deleted) }
    @Synchronized override fun put(record: Record) { rows[record.kind to record.key] = record }
    @Synchronized override fun dirty(limit: Int) = rows.values.filter { it.dirty }.take(limit)
    @Synchronized override fun markClean(sent: List<Record>) {
        for (s in sent) rows[s.kind to s.key]?.let { if (it.ts == s.ts) rows[s.kind to s.key] = it.copy(dirty = false) }
    }
    @Synchronized override fun cursor() = seq
    @Synchronized override fun setCursor(seq: Long) { this.seq = seq }
    @Synchronized override fun clear() { rows.clear(); seq = 0 }
    @Synchronized override fun everything() = rows.values.toList()
}

/** SQLite implementation using the platform database (no extra libraries). */
class SqliteRecordStore(context: Context) : RecordStore {
    private val helper = object : SQLiteOpenHelper(context, "multilingo.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE record (kind TEXT NOT NULL, key TEXT NOT NULL, data TEXT NOT NULL, deleted INTEGER NOT NULL, " +
                    "ts INTEGER NOT NULL, dirty INTEGER NOT NULL, PRIMARY KEY(kind, key))",
            )
            db.execSQL("CREATE INDEX record_dirty ON record(dirty)")
            db.execSQL("CREATE TABLE meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    }
    private val db get() = helper.writableDatabase

    private fun row(c: android.database.Cursor) = Record(
        kind = c.getString(0), key = c.getString(1), data = runCatching { JSONObject(c.getString(2)) }.getOrDefault(JSONObject()),
        deleted = c.getInt(3) != 0, ts = c.getLong(4), dirty = c.getInt(5) != 0,
    )

    private fun query(sql: String, vararg args: String): List<Record> =
        db.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(row(c)) } }

    override fun get(kind: String, key: String) =
        query("SELECT kind,key,data,deleted,ts,dirty FROM record WHERE kind=? AND key=?", kind, key).firstOrNull()

    override fun all(kind: String, includeDeleted: Boolean) =
        query("SELECT kind,key,data,deleted,ts,dirty FROM record WHERE kind=?" + if (includeDeleted) "" else " AND deleted=0", kind)

    override fun put(record: Record) {
        db.insertWithOnConflict("record", null, ContentValues().apply {
            put("kind", record.kind); put("key", record.key); put("data", record.data.toString())
            put("deleted", if (record.deleted) 1 else 0); put("ts", record.ts); put("dirty", if (record.dirty) 1 else 0)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun everything() = query("SELECT kind,key,data,deleted,ts,dirty FROM record")

    override fun atomically(block: () -> Unit) = db.transaction { block() }

    override fun dirty(limit: Int) = query("SELECT kind,key,data,deleted,ts,dirty FROM record WHERE dirty=1 LIMIT $limit")

    override fun markClean(sent: List<Record>) {
        db.transaction {
            for (s in sent) execSQL("UPDATE record SET dirty=0 WHERE kind=? AND key=? AND ts=?", arrayOf(s.kind, s.key, s.ts))
        }
    }

    override fun cursor(): Long =
        db.rawQuery("SELECT v FROM meta WHERE k='cursor'", null).use { if (it.moveToFirst()) it.getString(0).toLong() else 0L }

    override fun setCursor(seq: Long) {
        db.insertWithOnConflict("meta", null, ContentValues().apply { put("k", "cursor"); put("v", seq.toString()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    override fun clear() {
        db.execSQL("DELETE FROM record")
        db.execSQL("DELETE FROM meta")
    }
}
