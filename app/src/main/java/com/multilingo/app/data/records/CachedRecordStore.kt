package com.multilingo.app.data.records

import java.util.TreeMap
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Keeps every record in memory, so reads never touch the disk, and saves changes on one background thread in exactly the
 * order they were made. The stored format is unchanged: [disk] holds the same rows as before.
 *
 * - [load] reads the rows once. Call it from a background thread before first use (any earlier call waits for it).
 * - [batch] saves a group of changes in one transaction: after a crash either all or none of them exist.
 * - [flush] waits until everything written so far is on disk. Use it before telling the learner something is saved.
 */
class CachedRecordStore(
    private val disk: RecordStore,
    private val writer: ExecutorService = Executors.newSingleThreadExecutor { Thread(it, "records") },
) : RecordStore {
    private val rows = HashMap<String, TreeMap<String, Record>>() // key order, as SQLite returns rows
    private var seq = 0L
    private var loaded = false
    private var group: ArrayList<(RecordStore) -> Unit>? = null

    @Synchronized fun load() {
        if (loaded) return
        for (r in disk.everything()) kind(r.kind)[r.key] = r
        seq = disk.cursor()
        loaded = true
    }

    private fun kind(kind: String) = rows.getOrPut(kind) { TreeMap() }

    private fun save(op: (RecordStore) -> Unit) {
        group?.let { it.add(op); return }
        writer.execute { op(disk) }
    }

    /** Runs [block] with the store locked, then saves all its changes together. */
    @Synchronized fun <T> batch(block: () -> T): T {
        load()
        if (group != null) return block()
        val ops = ArrayList<(RecordStore) -> Unit>()
        group = ops
        try {
            return block()
        } finally {
            group = null
            if (ops.isNotEmpty()) writer.execute { disk.atomically { ops.forEach { it(disk) } } }
        }
    }

    /** After signing in: this account may lack what an earlier one already had, so everything is offered again. */
    fun offerAll() = batch { for (r in everything()) if (!r.dirty) put(r.copy(dirty = true)); setCursor(0) }

    fun flush() { writer.submit(Callable { }).get() }

    @Synchronized override fun get(kind: String, key: String): Record? { load(); return rows[kind]?.get(key) }

    @Synchronized override fun all(kind: String, includeDeleted: Boolean): List<Record> {
        load()
        return rows[kind]?.values?.filter { includeDeleted || !it.deleted }.orEmpty()
    }

    @Synchronized override fun everything(): List<Record> { load(); return rows.values.flatMap { it.values } }

    @Synchronized override fun put(record: Record) {
        load()
        kind(record.kind)[record.key] = record
        save { it.put(record) }
    }

    @Synchronized override fun dirty(limit: Int): List<Record> {
        load()
        return rows.values.asSequence().flatMap { it.values.asSequence() }.filter { it.dirty }.take(limit).toList()
    }

    @Synchronized override fun markClean(sent: List<Record>) {
        load()
        for (s in sent) rows[s.kind]?.let { m -> m[s.key]?.let { if (it.ts == s.ts) m[s.key] = it.copy(dirty = false) } }
        save { it.markClean(sent) }
    }

    @Synchronized override fun cursor(): Long { load(); return seq }
    @Synchronized override fun setCursor(seq: Long) { load(); this.seq = seq; save { it.setCursor(seq) } }
    @Synchronized override fun clear() { load(); rows.clear(); seq = 0; save { it.clear() } }
}
