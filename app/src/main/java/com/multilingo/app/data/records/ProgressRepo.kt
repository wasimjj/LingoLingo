package com.multilingo.app.data.records

import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.SrsCard
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.StreakState
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

/** A mistake in the notebook, by stable content id. */
data class MistakeEntry(val courseId: String, val itemId: String, val count: Int, val lastDay: LocalDate, val skill: String)

data class ScenarioRecord(val courseId: String, val scenarioId: String, val best: Int, val stars: Int)

data class Enrollment(val courseId: String, val explainLang: String, val startLevel: Int, val active: Boolean)

/**
 * Typed access to granular progress records. Every write is a small record that syncs on its own,
 * so two devices can never overwrite each other's lessons, XP or mistake deletions.
 * Totals (XP, streak, stats) are always derived from records, never stored.
 */
class ProgressRepo(
    private val store: RecordStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = LocalDate::now,
) {
    private fun write(kind: String, key: String, data: JSONObject, deleted: Boolean = false) =
        store.put(Record(kind, key, data, deleted, nextTs(kind, key), dirty = true))

    /** Timestamps strictly increase per record, even if the clock goes backwards. */
    private fun nextTs(kind: String, key: String): Long = maxOf(clock(), (store.get(kind, key)?.ts ?: 0L) + 1)

    // --- writes -------------------------------------------------------------------------------------

    fun completeLesson(courseId: String, lessonId: String, accuracy: Int) {
        val key = "$courseId|$lessonId"
        val old = store.get("lesson", key)?.data
        write("lesson", key, JSONObject().put("n", (old?.optInt("n") ?: 0) + 1).put("best", maxOf(old?.optInt("best") ?: 0, accuracy))
            .put("last", today().toString()))
    }

    fun passLevelTest(courseId: String, level: Int, accuracy: Int) {
        val key = "$courseId|$level"
        val best = maxOf(store.get("level_test", key)?.data?.optInt("best") ?: 0, accuracy)
        write("level_test", key, JSONObject().put("passed", true).put("best", best))
    }

    /** XP is an append-only event log; each award has a unique key. */
    fun addXp(courseId: String, xp: Int, source: String, day: LocalDate = today()): String {
        val key = UUID.randomUUID().toString()
        write("xp", key, JSONObject().put("xp", xp).put("day", day.toString()).put("source", source).put("course", courseId))
        return key
    }

    fun recordMistake(courseId: String, itemId: String, skill: String) {
        val key = "$courseId|$itemId"
        val old = store.get("mistake", key)?.takeIf { !it.deleted }?.data
        write("mistake", key, JSONObject().put("count", (old?.optInt("count") ?: 0) + 1).put("last", today().toString()).put("skill", skill))
    }

    /** Removing a mistake writes a tombstone, so the deletion reaches every device. */
    fun clearMistake(courseId: String, itemId: String) {
        val key = "$courseId|$itemId"
        if (store.get("mistake", key)?.deleted == false) write("mistake", key, JSONObject(), deleted = true)
    }

    fun saveSrs(courseId: String, card: SrsCard) {
        write("srs", "$courseId|${card.itemId}", JSONObject().put("interval", card.intervalDays).put("ease", card.ease).put("reps", card.reps)
            .put("lapses", card.lapses).put("due", card.due.toString()).apply { card.lastReview?.let { put("last", it.toString()) } })
    }

    /**
     * Optional practice after a session. Its own counter: no XP, score, completion, notebook or review schedule.
     * shortcut: a plain counter, so of two offline devices the newer one stays; make it an event log if it ever matters.
     */
    fun addMistakePractice(questions: Int, right: Int) {
        val old = pref("mistake_practice") ?: JSONObject()
        setPref("mistake_practice", JSONObject().put("sessions", old.optInt("sessions") + 1).put("questions", old.optInt("questions") + questions)
            .put("right", old.optInt("right") + right).put("last", today().toString()))
    }

    fun unlockAchievement(id: String) {
        if (store.get("achievement", id) == null) write("achievement", id, JSONObject().put("at", today().toString()))
    }

    fun saveScenario(courseId: String, scenarioId: String, percent: Int, stars: Int) {
        val key = "$courseId|$scenarioId"
        val old = store.get("scenario", key)?.data
        write("scenario", key, JSONObject().put("best", maxOf(old?.optInt("best") ?: 0, percent))
            .put("stars", maxOf(old?.optInt("stars") ?: 0, stars)).put("runs", (old?.optInt("runs") ?: 0) + 1))
    }

    fun enroll(courseId: String, explainLang: String, startLevel: Int) =
        write("enrollment", courseId, JSONObject().put("explain", explainLang).put("start", startLevel).put("active", true))

    fun setPref(name: String, value: JSONObject) = write("pref", name, value)

    // --- reads --------------------------------------------------------------------------------------

    fun pref(name: String): JSONObject? = store.get("pref", name)?.takeIf { !it.deleted }?.data

    fun enrollments(): List<Enrollment> = store.all("enrollment").map {
        Enrollment(it.key, it.data.optString("explain", "en"), it.data.optInt("start", 1), it.data.optBoolean("active", true))
    }

    fun courseState(courseId: String): CourseState = CourseState(
        completedLessons = store.all("lesson").filter { it.key.startsWith("$courseId|") }.map { it.key.substringAfter('|') }.toSet(),
        passedLevelTests = store.all("level_test").filter { it.key.startsWith("$courseId|") && it.data.optBoolean("passed") }
            .mapNotNull { it.key.substringAfter('|').toIntOrNull() }.toSet(),
        startLevel = enrollments().firstOrNull { it.courseId == courseId }?.startLevel ?: 1,
    )

    fun lessonBests(courseId: String): Map<String, Int> = store.all("lesson", includeDeleted = true)
        .filter { it.key.startsWith("$courseId|") }.associate { it.key.substringAfter('|') to it.data.optInt("best") }

    fun lessonBest(courseId: String, lessonId: String): Int? = store.get("lesson", "$courseId|$lessonId")?.data?.optInt("best")

    fun xpByDay(): Map<LocalDate, Int> = store.all("xp").groupBy { LocalDate.parse(it.data.optString("day")) }
        .mapValues { (_, v) -> v.sumOf { it.data.optInt("xp") } }

    fun totalXp(): Int = store.all("xp").sumOf { it.data.optInt("xp") }
    fun xpOn(day: LocalDate): Int = xpByDay()[day] ?: 0

    /** Finished activities, lessons and practised items of one day, over all courses. Derived from existing records only. */
    fun activitiesOn(day: LocalDate): Int = store.all("xp").count { it.data.optString("day") == day.toString() && !it.key.startsWith("legacy|") }
    fun lessonsOn(day: LocalDate): Int = store.all("lesson").count { it.data.optString("last") == day.toString() }
    fun itemsOn(day: LocalDate): Int = store.all("srs").count { it.data.optString("last") == day.toString() }

    /** Streak replayed from the days with activity (freezes are re-derived the same way on every device). */
    fun streak(xpByDay: Map<LocalDate, Int> = xpByDay()): StreakState = xpByDay.keys.sorted().fold(StreakState()) { s, d -> StreakCalculator.onActivity(s, d).state }

    fun mistakes(courseId: String? = null): List<MistakeEntry> = store.all("mistake")
        .filter { courseId == null || it.key.startsWith("$courseId|") }
        .map { MistakeEntry(it.key.substringBefore('|'), it.key.substringAfter('|'), it.data.optInt("count", 1),
            runCatching { LocalDate.parse(it.data.optString("last")) }.getOrDefault(today()), it.data.optString("skill", "vocabulary")) }
        .sortedWith(compareByDescending<MistakeEntry> { it.lastDay }.thenByDescending { it.count })

    fun srsCards(courseId: String): List<SrsCard> = store.all("srs").filter { it.key.startsWith("$courseId|") }.map(::card)

    fun srsCard(courseId: String, itemId: String): SrsCard? =
        store.get("srs", "$courseId|$itemId")?.takeIf { !it.deleted }?.let(::card)

    private fun card(r: Record): SrsCard {
        val d = r.data
        return SrsCard(r.key.substringAfter('|'), d.optInt("interval"), d.optDouble("ease", Srs.START_EASE), d.optInt("reps"), d.optInt("lapses"),
            LocalDate.parse(d.optString("due", today().toString())), d.optString("last", "").takeIf { s -> s.isNotBlank() }?.let(LocalDate::parse))
    }

    fun achievements(): Set<String> = store.all("achievement").map { it.key }.toSet()

    fun scenarios(courseId: String): Map<String, ScenarioRecord> = store.all("scenario").filter { it.key.startsWith("$courseId|") }
        .associate { val id = it.key.substringAfter('|'); id to ScenarioRecord(courseId, id, it.data.optInt("best"), it.data.optInt("stars")) }

    fun stats(streak: StreakState = streak(), xp: Int = totalXp()): LearnerStats {
        val lessons = store.all("lesson")
        return LearnerStats(
            lessonsCompleted = lessons.size,
            perfectLessons = lessons.count { it.data.optInt("best") == 100 },
            checkpointsPassed = lessons.count { ".k" in it.key && it.data.optBoolean("checkpoint") },
            levelsPassed = store.all("level_test").count { it.data.optBoolean("passed") },
            longestStreak = streak.longest,
            wordsLearned = store.all("srs").count { it.data.optInt("reps") >= 2 },
            totalXp = xp,
            scenariosCompleted = store.all("scenario").size,
            tutorConversations = pref("tutor")?.optInt("conversations") ?: 0,
            speakingExercises = pref("speaking")?.optInt("count") ?: 0,
        )
    }

    fun markCheckpoint(courseId: String, lessonId: String) {
        val key = "$courseId|$lessonId"
        store.get("lesson", key)?.let { write("lesson", key, JSONObject(it.data.toString()).put("checkpoint", true)) }
    }

    fun bumpCounter(pref: String, field: String) =
        setPref(pref, (pref(pref) ?: JSONObject()).let { JSONObject(it.toString()).put(field, it.optInt(field) + 1) })

    fun clearAll() = store.clear()
}
