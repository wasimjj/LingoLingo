package com.multilingo.app

import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.Record
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.ui.Activity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** New XP events say what earned them, in every build; events already stored are never touched. */
class ActivitySourceTest {
    private val day = LocalDate.of(2026, 11, 29)
    private val store = InMemoryRecordStore()
    private val repo = ProgressRepo(store, clock = { 5 }, today = { day })
    private val all = LessonKind.entries.map { Activity.Lesson(1, "fr.l01.u1.k1", it, com.multilingo.app.domain.LessonPart(0, emptyList(), emptyList()), 1) } + listOf(Activity.LevelTest(1), Activity.DailyReview, Activity.Mistakes)
    private fun source(key: String) = store.get("xp", key)!!.data.getString("source")

    @Test fun newRecordsCarryTheRightType() {
        val expected = LessonKind.entries.map { "Lesson" } + listOf("LevelTest", "DailyReview", "Mistakes")
        assertEquals(expected, all.map { source(repo.addXp("fr", 10, it.source)) })
        assertEquals("scenario", source(repo.addXp("fr", 10, Activity.SCENARIO)))
    }

    /** The names debug builds have always written, so old and new debug records read the same. */
    @Test fun typesAreTheHistoricalNames() = all.forEach { assertEquals(it::class.simpleName, it.source) }

    @Test fun noStoredValueDependsOnAClassName() = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
        .forEach { f -> assertTrue(f.name, listOf("simpleName", "qualifiedName", "javaClass.name").none { it in f.readText() }) }

    @Test fun historicalRecordsStayAsTheyAre() {
        val old = listOf("c" to 10, "d" to 50, "Lesson" to 15, "" to 5).mapIndexed { i, (s, xp) ->
            Record("xp", "old$i", JSONObject().put("xp", xp).put("day", "2026-11-28").put("source", s).put("course", "fr"), false, 3, dirty = false)
        }
        old.forEach(store::put)
        val before = old.map { listOf(it.data.toString(), it.ts, it.dirty, it.deleted) }
        all.forEach { repo.addXp("fr", 10, it.source) }
        repo.completeLesson("fr", "fr.l01.u1.k1", 90)
        assertEquals(before, old.map { store.get("xp", it.key)!! }.map { listOf(it.data.toString(), it.ts, it.dirty, it.deleted) })
        assertEquals(80, repo.xpOn(day.minusDays(1)))
    }

    /** XP, goal, streak and statistics read the amount and the day, never the type. */
    @Test fun theTypeChangesNoTotal() {
        fun with(s: String) = ProgressRepo(InMemoryRecordStore(), clock = { 5 }, today = { day }).let { r -> r.addXp("fr", 10, s); ProgressSnapshot.of(r, "fr", day) }
        assertEquals(with("c"), with("Lesson"))
    }
}
