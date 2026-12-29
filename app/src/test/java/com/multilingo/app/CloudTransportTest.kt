package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.RecordSync
import com.multilingo.app.data.records.RecordSyncResult
import com.multilingo.app.net.ApiClient
import com.multilingo.app.net.ApiResult
import com.multilingo.app.net.CloudTransport
import com.multilingo.app.net.HttpTransport
import com.multilingo.app.net.Session
import com.multilingo.app.net.TokenStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Base64

/** Just enough of Firebase's login and Firestore for one account. */
private class FakeFirebase : ApiClient.Transport {
    val log = ArrayList<JSONObject>() // documents, in the order of their time
    var clock = 1_800_000_000_000L
    var valid = "t1"
    var exists = true
    var signedInAt = clock

    private fun token() = "h." + Base64.getUrlEncoder().withoutPadding().encodeToString(
        JSONObject().put("user_id", "u1").put("email", "a@example.com").put("auth_time", signedInAt / 1000).put("n", valid).toString().toByteArray()) + ".s"
    private fun refused(status: Int, message: String) = status to JSONObject().put("error", JSONObject().put("message", message)).toString()

    override fun send(method: String, url: String, body: String?, bearer: String?): Pair<Int, String> {
        val o = JSONObject(body!!)
        clock += 10
        return when {
            ":signUp" in url || ":signInWithPassword" in url ->
                if (!exists || o.getString("password") != "right-password") refused(400, "INVALID_LOGIN_CREDENTIALS")
                else 200 to JSONObject().put("idToken", token()).put("refreshToken", "r").toString()
            "securetoken" in url -> if (!exists) refused(400, "USER_NOT_FOUND") else { valid += "+"; 200 to JSONObject().put("id_token", token()).put("refresh_token", "r").toString() }
            ":delete" in url -> { exists = false; 200 to "{}" }
            bearer != token() -> refused(401, "UNAUTHENTICATED")
            ":runQuery" in url -> {
                val q = o.getJSONObject("structuredQuery")
                val from = q.getJSONObject("where").getJSONObject("fieldFilter").getJSONObject("value").getString("timestampValue")
                val after = q.optJSONObject("startAt")?.getJSONArray("values")?.getJSONObject(1)?.getString("referenceValue")
                val rows = log.filter { Instant.parse(at(it)) >= Instant.parse(from) }.let { l -> if (after == null) l else l.drop(l.indexOfFirst { it.getString("name") == after } + 1) }
                    .take(q.getInt("limit"))
                val now = Instant.ofEpochMilli(clock).toString()
                200 to (if (rows.isEmpty()) JSONArray().put(JSONObject().put("readTime", now)) else JSONArray(rows.map { JSONObject().put("document", it).put("readTime", now) })).toString()
            }
            ":commit" in url -> {
                val writes = o.getJSONArray("writes")
                for (i in 0 until writes.length()) {
                    val w = writes.getJSONObject(i)
                    if (w.has("delete")) log.removeAll { it.getString("name") == w.getString("delete") }
                    else log.add(w.getJSONObject("update").also { d ->
                        assertTrue(d.getJSONObject("fields").getJSONObject("c").getString("stringValue").length <= 200_000)
                        d.getJSONObject("fields").put("at", JSONObject().put("timestampValue", Instant.ofEpochMilli(clock).toString()))
                    })
                }
                200 to JSONObject().put("commitTime", Instant.ofEpochMilli(clock).toString()).toString()
            }
            else -> refused(404, "NOT_FOUND")
        }
    }
    private fun at(d: JSONObject) = d.getJSONObject("fields").getJSONObject("at").getString("timestampValue")
}

private class CloudDevice(transport: ApiClient.Transport, startClock: Long) {
    var clock = startClock
    val store = InMemoryRecordStore()
    val repo = ProgressRepo(store, clock = { clock }, today = { LocalDate.of(2026, 12, 29) })
    var kept: Session? = null
    val api = ApiClient(CloudTransport.BASE, object : TokenStore {
        override fun load() = kept
        override fun save(session: Session?) { kept = session }
    }, transport)
    val sync = RecordSync(api, store)
    fun syncNow() = runBlocking { sync.sync() }
}

class CloudTransportTest {
    private val fake = FakeFirebase()
    private fun device(clock: Long = 1_000) = CloudDevice(CloudTransport("k", "p", fake, now = { fake.clock }), clock)
    private fun CloudDevice.signIn() = runBlocking { api.login("a@example.com", "right-password") }

    @Test fun twoDevicesShareAnAccountWithoutChatter() {
        val phone = device(); val web = device(2_000)
        assertTrue(runBlocking { phone.api.login("a@example.com", "nope") } is ApiResult.Failure)
        assertTrue(phone.signIn() is ApiResult.Ok); web.signIn()
        assertEquals("a", phone.kept!!.profileName)
        phone.repo.recordMistake("fr", "fr.v.bonjour", "vocabulary"); phone.repo.completeLesson("fr", "k1", 90); phone.repo.addXp("fr", 10, "Lesson")
        web.repo.completeLesson("fr", "k1", 60); web.repo.completeLesson("fr", "k2", 70)
        assertTrue(phone.syncNow() is RecordSyncResult.Done)
        assertTrue(web.syncNow() is RecordSyncResult.Done)
        web.clock = 3_000; web.repo.clearMistake("fr", "fr.v.bonjour")
        web.syncNow(); phone.syncNow()
        for (d in listOf(phone, web)) {
            assertEquals(setOf("k1", "k2"), d.repo.courseState("fr").completedLessons)
            assertEquals(90, d.repo.lessonBest("fr", "k1")); assertEquals(10, d.repo.totalXp()); assertTrue(d.repo.mistakes("fr").isEmpty())
        }
        val entries = fake.log.size
        repeat(3) { phone.syncNow(); web.syncNow() }
        assertEquals("nothing changed, nothing sent", entries, fake.log.size)
        // Improving a score again right after a sync: the older entry read once more must not bring anything back.
        phone.clock = 4_000; phone.repo.completeLesson("fr", "k2", 100); phone.syncNow()
        assertEquals(entries + 1, fake.log.size)
        web.syncNow(); assertEquals(100, web.repo.lessonBest("fr", "k2")); assertEquals(entries + 1, fake.log.size)
        assertTrue(phone.sync.serverTime in 1_800_000_000_000L..fake.clock)
    }

    @Test fun manyRecordsAndManyEntriesArriveComplete() {
        val phone = device(); phone.signIn()
        for (i in 0 until 1_200) phone.repo.recordMistake("fr", "fr.v.word$i", "vocabulary")
        assertTrue(phone.syncNow() is RecordSyncResult.Done)
        for (i in 0 until 130) { phone.clock++; fake.clock += 120_000; phone.repo.recordMistake("fr", "fr.v.later$i", "vocabulary"); phone.syncNow() } // more than one page
        val other = device(); other.signIn()
        assertEquals(1_330, (other.syncNow() as RecordSyncResult.Done).pulled)
        assertEquals(1_330, other.repo.mistakes("fr").size)
    }

    @Test fun anExpiredLoginIsRenewedAndADeletedAccountSignsOut() {
        val phone = device(); phone.signIn(); phone.repo.completeLesson("fr", "k1", 90); phone.syncNow()
        phone.kept = phone.kept!!.copy(accessToken = "") // as after a restart
        val restarted = CloudDevice(CloudTransport("k", "p", fake, now = { fake.clock }), 1_000).also { it.signIn() }
        fake.valid = "someone renewed" // the token in memory is out of date now
        assertTrue(restarted.syncNow() is RecordSyncResult.Done)
        // Deleting needs a fresh sign-in, and until then nothing is touched.
        fake.clock += 600_000
        assertEquals(403, (runBlocking { restarted.api.deleteAccount() } as ApiResult.Failure).status)
        assertTrue(fake.log.isNotEmpty())
        fake.signedInAt = fake.clock; restarted.signIn()
        assertTrue(runBlocking { restarted.api.deleteAccount() } is ApiResult.Ok)
        assertTrue(fake.log.isEmpty()); assertNull(restarted.kept)
        phone.repo.completeLesson("fr", "k3", 90)
        fake.valid = "x"
        assertTrue(phone.syncNow() is RecordSyncResult.Failed); assertNull(phone.kept)
        assertEquals(setOf("k1", "k3"), phone.repo.courseState("fr").completedLessons) // the phone keeps its progress
    }

    /** Real Firebase, with the test account and lesson of web/test/together.mjs. */
    @Test fun theWebsitesAccountOnTheRealFirebase() {
        val email = System.getenv("SPEAKO_TEST_EMAIL"); assumeTrue(email != null)
        val phone = CloudDevice(CloudTransport(System.getenv("SPEAKO_TEST_KEY"), System.getenv("SPEAKO_TEST_PROJECT"), HttpTransport()), System.currentTimeMillis())
        phone.repo.completeLesson("fr", "from-the-app", 95)
        assertTrue(runBlocking { phone.api.login(email, System.getenv("SPEAKO_TEST_PASSWORD")) } is ApiResult.Ok)
        assertTrue(phone.syncNow() is RecordSyncResult.Done)
        assertEquals(setOf("from-the-web", "from-the-app"), phone.repo.courseState("fr").completedLessons)
        assertEquals(40, phone.repo.totalXp())
    }
}
