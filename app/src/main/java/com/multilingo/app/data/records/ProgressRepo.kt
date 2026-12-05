package com.multilingo.app.data.records

import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.domain.PartScore
import com.multilingo.app.domain.Rewards
import com.multilingo.app.domain.Srs
import com.multilingo.app.domain.SrsCard
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.StreakState
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

data class LessonDone(val accuracy: Int, val xp: Int, val millis: Long)

/** A mistake in the notebook, by stable content id. */
data class MistakeEntry(val courseId: String, val itemId: String, val count: Int, val lastDay: LocalDate, val skill: String)

data class ScenarioRecord(val courseId: String, val scenarioId: String, val best: Int, val stars: Int)

data class Enrollment(val courseId: String, val explainLang: String, val startLevel: Int, val active: Boolean)

/** Correct reviews in a row after which a word counts as learned. */
private const val LEARNED_REPS = 2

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

    // A finished part of a lesson is a record of its own, so parts finished on two devices add up and none is ever lost. They are "pref"
    // records, which every server and app version already accepts. The number of parts is in the key: after a content change that
    // cuts the lesson differently, old parts simply no longer apply.
    private fun partKey(courseId: String, lessonId: String, of: Int, part: Int) = "part|$courseId|$lessonId|$of|$part"

    /** The first answers of a part count: while the lesson runs, a part that is already finished keeps its score. */
    fun finishPart(courseId: String, lessonId: String, of: Int, part: Int, score: PartScore) {
        if (part in parts(courseId, lessonId, of)) return
        write("pref", partKey(courseId, lessonId, of, part), JSONObject().put("correct", score.correct).put("total", score.total).put("ms", score.millis))
    }

    fun parts(courseId: String, lessonId: String, of: Int): Map<Int, PartScore> = (0 until of).mapNotNull { i ->
        pref(partKey(courseId, lessonId, of, i))?.let { i to PartScore(it.optInt("correct"), it.optInt("total"), it.optLong("ms")) }
    }.toMap()

    /** After the last part: repeating the lesson starts at part 1 again. */
    fun clearParts(courseId: String, lessonId: String, of: Int) =
        (0 until of).forEach { i -> partKey(courseId, lessonId, of, i).let { k -> if (pref(k) != null) write("pref", k, JSONObject(), deleted = true) } }

    /** Lessons begun and not finished: the parts that are done. Key: lesson id and number of parts. */
    fun openParts(courseId: String): Map<Pair<String, Int>, Set<Int>> = store.all("pref").filter { it.key.startsWith("part|$courseId|") }
        .map { it.key.split('|') }.groupBy({ it[2] to it[3].toInt() }, { it[4].toInt() }).mapValues { it.value.toSet() }

    /**
     * Saves a finished part. With the last one the lesson is complete: accuracy from the first answers of all parts, and the completion
     * XP, once. Repeating a completed lesson earns 0 XP; the event still counts as an activity, so the streak rules are unchanged.
     * Null while parts are missing.
     */
    fun finishLessonPart(courseId: String, lessonId: String, of: Int, part: Int, score: PartScore, checkpoint: Boolean, source: String): LessonDone? {
        finishPart(courseId, lessonId, of, part, score)
        val done = parts(courseId, lessonId, of)
        if (done.size < of) return null
        val total = done.values.sumOf { it.total }
        val accuracy = if (total == 0) 100 else done.values.sumOf { it.correct } * 100 / total
        val first = store.get("lesson", "$courseId|$lessonId")?.deleted != false
        val xp = if (!first) 0 else (if (checkpoint) Rewards.CHECKPOINT else Rewards.LESSON) + if (accuracy == 100) Rewards.PERFECT_BONUS else 0
        completeLesson(courseId, lessonId, accuracy)
        if (checkpoint) markCheckpoint(courseId, lessonId)
        clearParts(courseId, lessonId, of)
        if (first) addXp(courseId, xp, source, key = "lesson|$courseId|$lessonId") else addXp(courseId, 0, source)
        return LessonDone(accuracy, xp, done.values.sumOf { it.millis })
    }

    fun passLevelTest(courseId: String, level: Int, accuracy: Int) {
        val key = "$courseId|$level"
        val best = maxOf(store.get("level_test", key)?.data?.optInt("best") ?: 0, accuracy)
        write("level_test", key, JSONObject().put("passed", true).put("best", best))
    }

    /** XP is an append-only event log; each award has a unique key. */
    /** [key] makes an award happen once only: a second one under the same key changes nothing, on any device. */
    fun addXp(courseId: String, xp: Int, source: String, day: LocalDate = today(), key: String = UUID.randomUUID().toString()): String {
        if (store.get("xp", key) != null) return key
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
        val key = "$courseId|${card.itemId}"
        // Once learned, a word stays learned: a wrong answer restarts its reviews (reps = 0) but must not lower "words learned".
        // A record saved before "learned" existed still counts by its reps.
        val old = store.get("srs", key)?.data
        val learned = card.reps >= LEARNED_REPS || old != null && (old.optBoolean("learned") || old.optInt("reps") >= LEARNED_REPS)
        write("srs", key, JSONObject().put("interval", card.intervalDays).put("ease", card.ease).put("reps", card.reps)
            .put("lapses", card.lapses).put("due", card.due.toString()).put("learned", learned).apply { card.lastReview?.let { put("last", it.toString()) } })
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
            wordsLearned = store.all("srs").count { it.data.optBoolean("learned") || it.data.optInt("reps") >= LEARNED_REPS },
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
