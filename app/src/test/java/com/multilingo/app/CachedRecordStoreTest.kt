package com.multilingo.app

import com.multilingo.app.data.records.CachedRecordStore
import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.Record
import com.multilingo.app.data.records.RecordStore
import com.multilingo.app.domain.ProgressSnapshot
import com.multilingo.app.domain.Srs
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

/** M4.0: records are read from memory and written in the background, without changing what is stored. */
class CachedRecordStoreTest {
    private val day = LocalDate.of(2026, 11, 28)
    private fun rec(kind: String, key: String, n: Int = 0, ts: Long = 1, dirty: Boolean = true, deleted: Boolean = false) =
        Record(kind, key, JSONObject().put("n", n), deleted, ts, dirty)
    private fun rows(s: RecordStore) = s.everything().map { "${it.kind}|${it.key}|${it.data}|${it.deleted}|${it.ts}|${it.dirty}" }.sorted()

    @Test fun randomOperationsLeaveTheSameRowsAsTheOldStore() {
        val plain = InMemoryRecordStore()
        val disk = InMemoryRecordStore()
        val cached = CachedRecordStore(disk)
        val random = Random(7)
        repeat(3000) { i ->
            val kind = listOf("lesson", "srs", "xp").random(random)
            val key = "k${random.nextInt(40)}"
            when (random.nextInt(8)) {
                0 -> { val sent = plain.dirty(1000); plain.markClean(sent); cached.markClean(sent) }
                1 -> { plain.setCursor(i.toLong()); cached.setCursor(i.toLong()) }
                2 -> if (i % 500 == 2) { plain.clear(); cached.clear() }
                else -> rec(kind, key, i, i.toLong(), deleted = random.nextInt(5) == 0).let { plain.put(it); cached.put(it) }
            }
            assertEquals(plain.get(kind, key)?.data?.toString(), cached.get(kind, key)?.data?.toString())
            assertEquals(plain.all(kind).map { it.key }.sorted(), cached.all(kind).map { it.key })
        }
        cached.flush()
        assertEquals(rows(plain), rows(cached))
        assertEquals(rows(plain), rows(disk))
        assertEquals(plain.cursor(), disk.cursor())
    }

    @Test fun aNewProcessSeesEverythingFlushed() {
        val disk = InMemoryRecordStore()
        CachedRecordStore(disk).apply { put(rec("xp", "a", 5)); setCursor(9); flush() }
        val next = CachedRecordStore(disk)
        assertEquals(5, next.get("xp", "a")!!.data.getInt("n"))
        assertEquals(9L, next.cursor())
    }

    @Test fun existingRowsOfAnyKindAreKept() {
        val disk = InMemoryRecordStore().apply { put(rec("lesson", "fr|x", 3)); put(rec("future-kind", "y", 1, deleted = true)) }
        val before = rows(disk)
        CachedRecordStore(disk).apply { load(); flush() }
        assertEquals(before, rows(disk))
    }

    @Test fun readsNeverWaitForASlowDisk() {
        val release = CountDownLatch(1)
        val disk = object : RecordStore by InMemoryRecordStore() { override fun put(record: Record) { release.await() } }
        val cached = CachedRecordStore(disk).apply { load() }
        val done = CountDownLatch(1)
        thread { cached.put(rec("xp", "a")); cached.get("xp", "a"); cached.all("xp"); cached.dirty(); done.countDown() }
        assertTrue("a slow disk blocked a reader", done.await(2, TimeUnit.SECONDS))
        release.countDown()
    }

    @Test fun aBatchIsSavedAsOneUnit() {
        val log = ArrayList<String>()
        val disk = object : RecordStore by InMemoryRecordStore() {
            override fun put(record: Record) { log += record.key }
            override fun atomically(block: () -> Unit) { log += "begin"; block(); log += "end" }
        }
        val cached = CachedRecordStore(disk)
        cached.put(rec("xp", "before"))
        cached.batch { cached.put(rec("xp", "a")); cached.batch { cached.put(rec("xp", "b")) } }
        cached.put(rec("xp", "after"))
        cached.flush()
        assertEquals(listOf("before", "begin", "a", "b", "end", "after"), log)
    }

    @Test fun aChangeMadeWhileSyncingStaysDirty() {
        val disk = InMemoryRecordStore()
        val cached = CachedRecordStore(disk).apply { put(rec("lesson", "a", ts = 1)) }
        val sent = cached.dirty()
        cached.put(rec("lesson", "a", n = 2, ts = 2))
        cached.markClean(sent)
        cached.flush()
        assertTrue(cached.get("lesson", "a")!!.dirty && disk.get("lesson", "a")!!.dirty)
    }

    @Test fun parallelWritersLoseNothing() {
        val disk = InMemoryRecordStore()
        val cached = CachedRecordStore(disk)
        (0 until 8).map { t -> thread { repeat(250) { i -> cached.batch { cached.put(rec("xp", "$t-$i")) } } } }.forEach { it.join() }
        cached.flush()
        assertEquals(2000, cached.all("xp").size)
        assertEquals(2000, disk.all("xp").size)
    }

    @Test fun theSnapshotEqualsTheDirectReads() {
        val repo = ProgressRepo(CachedRecordStore(InMemoryRecordStore()), clock = { 1_000 }, today = { day })
        repeat(30) { repo.addXp("fr", 5 + it, "Lesson", day.minusDays(it.toLong() % 9)) }
        listOf("fr.l01.u1.k1", "fr.l01.u1.k2").forEach { repo.completeLesson("fr", it, 90) }
        repo.completeLesson("es", "es.l01.u1.k1", 100)
        repo.enroll("fr", "en", 2)
        repo.passLevelTest("fr", 1, 85)
        listOf("b", "a", "c").forEach { repo.recordMistake("fr", "fr.v.$it", "vocabulary"); repo.saveSrs("fr", Srs.newCard("fr.v.$it", day)) }
        repo.clearMistake("fr", "fr.v.c")
        repo.saveScenario("fr", "fr.sc.x", 80, 2)
        repo.unlockAchievement("first_lesson")
        val s = ProgressSnapshot.of(repo, "fr", day)
        assertEquals(repo.courseState("fr"), s.courseState)
        assertEquals(repo.xpOn(day), s.todayXp)
        assertEquals(repo.totalXp(), s.totalXp)
        assertEquals(repo.streak(), s.streak)
        assertEquals(repo.xpByDay(), s.xpByDay)
        assertEquals(repo.mistakes("fr"), s.mistakes)
        assertEquals(Srs.dueQueue(repo.srsCards("fr"), day).size, s.dueCount)
        assertEquals(repo.stats(), s.stats)
        assertEquals(repo.achievements(), s.achievements)
        assertEquals(repo.scenarios("fr"), s.scenarios)
        assertEquals(repo.lessonBest("fr", "fr.l01.u1.k1"), s.lessonBest["fr.l01.u1.k1"])
        assertEquals(repo.srsCard("fr", "fr.v.a"), s.cards["fr.v.a"])
        assertNull(s.cards["fr.v.zzz"])
        assertNull(s.lessonBest["es.l01.u1.k1"])
    }
}
