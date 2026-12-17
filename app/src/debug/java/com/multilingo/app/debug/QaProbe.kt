package com.multilingo.app.debug

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.StrictMode
import android.os.SystemClock
import android.util.Log
import com.multilingo.app.data.PrefsTokenStore
import com.multilingo.app.data.records.Record
import com.multilingo.app.data.records.SqliteRecordStore
import com.multilingo.app.net.Session
import org.json.JSONObject
import java.time.LocalDate
import kotlin.concurrent.thread

/**
 * QA app only (`-PqaApp`); does nothing in the normal debug app. Started before the app by the manifest:
 * - logs main-thread stalls over [STALL_MS] with the stack that caused them (tag QaStall);
 * - logs disk and network access on the main thread (StrictMode);
 * - in the separate QA app only (`-PqaApp`, package ending in ".qa"), fills an EMPTY database with a heavy user's
 *   records, so stability tests never use or touch a person's data.
 * Driven by tools/qa/stability.py.
 */
class QaProbe : ContentProvider() {
    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        if (!ctx.packageName.endsWith(".qa")) return true
        seed(ctx)
        completeLevel(ctx)
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectDiskReads().detectDiskWrites().detectNetwork().penaltyLog().build())
        watchMainThread()
        return true
    }

    private fun watchMainThread() {
        val main = Handler(Looper.getMainLooper())
        val mainThread = Looper.getMainLooper().thread
        thread(name = "QaStall", isDaemon = true) {
            while (true) {
                var done = 0L
                val sent = SystemClock.uptimeMillis()
                main.postAtFrontOfQueue { done = SystemClock.uptimeMillis() }
                var stack: Array<StackTraceElement>? = null
                while (done == 0L) {
                    Thread.sleep(20)
                    if (stack == null && done == 0L && SystemClock.uptimeMillis() - sent > STALL_MS) stack = mainThread.stackTrace
                }
                stack?.let { s ->
                    val ours = s.filter { "multilingo" in it.className }.take(5)
                    Log.w("QaStall", "${done - sent} ms | top=${s.firstOrNull()} | ours=$ours")
                }
                Thread.sleep(50)
            }
        }
    }

    /** About a year of daily use: 1,500 XP events, every French word and sentence scheduled, 60 mistakes. */
    private fun seed(ctx: Context) {
        check(ctx.packageName.endsWith(".qa"))
        val store = SqliteRecordStore(ctx)
        if (store.get("pref", "profile") != null) return
        // A brand-new learner instead: `adb shell run-as <qa package> touch files/qa_fresh` after clearing the app's data.
        if (java.io.File(ctx.filesDir, "qa_fresh").exists()) return
        val ids = JSONObject(ctx.assets.open("packs/fr-en-s01.json").bufferedReader().readText())
        val items = ids.getJSONObject("vocab").keys().asSequence().toList() + ids.getJSONObject("sentences").keys().asSequence().toList()
        val today = LocalDate.now()
        store.atomically {
            fun put(kind: String, key: String, data: JSONObject) = store.put(Record(kind, key, data, false, 1_700_000_000_000, dirty = true))
            repeat(1500) { put("xp", "qa-$it", JSONObject().put("xp", 10).put("day", today.minusDays(1L + it / 4).toString()).put("source", "Lesson").put("course", "fr")) }
            items.forEachIndexed { i, id -> put("srs", "fr|$id", JSONObject().put("interval", 3).put("ease", 2.5).put("reps", 3).put("lapses", 0)
                .put("due", today.plusDays((i % 20).toLong() - 5).toString()).put("last", today.minusDays(3).toString())) }
            items.take(60).forEach { put("mistake", "fr|$it", JSONObject().put("count", 2).put("last", today.toString()).put("skill", "vocabulary")) }
            val levels = ids.getJSONArray("levels")
            for (l in 0 until 4) {
                val units = levels.getJSONObject(l).getJSONArray("units")
                for (u in 0 until units.length()) {
                    val lessons = units.getJSONObject(u).getJSONArray("lessons")
                    for (k in 0 until lessons.length()) put("lesson", "fr|" + lessons.getJSONObject(k).getString("id"),
                        JSONObject().put("n", 1).put("best", 90).put("last", today.toString()))
                }
                put("level_test", "fr|${l + 1}", JSONObject().put("passed", true).put("best", 90))
            }
            put("enrollment", "fr", JSONObject().put("explain", "en").put("start", 1).put("active", true))
            put("pref", "settings", JSONObject().put("goal", 10).put("autoplay", false))
            PrefsTokenStore(ctx).save(Session("qa", "qa@qa.example.com", "qa", "QA", "t", "t")) // the stub server of stability.py
            put("pref", "profile", JSONObject().put("name", "QA").put("onboarded", true).put("active_course", "fr"))
        }
        // The achievements this history has earned, as a real learner would hold them: the first lesson then unlocks only what is new.
        val repo = com.multilingo.app.data.records.ProgressRepo(store)
        com.multilingo.app.domain.Achievements.newlyUnlocked(repo.stats(), repo.achievements()).forEach { repo.unlockAchievement(it.id) }
        Log.i("QaStall", "seeded ${items.size} items")
    }

    /**
     * Test data: `adb shell run-as <qa package> sh -c 'echo 3 > files/qa_complete_level'`, then start the app. Marks level 3's
     * lessons done (no XP, no Sparks), once, for a level-test run. `echo 1-5` marks levels 1 to 5 done with their tests passed
     * too, to reach the next level. Every stage pack is read, so any level works. Back up the QA data first and restore it after.
     */
    private fun completeLevel(ctx: Context) {
        check(ctx.packageName.endsWith(".qa"))
        val flag = java.io.File(ctx.filesDir, "qa_complete_level")
        val spec = flag.takeIf { it.exists() }?.readText()?.trim() ?: return
        flag.delete()
        val range = spec.split('-').mapNotNull { it.trim().toIntOrNull() }.let { if (it.size == 2) it[0]..it[1] else it.firstOrNull()?.let { n -> n..n } } ?: return
        val withTests = spec.contains('-')
        val levels = ctx.assets.list("packs").orEmpty().filter { it.matches(Regex("fr-en-s[0-9]+[.]json")) }.sorted()
            .flatMap { f -> JSONObject(ctx.assets.open("packs/$f").bufferedReader().readText()).getJSONArray("levels").let { a -> (0 until a.length()).map(a::getJSONObject) } }
        val store = SqliteRecordStore(ctx)
        val today = LocalDate.now().toString()
        store.atomically {
            for (lv in levels.filter { it.getInt("ordinal") in range }) {
                val units = lv.getJSONArray("units")
                for (u in 0 until units.length()) {
                    val lessons = units.getJSONObject(u).getJSONArray("lessons")
                    for (k in 0 until lessons.length()) {
                        val key = "fr|" + lessons.getJSONObject(k).getString("id")
                        if (store.get("lesson", key) == null)
                            store.put(Record("lesson", key, JSONObject().put("n", 1).put("best", 90).put("last", today), false, System.currentTimeMillis(), dirty = true))
                    }
                }
                val testKey = "fr|" + lv.getInt("ordinal")
                if (withTests && store.get("level_test", testKey) == null)
                    store.put(Record("level_test", testKey, JSONObject().put("passed", true).put("best", 90), false, System.currentTimeMillis(), dirty = true))
            }
        }
        Log.i("QaStall", "levels $range lessons marked done" + if (withTests) ", tests passed" else " for a level-test run")
    }

    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    private companion object { const val STALL_MS = 200L }
}
