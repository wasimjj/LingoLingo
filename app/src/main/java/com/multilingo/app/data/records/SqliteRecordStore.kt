package com.multilingo.app.data.records

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import org.json.JSONObject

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
