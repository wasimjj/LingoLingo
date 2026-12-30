package com.multilingo.app.data.records

import android.content.Context
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import org.json.JSONObject

/** The same database as Android's SqliteRecordStore. Used from one background thread at a time. */
class SqliteRecordStore(context: Context) : RecordStore {
    private val db by lazy {
        BundledSQLiteDriver().open(context.filesDir.path + "/multilingo.db").apply {
            execSQL("PRAGMA journal_mode=WAL")
            execSQL("CREATE TABLE IF NOT EXISTS record (kind TEXT NOT NULL, key TEXT NOT NULL, data TEXT NOT NULL, deleted INTEGER NOT NULL, " +
                "ts INTEGER NOT NULL, dirty INTEGER NOT NULL, PRIMARY KEY(kind, key))")
            execSQL("CREATE INDEX IF NOT EXISTS record_dirty ON record(dirty)")
            execSQL("CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
        }
    }

    private fun <T> run(sql: String, vararg args: Any, read: (SQLiteStatement) -> T): T {
        val s = db.prepare(sql)
        try {
            args.forEachIndexed { i, a -> if (a is Long) s.bindLong(i + 1, a) else s.bindText(i + 1, a as String) }
            return read(s)
        } finally { s.close() }
    }
    private fun change(sql: String, vararg args: Any) { run(sql, *args) { it.step() } }
    private fun query(where: String, vararg args: Any): List<Record> = run("SELECT kind,key,data,deleted,ts,dirty FROM record $where", *args) { s ->
        buildList {
            while (s.step()) add(Record(s.getText(0), s.getText(1), runCatching { JSONObject(s.getText(2)) }.getOrDefault(JSONObject()),
                s.getLong(3) != 0L, s.getLong(4), s.getLong(5) != 0L))
        }
    }

    override fun get(kind: String, key: String) = query("WHERE kind=? AND key=?", kind, key).firstOrNull()
    override fun all(kind: String, includeDeleted: Boolean) = query("WHERE kind=?" + if (includeDeleted) "" else " AND deleted=0", kind)
    override fun everything() = query("")
    override fun dirty(limit: Int) = query("WHERE dirty=1 LIMIT $limit")
    override fun put(record: Record) = change("INSERT OR REPLACE INTO record(kind,key,data,deleted,ts,dirty) VALUES(?,?,?,?,?,?)",
        record.kind, record.key, record.data.toString(), if (record.deleted) 1L else 0L, record.ts, if (record.dirty) 1L else 0L)

    private var depth = 0
    override fun atomically(block: () -> Unit) {
        if (depth > 0) return block()
        db.execSQL("BEGIN IMMEDIATE"); depth++
        try { block(); db.execSQL("COMMIT") } catch (e: Throwable) { runCatching { db.execSQL("ROLLBACK") }; throw e } finally { depth-- }
    }

    override fun markClean(sent: List<Record>) = atomically { for (s in sent) change("UPDATE record SET dirty=0 WHERE kind=? AND key=? AND ts=?", s.kind, s.key, s.ts) }
    override fun cursor(): Long = run("SELECT v FROM meta WHERE k='cursor'") { if (it.step()) it.getText(0).toLong() else 0L }
    override fun setCursor(seq: Long) = change("INSERT OR REPLACE INTO meta(k,v) VALUES('cursor',?)", seq.toString())
    override fun clear() { db.execSQL("DELETE FROM record"); db.execSQL("DELETE FROM meta") }
}
