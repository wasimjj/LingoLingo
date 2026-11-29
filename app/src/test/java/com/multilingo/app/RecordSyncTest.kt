package com.multilingo.app

import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.Mistake
import com.multilingo.app.data.UserProfile
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.LegacyMigration
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.RecordMerge
import com.multilingo.app.data.records.RecordSync
import com.multilingo.app.data.records.RecordSyncResult
import com.multilingo.app.data.records.V1Map
import com.multilingo.app.net.ApiClient
import com.multilingo.app.domain.PartScore
import com.multilingo.app.net.Session
import com.multilingo.app.net.TokenStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Fake server with the same rules as server/api/sync.py, for device-to-device tests. */
private class FakeSyncServer {
    data class Row(val data: JSONObject, val deleted: Boolean, val ts: Long, val seq: Long)
    val rows = LinkedHashMap<Pair<String, String>, Row>()
    var seq = 0L

    fun handle(body: JSONObject): JSONObject {
        val changes = body.getJSONArray("changes")
        for (i in 0 until changes.length()) {
            val c = changes.getJSONObject(i)
            val k = c.getString("kind") to c.getString("key")
            val row = rows[k]
            if (row != null && !row.deleted && !c.optBoolean("deleted") && RecordMerge.isMerged(k.first)) {
                val (old, new) = if (c.getLong("ts") >= row.ts) row.data to c.getJSONObject("data") else c.getJSONObject("data") to row.data
                val merged = RecordMerge.merge(k.first, old, new)
                if (!RecordMerge.same(merged, row.data)) { seq++; rows[k] = Row(merged, false, maxOf(row.ts, c.getLong("ts")), seq) }
                continue
            }
            if (row != null && (k.first == "xp" || c.getLong("ts") <= row.ts)) continue
            seq++
            rows[k] = Row(if (c.optBoolean("deleted")) JSONObject() else c.getJSONObject("data"), c.optBoolean("deleted"), c.getLong("ts"), seq)
        }
        val since = body.getLong("since")
        val out = JSONArray()
        rows.filter { it.value.seq > since }.toList().sortedBy { it.second.seq }.forEach { (k, r) ->
            out.put(JSONObject().put("kind", k.first).put("key", k.second).put("data", r.data).put("deleted", r.deleted).put("ts", r.ts).put("seq", r.seq))
        }
        return JSONObject().put("seq", seq).put("changes", out).put("more", false)
    }
}

class RecordSyncTest {
    private val server = FakeSyncServer()

    private inner class Device(startClock: Long) {
        var clock = startClock
        val store = InMemoryRecordStore()
        val repo = ProgressRepo(store, clock = { clock }, today = { LocalDate.of(2026, 11, 25) })
        private val tokens = object : TokenStore {
            override fun load() = Session("a", "e", "p1", "n", "tok", "r")
            override fun save(session: Session?) = Unit
        }
        val sync = RecordSync(ApiClient("http://server", tokens, transport = { _, _, body, _ -> 200 to server.handle(JSONObject(body!!)).toString() }), store)
        fun syncNow() = runBlocking { sync.sync() }
    }

    @Test fun twoDevicesConvergeAndADeletedMistakeNeverComesBack() {
        val phone = Device(1_000)
        val tablet = Device(1_000)
        phone.repo.recordMistake("fr", "fr.v.bonjour", "vocabulary")
        phone.repo.completeLesson("fr", "fr.l01.u1.k1", 90)
        phone.repo.addXp("fr", 10, "lesson")
        assertTrue(phone.syncNow() is RecordSyncResult.Done)
        tablet.syncNow()
        assertEquals(listOf("fr.v.bonjour"), tablet.repo.mistakes("fr").map { it.itemId })
        assertEquals(setOf("fr.l01.u1.k1"), tablet.repo.courseState("fr").completedLessons)

        // Tablet practises and clears the mistake; phone (offline) completes another lesson meanwhile.
        tablet.clock = 2_000; tablet.repo.clearMistake("fr", "fr.v.bonjour"); tablet.repo.addXp("fr", 5, "review")
        phone.clock = 1_500; phone.repo.completeLesson("fr", "fr.l01.u1.k2", 100); phone.repo.addXp("fr", 15, "lesson")
        tablet.syncNow(); phone.syncNow(); tablet.syncNow()

        for (d in listOf(phone, tablet)) {
            assertTrue("mistake resurrected", d.repo.mistakes("fr").isEmpty())
            assertEquals(setOf("fr.l01.u1.k1", "fr.l01.u1.k2"), d.repo.courseState("fr").completedLessons)
            assertEquals(30, d.repo.totalXp()) // 10 + 5 + 15: nothing lost, nothing doubled
        }
    }

    @Test fun bestScoresNeverGoDownAcrossDevices() {
        val phone = Device(1_000)
        val tablet = Device(1_000)
        phone.repo.completeLesson("fr", "fr.l01.u1.k1", 100)
        phone.repo.passLevelTest("fr", 1, 90)
        phone.syncNow(); tablet.syncNow()
        // The tablet later redoes the lesson badly; its record is newer but must not lower the best score.
        tablet.clock = 5_000
        tablet.repo.completeLesson("fr", "fr.l01.u1.k1", 40)
        tablet.syncNow(); phone.syncNow(); tablet.syncNow()
        for (d in listOf(phone, tablet)) {
            assertEquals(100, d.repo.lessonBest("fr", "fr.l01.u1.k1"))
            assertEquals(setOf(1), d.repo.courseState("fr").passedLevelTests)
            assertEquals(1, d.repo.stats().perfectLessons)
        }
        // Concurrent offline attempts on both devices: the higher best and completion count survive.
        phone.clock = 6_000; phone.repo.completeLesson("fr", "fr.l01.u1.k2", 70)
        tablet.clock = 6_500; tablet.repo.completeLesson("fr", "fr.l01.u1.k2", 95)
        phone.syncNow(); tablet.syncNow(); phone.syncNow()
        assertEquals(95, phone.repo.lessonBest("fr", "fr.l01.u1.k2"))
        assertEquals(95, tablet.repo.lessonBest("fr", "fr.l01.u1.k2"))
    }

    /** Parts finished on two phones add up, and both completing the lesson offline award its XP once. */
    @Test fun partsAddUpAcrossDevicesAndXpIsAwardedOnce() {
        fun part(d: Device, i: Int) = d.repo.finishLessonPart("fr", "x", 2, i, PartScore(4, 5, 1), false, "Lesson")
        val phone = Device(1_000); val tablet = Device(2_000)
        part(phone, 0); phone.syncNow(); tablet.syncNow()
        assertEquals(setOf(0), tablet.repo.parts("fr", "x", 2).keys)
        tablet.clock = 3_000; phone.clock = 3_000
        assertEquals(10, part(tablet, 1)!!.xp); assertEquals(10, part(phone, 1)!!.xp) // both offline
        repeat(2) { tablet.syncNow(); phone.syncNow() }
        for (d in listOf(phone, tablet)) {
            assertEquals(10, d.repo.totalXp())
            assertEquals(setOf("x"), d.repo.courseState("fr").completedLessons)
            assertTrue(d.repo.openParts("fr").isEmpty())
        }
    }

    /** A new phone starts at level 1 and signs in: the levels the account had opened stay open, on both devices. */
    @Test fun aPlacementNeverMovesBack() {
        val phone = Device(1_000)
        phone.repo.enroll("fr", "en", 4)
        phone.syncNow()
        val tablet = Device(9_000)
        tablet.repo.enroll("fr", "ur", 1)
        tablet.syncNow(); phone.syncNow(); tablet.syncNow()
        for (d in listOf(phone, tablet)) {
            assertEquals(4, d.repo.courseState("fr").startLevel)
            assertEquals("ur", d.repo.enrollments().single().explainLang) // everything else: the newer one
        }
        // An older change that arrives late does not replace newer settings either.
        val old = Device(500)
        old.repo.enroll("fr", "de", 2)
        old.syncNow(); phone.syncNow()
        assertEquals(listOf("ur", 4), phone.repo.enrollments().single().let { listOf(it.explainLang, it.startLevel) })
        assertEquals(listOf("ur", 4), old.repo.enrollments().single().let { listOf(it.explainLang, it.startLevel) })
    }

    @Test fun syncingTwiceChangesNothing() {
        val d = Device(5_000)
        d.repo.addXp("fr", 10, "lesson")
        d.syncNow()
        val before = server.seq
        assertEquals(RecordSyncResult.Done(0, 0), d.syncNow())
        assertEquals(before, server.seq)
        assertEquals(10, d.repo.totalXp())
    }

    @Test fun derivedStreakAndStatsComeFromRecords() {
        var day = LocalDate.of(2026, 11, 20)
        val store = InMemoryRecordStore()
        val repo = ProgressRepo(store, clock = { 1L }, today = { day })
        repeat(3) { repo.addXp("fr", 10, "lesson", day); day = day.plusDays(1) }
        assertEquals(3, repo.streak().current)
        repo.completeLesson("fr", "a", 100)
        repo.passLevelTest("fr", 1, 85)
        val stats = repo.stats()
        assertEquals(1, stats.perfectLessons)
        assertEquals(1, stats.levelsPassed)
        assertEquals(30, stats.totalXp)
    }

    @Test fun legacyProfileMigratesWithoutLosingProgress() {
        val profile = UserProfile(
            onboarded = true, name = "Ana", activeCourseId = "es", totalXp = 140,
            courses = mapOf("es" to CourseProgress(mapOf("es-u1-l1" to LessonRecord(2, 95), "es-u1-l2" to LessonRecord(1, 80)), startUnit = 0)),
            xpByDay = mapOf(LocalDate.of(2026, 11, 24) to 20, LocalDate.of(2026, 11, 25) to 20),
            mistakes = listOf(Mistake("es", ItemRef("es-u1-l1", ItemKind.WORD, 0), 3, LocalDate.of(2026, 11, 25).toEpochDay())),
        )
        val maps = mapOf("es" to V1Map(mapOf("es-u1-l1" to "es.l01.u1.k1", "es-u1-l2" to "es.l01.u1.k2"), mapOf("es-u1-l1|w|0" to "es.v.hola")))
        val store = InMemoryRecordStore()
        val repo = ProgressRepo(store, clock = { 9L }, today = { LocalDate.of(2026, 11, 25) })
        LegacyMigration.migrate(profile, maps, repo, store, now = 9L)
        LegacyMigration.migrate(profile, maps, repo, store, now = 10L) // idempotent
        assertEquals(setOf("es.l01.u1.k1", "es.l01.u1.k2"), repo.courseState("es").completedLessons)
        assertEquals(140, repo.totalXp())
        assertEquals(listOf("es.v.hola"), repo.mistakes("es").map { it.itemId })
        assertEquals("es", repo.enrollments().single { it.active }.courseId)
        assertEquals(2, repo.streak().current)
    }
}
