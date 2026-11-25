package com.multilingo.app.data.records

import com.multilingo.app.data.UserProfile
import org.json.JSONObject
import java.time.LocalDate

/** Old (M1, format 1) ids → new content ids, produced by tools/content/convert_v1.py. */
data class V1Map(val lessons: Map<String, String>, val items: Map<String, String>) {
    companion object {
        fun parse(json: String): V1Map {
            val o = JSONObject(json)
            fun JSONObject?.toMap(): Map<String, String> = this?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } } ?: emptyMap()
            return V1Map(o.optJSONObject("lessons").toMap(), o.optJSONObject("items").toMap())
        }
    }
}

/**
 * One-time move of an M1 saved profile into granular records. Idempotent: XP events use deterministic
 * keys and the migration marks itself done, so running it twice changes nothing.
 * The old SharedPreferences document is left in place as a backup.
 */
object LegacyMigration {
    const val DONE_PREF = "migrated_v1"

    fun migrate(profile: UserProfile, maps: Map<String, V1Map>, repo: ProgressRepo, store: RecordStore, now: Long) {
        if (repo.pref(DONE_PREF) != null || !profile.onboarded) return
        fun put(kind: String, key: String, data: JSONObject) = store.put(Record(kind, key, data, false, now, dirty = true))

        for ((courseId, cp) in profile.courses) {
            val map = maps[courseId]
            cp.lessons.forEach { (oldId, rec) ->
                val newId = map?.lessons?.get(oldId) ?: return@forEach
                put("lesson", "$courseId|$newId", JSONObject().put("n", rec.timesCompleted).put("best", rec.bestAccuracy).put("migrated", true))
            }
            val active = courseId == profile.activeCourseId
            put("enrollment", courseId, JSONObject().put("explain", profile.languages.translationLang.takeIf { it != courseId } ?: "en")
                .put("start", if (map?.lessons.isNullOrEmpty()) 1 else cp.startUnit + 1).put("active", active))
        }
        // XP: the per-day log (last 90 days) plus one event for anything older, so the total is kept.
        var logged = 0
        profile.xpByDay.forEach { (day, xp) ->
            put("xp", "legacy|$day", JSONObject().put("xp", xp).put("day", day.toString()).put("source", "legacy"))
            logged += xp
        }
        val older = profile.totalXp - logged
        if (older > 0) {
            // Far enough back that it can never join (or fake) the current streak.
            val day = (profile.xpByDay.keys.minOrNull() ?: LocalDate.ofEpochDay(now / 86_400_000)).minusDays(400)
            put("xp", "legacy|older", JSONObject().put("xp", older).put("day", day.toString()).put("source", "legacy"))
        }
        for (m in profile.mistakes) {
            val newId = maps[m.courseId]?.items?.get(m.ref.key) ?: continue
            put("mistake", "${m.courseId}|$newId", JSONObject().put("count", m.count)
                .put("last", LocalDate.ofEpochDay(m.lastMissedEpochDay).toString()).put("skill", "vocabulary"))
        }
        put("pref", "profile", JSONObject().put("name", profile.name).put("onboarded", true).put("active_course", profile.activeCourseId ?: ""))
        repo.setPref(DONE_PREF, JSONObject().put("at", now))
    }
}
