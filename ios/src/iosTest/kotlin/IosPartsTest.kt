import android.content.Context
import com.multilingo.app.data.PackFiles
import com.multilingo.app.data.Updates
import com.multilingo.app.data.records.Record
import com.multilingo.app.data.records.SqliteRecordStore
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import platform.Foundation.NSTemporaryDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The parts written for iOS only; the shared code has the Android app's tests. */
class IosPartsTest {
    @Test fun jsonReadsAndWritesLikeAndroid() {
        val o = JSONObject("""{"a":1,"b":[true,null,2.5],"c":"é \"x\" \u00e9\n","d":{"e":4294967296},"f":3.0}""")
        assertEquals(1, o.getInt("a")); assertEquals("1", o.getString("a")); assertEquals(4294967296L, o.getJSONObject("d").getLong("e"))
        assertEquals("é \"x\" é\n", o.getString("c")); assertTrue(o.getJSONArray("b").isNull(1)); assertEquals("", o.optString("none"))
        assertEquals("""{"a":1,"b":[true,null,2.5],"c":"é \"x\" é\n","d":{"e":4294967296},"f":3}""", o.toString())
        assertEquals("[1,\"a\"]", JSONArray(listOf(1, "a")).toString())
        for (bad in listOf("", "{", "[1,]", "{\"a\"}", "<html>", "{} x", "\"open")) assertFailsWith<JSONException>(bad) { JSONObject(bad) }
    }

    @Test fun formatFillsTheAppsPlaceholders() {
        assertEquals("2 of 10: a 50%", "%1\$d of %2\$d: %3\$s 50%%".format(2, 10, "a"))
        assertEquals("1:05 0.5 -1.3 0a", "%d:%02d %.1f %.1f %02x".format(1, 5, 0.5f, -1.25001, 10.toByte()))
    }

    @Test fun weeksStartOnMonday() {
        val d = LocalDate.of(2026, 12, 30)
        assertEquals("2026-12-28", d.with(DayOfWeek.MONDAY).toString()); assertEquals("2027-01-03", d.with(DayOfWeek.SUNDAY).toString())
    }

    @Test fun packsAreStoredOnlyWhenTheChecksumFits() {
        val dir = File(NSTemporaryDirectory() + "packs-test"); val f = PackFiles(dir)
        val sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad" // SHA-256 of "abc"
        assertTrue(f.storeVerified("a.json", "abc".encodeToByteArray(), sha, 3)); assertEquals("abc", f.read("a.json"))
        assertFalse(f.storeVerified("a.json", "abd".encodeToByteArray(), sha)); assertEquals("abc", f.read("a.json"))
        assertFalse(f.replace("../x.json", ByteArray(1))); assertNull(f.read("../x.json"))
        dir.delete()
    }

    @Test fun recordsSurviveReopeningAndAFailedGroupLeavesNothing() {
        val context = Context()
        fun rec(k: String, ts: Long) = Record("test", k, JSONObject().put("v", ts), false, ts, true)
        val a = SqliteRecordStore(context); a.clear()
        a.put(rec("a", 1)); a.put(rec("a", 2)); a.setCursor(7)
        assertFailsWith<IllegalStateException> { a.atomically { a.put(rec("b", 1)); error("stop") } }
        val b = SqliteRecordStore(context)
        assertEquals(listOf("a" to 2L), b.all("test").map { it.key to it.data.getLong("v") }); assertEquals(7, b.cursor())
        b.markClean(listOf(rec("a", 1))); assertEquals(1, b.dirty(10).size)
        b.markClean(listOf(rec("a", 2))); assertEquals(0, b.dirty(10).size)
        b.clear()
    }

    @Test fun onlyAHigherStoreVersionIsAnUpdate() {
        assertTrue(Updates.newer("1.10.0", "1.9")); assertFalse(Updates.newer("1.1", "1.1.0")); assertFalse(Updates.newer("1.1.4", "1.2"))
    }
}
