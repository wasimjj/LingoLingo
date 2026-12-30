package com.multilingo.app.data.records

import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.Boost
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.GoalPlan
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

data class LessonDone(val accuracy: Int, val xp: Int, val millis: Long, val first: Boolean = false, val exercises: Int = 0)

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
    fun finishLessonPart(courseId: String, lessonId: String, of: Int, part: Int, score: PartScore, checkpoint: Boolean, source: String,
                         xpFor: (exercises: Int) -> Int = { if (checkpoint) Rewards.CHECKPOINT else Rewards.LESSON }, mult: Int = 1): LessonDone? {
        finishPart(courseId, lessonId, of, part, score)
        val done = parts(courseId, lessonId, of)
        if (done.size < of) return null
        val total = done.values.sumOf { it.total }
        val accuracy = if (total == 0) 100 else done.values.sumOf { it.correct } * 100 / total
        val first = store.get("lesson", "$courseId|$lessonId")?.deleted != false
        val exercises = done.values.sumOf { it.total }
        val base = if (first) xpFor(exercises) else 0
        completeLesson(courseId, lessonId, accuracy)
        if (checkpoint) markCheckpoint(courseId, lessonId)
        clearParts(courseId, lessonId, of)
        // The first completion keeps its accuracy, so perfect lessons in a row are counted the same way on every device.
        if (first) addXp(courseId, base * mult, source, key = "lesson|$courseId|$lessonId", base = base, mult = mult, accuracy = accuracy)
        else addXp(courseId, 0, source)
        return LessonDone(accuracy, base * mult, done.values.sumOf { it.millis }, first, exercises)
    }

    fun passLevelTest(courseId: String, level: Int, accuracy: Int) {
        val key = "$courseId|$level"
        val best = maxOf(store.get("level_test", key)?.data?.optInt("best") ?: 0, accuracy)
        write("level_test", key, JSONObject().put("passed", true).put("best", best))
    }

    /** The learner passed the test for a lesson further on. A "pref" record, so every version of the server and the website stores it. */
    fun openLesson(courseId: String, lessonId: String) = setPref("open|$courseId|$lessonId", JSONObject().put("passed", true))

    /**
     * Test data for the QA menu: lessons and level tests done without XP. What is already done keeps its record. Achievements this
     * reaches are unlocked at once, so the next real lesson does not show and pay them all.
     */
    fun markDone(courseId: String, lessons: List<String>, tests: List<Int>) {
        val state = courseState(courseId)
        lessons.filter { it !in state.completedLessons }.forEach { completeLesson(courseId, it, 90) }
        tests.filter { it !in state.passedLevelTests }.forEach { passLevelTest(courseId, it, 90) }
        Achievements.newlyUnlocked(stats(), achievements()).forEach { unlockAchievement(it.id) }
    }

    /** XP is an append-only event log; each award has a unique key. */
    /** [key] makes an award happen once only: a second one under the same key changes nothing, on any device. */
    fun addXp(courseId: String, xp: Int, source: String, day: LocalDate = today(), key: String = UUID.randomUUID().toString(),
              base: Int = xp, mult: Int = 1, accuracy: Int? = null): String {
        if (store.get("xp", key) != null) return key
        write("xp", key, JSONObject().put("xp", xp).put("day", day.toString()).put("source", source).put("course", courseId)
            .apply { if (mult != 1) put("base", base).put("mult", mult); accuracy?.let { put("acc", it) } })
        return key
    }

    // --- Track C: practice time, Sparks, boosts. Append-only events with once-only keys; totals are derived. ---

    fun addTime(millis: Long, source: String, day: LocalDate = today()) {
        if (millis > 0) write("time", UUID.randomUUID().toString(), JSONObject().put("ms", millis).put("day", day.toString()).put("source", source))
    }
    fun timeOn(day: LocalDate): Long = store.all("time").filter { it.data.optString("day") == day.toString() }.sumOf { it.data.optLong("ms") }

    /** Earns once per [key]; returns what was earned (0 if that key already paid). */
    fun earnSparks(key: String, n: Int, reason: String): Int {
        if (n <= 0 || store.get("spark", key) != null) return 0
        write("spark", key, JSONObject().put("n", n).put("reason", reason).put("day", today().toString()))
        return n
    }
    /** Spends only what the balance holds. */
    fun spendSparks(n: Int, reason: String): Boolean {
        if (n <= 0 || sparks() < n) return false
        write("spark", "spend|" + UUID.randomUUID(), JSONObject().put("n", -n).put("reason", reason).put("day", today().toString()))
        return true
    }
    fun sparks(): Int = store.all("spark").sumOf { it.data.optInt("n") }
    fun sparkEvents(reason: String, day: LocalDate? = null): Int =
        store.all("spark").count { it.data.optString("reason") == reason && (day == null || it.data.optString("day") == day.toString()) }

    /** Once per [key]: a boost earned twice for the same reason is one boost. */
    fun addBoost(key: String, mult: Int, minutes: Int, source: String, at: Long): Boolean {
        if (store.get("boost", key) != null) return false
        write("boost", key, JSONObject().put("mult", mult).put("min", minutes).put("at", at).put("source", source))
        return true
    }
    fun boosts(): List<Boost> {
        val bought = store.all("boost_ext").groupBy({ it.data.optString("boost") }, { it.data.optInt("min") }).mapValues { it.value.sum() }
        return store.all("boost").map { Boost(it.key, it.data.optInt("mult", 1), it.data.optInt("min"), it.data.optLong("at"), it.data.optString("source"), bought[it.key] ?: 0) }
    }
    /** Minutes bought for boost [id]; the caller has checked the limits and taken the Sparks. */
    fun extendBoost(id: String, minutes: Int) {
        write("boost_ext", UUID.randomUUID().toString(), JSONObject().put("boost", id).put("min", minutes).put("day", today().toString()))
    }

    fun themes(courseId: String): Set<Int> = store.all("spark").mapNotNull { it.data.optString("reason").removePrefix("theme|$courseId|").toIntOrNull() }.toSet()

    /** Finished sessions of one kind on a day (each writes an XP event, even of 0). */
    fun runsOn(day: LocalDate, source: String): Int = store.all("xp").count { it.data.optString("day") == day.toString() && it.data.optString("source") == source }

    fun goalPlan(): GoalPlan = pref("goal_time")?.let { g ->
        GoalPlan(g.optInt("min"), g.optInt("next"), g.optString("from").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() })
    } ?: GoalPlan()
    fun saveGoalPlan(g: GoalPlan) = setPref("goal_time", JSONObject().put("min", g.minutes).put("next", g.next).put("from", g.nextFrom?.toString() ?: ""))

    /** Accuracy of each first lesson completion ([courseId]: of one course), oldest first. Completions saved before this was recorded are not counted. */
    fun firstCompletions(courseId: String? = null): List<Int> = store.all("xp").filter { it.key.startsWith(if (courseId == null) "lesson|" else "lesson|$courseId|") && it.data.has("acc") }
        .sortedBy { it.ts }.map { it.data.optInt("acc") }

    /** Returns how often the item has been missed since it was last mastered. */
    fun recordMistake(courseId: String, itemId: String, skill: String): Int {
        val key = "$courseId|$itemId"
        val old = store.get("mistake", key)?.takeIf { !it.deleted }?.data
        val count = (old?.optInt("count") ?: 0) + 1
        write("mistake", key, JSONObject().put("count", count).put("last", today().toString()).put("skill", skill))
        return count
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
        openedLessons = store.all("pref").filter { it.key.startsWith("open|$courseId|") }.map { it.key.substringAfterLast('|') }.toSet(),
    )

    /** Best accuracy of each passed level test. */
    fun testBests(courseId: String): Map<Int, Int> = store.all("level_test").filter { it.key.startsWith("$courseId|") && it.data.optBoolean("passed") }
        .mapNotNull { r -> r.key.substringAfter('|').toIntOrNull()?.let { it to r.data.optInt("best") } }.toMap()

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

    /**
     * Days that count for the streak: a day with a whole lesson finished (a part, a review or a single exercise is not enough). Each
     * day is the learner's local date, saved when the lesson ended, so a later timezone change never moves or doubles a day.
     */
    fun streakDays(): Set<LocalDate> = store.all("xp").filter { r ->
        val day = runCatching { LocalDate.parse(r.data.optString("day")) }.getOrNull() ?: return@filter false
        r.data.optString("source") == "Lesson" || day < STREAK_LESSONS_FROM
    }.mapTo(HashSet()) { LocalDate.parse(it.data.optString("day")) }

    /** Streak replayed from [streakDays] (freezes are re-derived the same way on every device). */
    fun streak(): StreakState {
        // Freezes bought with Sparks join the ones earned by the streak, still at most two held.
        val bought = store.all("spark").filter { it.data.optString("reason") == "freeze" }.mapNotNull { runCatching { LocalDate.parse(it.data.optString("day")) }.getOrNull() }.sorted()
        var i = 0
        fun add(s: StreakState) = s.copy(freezes = minOf(StreakCalculator.MAX_FREEZES, s.freezes + 1))
        var s = StreakState()
        for (d in streakDays().sorted()) {
            while (i < bought.size && bought[i] < d) { s = add(s); i++ }
            s = StreakCalculator.onActivity(s, d).state
        }
        while (i < bought.size) { s = add(s); i++ }
        return s
    }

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
            scenariosCompleted = store.all("scenario").count { ".nw." !in it.key }, // newsroom bests share the store; they are not conversations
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

/**
 * Before this day any finished activity counted for the streak; from it, only a whole lesson. Days already earned stay earned.
 * shortcut: a fixed date, not the day each install got this rule; fine while only the owner's test data exists, store it per profile before release.
 */
val STREAK_LESSONS_FROM: LocalDate = LocalDate.of(2026, 12, 9)
