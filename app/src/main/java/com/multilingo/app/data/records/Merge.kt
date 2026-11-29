package com.multilingo.app.data.records

import org.json.JSONObject

/**
 * Progress that must never go backwards is merged field by field, not replaced by the newest write.
 * Mirrors server/multilingo_server/api/sync.py (merge_data); keep both in step.
 */
object RecordMerge {
    private val maxFields = mapOf("lesson" to listOf("n", "best"), "level_test" to listOf("best"), "scenario" to listOf("best", "stars", "runs"),
        "enrollment" to listOf("start"))
    private val orFields = mapOf("lesson" to listOf("checkpoint", "migrated"), "level_test" to listOf("passed"))
    private val latestFields = mapOf("lesson" to listOf("last"))

    fun isMerged(kind: String) = kind in maxFields || kind == "achievement"

    /** [old] and [new] by timestamp: fields without a rule take the value of [new]. */
    fun merge(kind: String, old: JSONObject, new: JSONObject): JSONObject {
        if (kind == "achievement") {
            return if (old.optString("at", "~") <= new.optString("at", "~")) old else new // earliest unlock
        }
        val max = maxFields[kind] ?: return new
        val out = JSONObject(old.toString())
        new.keys().forEach { out.put(it, new.get(it)) }
        for (f in max) if (old.has(f) || new.has(f)) out.put(f, maxOf(old.optInt(f), new.optInt(f)))
        for (f in orFields[kind].orEmpty()) if (old.has(f) || new.has(f)) out.put(f, old.optBoolean(f) || new.optBoolean(f))
        for (f in latestFields[kind].orEmpty()) if (old.has(f) || new.has(f)) out.put(f, maxOf(old.optString(f), new.optString(f)))
        return out
    }

    /** Value equality (Android's org.json has no `similar`). Records are flat, so string forms suffice. */
    fun same(a: JSONObject, b: JSONObject): Boolean {
        val ka = a.keys().asSequence().toSet()
        if (ka != b.keys().asSequence().toSet()) return false
        return ka.all { a.opt(it).toString() == b.opt(it).toString() }
    }
}
