package com.multilingo.app

import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.Mistake
import com.multilingo.app.data.ProfileCodec
import com.multilingo.app.data.ProfileMerge
import com.multilingo.app.data.ProgressSync
import com.multilingo.app.data.Settings
import com.multilingo.app.data.SyncOutcome
import com.multilingo.app.data.UserProfile
import com.multilingo.app.domain.StreakState
import com.multilingo.app.net.ApiClient
import com.multilingo.app.net.ApiResult
import com.multilingo.app.net.Session
import com.multilingo.app.net.TokenStore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class ProfileMergeTest {
    private val d1 = LocalDate.of(2026, 11, 20)
    private val d2 = d1.plusDays(1)
    private val ref = ItemRef("fr-u1-l1", ItemKind.WORD, 0)

    @Test fun mergesProgressWithoutLosingWork() {
        val phone = UserProfile(
            onboarded = true, name = "Ana", activeCourseId = "fr", totalXp = 30,
            courses = mapOf("fr" to CourseProgress(mapOf("a" to LessonRecord(2, 80), "b" to LessonRecord(1, 100)))),
            xpByDay = mapOf(d1 to 10, d2 to 20),
            streak = StreakState(current = 2, longest = 2, lastActive = d2, freezes = 0),
            mistakes = listOf(Mistake("fr", ref, 1, d2.toEpochDay())),
            settings = Settings(dailyGoalXp = 30),
        )
        val tablet = UserProfile(
            onboarded = true, name = "Other", activeCourseId = "es", totalXp = 25,
            courses = mapOf("fr" to CourseProgress(mapOf("a" to LessonRecord(3, 70), "c" to LessonRecord(1, 60))),
                "es" to CourseProgress(mapOf("x" to LessonRecord(1, 90)))),
            xpByDay = mapOf(d1 to 25),
            streak = StreakState(current = 5, longest = 9, lastActive = d1, freezes = 1),
            mistakes = listOf(Mistake("fr", ref, 4, d1.toEpochDay())),
            settings = Settings(dailyGoalXp = 10),
        )
        val m = ProfileMerge.merge(phone, tablet)
        assertEquals(LessonRecord(3, 80), m.courses["fr"]!!.lessons["a"])
        assertEquals(setOf("a", "b", "c"), m.courses["fr"]!!.lessons.keys)
        assertTrue(m.courses.containsKey("es"))
        assertEquals(mapOf(d1 to 25, d2 to 20), m.xpByDay)
        assertEquals(30, m.totalXp)
        // Most recent practice wins the current streak; longest keeps the best ever.
        assertEquals(2, m.streak.current)
        assertEquals(9, m.streak.longest)
        assertEquals(1, m.mistakes.size)
        assertEquals(4, m.mistakes[0].count)
        assertEquals(d2.toEpochDay(), m.mistakes[0].lastMissedEpochDay)
        // Device preferences stay local.
        assertEquals("Ana", m.name)
        assertEquals("fr", m.activeCourseId)
        assertEquals(30, m.settings.dailyGoalXp)
    }

    @Test fun mergeIsIdempotent() {
        val p = UserProfile(onboarded = true, totalXp = 5, xpByDay = mapOf(d1 to 5),
            courses = mapOf("fr" to CourseProgress(mapOf("a" to LessonRecord(1, 50)))))
        assertEquals(p, ProfileMerge.merge(p, p))
        assertEquals(p, ProfileMerge.merge(p, UserProfile()))
    }
}

class ApiClientTest {
    private class MemoryTokens(var stored: Session? = null) : TokenStore {
        override fun load() = stored
        override fun save(session: Session?) { stored = session }
    }

    private fun sessionJson(access: String, refresh: String) = JSONObject()
        .put("access_token", access).put("refresh_token", refresh)
        .put("account", JSONObject().put("id", "acc").put("email", "ana@example.com")
            .put("profiles", org.json.JSONArray().put(JSONObject().put("id", "p1").put("display_name", "Ana"))))
        .toString()

    @Test fun loginStoresSessionAndRefreshesExpiredAccessToken() = runBlocking {
        val tokens = MemoryTokens()
        val calls = mutableListOf<String>()
        val api = ApiClient("http://server", tokens, transport = { method, url, _, bearer ->
            calls += "$method ${url.removePrefix("http://server")} ${bearer ?: "-"}"
            when {
                url.endsWith("/v1/auth/login") -> 200 to sessionJson("access1", "refresh1")
                url.endsWith("/v1/auth/refresh") -> 200 to sessionJson("access2", "refresh2")
                url.endsWith("/progress") && bearer == "access1" -> 401 to """{"detail":"Session expired"}"""
                url.endsWith("/progress") -> 200 to """{"version":3,"schema":"profile_v1","data":{"totalXp":7}}"""
                else -> 404 to "{}"
            }
        })
        val login = api.login("ana@example.com", "pw")
        assertTrue(login is ApiResult.Ok)
        assertEquals("refresh1", tokens.stored!!.refreshToken)

        val progress = api.getProgress()
        assertTrue(progress is ApiResult.Ok)
        assertEquals(3, (progress as ApiResult.Ok).value.version)
        assertEquals("refresh2", tokens.stored!!.refreshToken) // rotated token persisted
        assertEquals(listOf("POST /v1/auth/login -", "GET /v1/profiles/p1/progress access1",
            "POST /v1/auth/refresh -", "GET /v1/profiles/p1/progress access2"), calls)
    }

    @Test fun revokedRefreshTokenSignsOut() = runBlocking {
        val tokens = MemoryTokens(Session("acc", "ana@example.com", "p1", "Ana", "", "old"))
        val api = ApiClient("http://server", tokens, transport = { _, url, _, _ ->
            if (url.endsWith("/refresh")) 401 to """{"detail":"Session expired"}""" else 401 to "{}"
        })
        val r = api.getProgress()
        assertTrue(r is ApiResult.Failure && r.status == 401)
        assertNull(api.session)
        assertNull(tokens.stored)
    }

    @Test fun networkErrorsAreOfflineAndValidationMessagesAreReadable() = runBlocking {
        val offline = ApiClient("http://server", MemoryTokens(), transport = { _, _, _, _ -> throw IOException("refused") })
        assertTrue(offline.login("a@b.c", "x") is ApiResult.Offline)
        val invalid = ApiClient("http://server", MemoryTokens(), transport = { _, _, _, _ ->
            422 to """{"detail":[{"msg":"String should have at least 10 characters"}]}"""
        })
        val r = invalid.register("a@b.c", "short", "A", "en") as ApiResult.Failure
        assertEquals("String should have at least 10 characters", r.message)
        assertTrue(ApiClient("", MemoryTokens()).login("a", "b") is ApiResult.Offline)
    }

    @Test fun syncMergesServerCopyOnConflict() = runBlocking {
        val day = LocalDate.of(2026, 11, 25)
        val server = UserProfile(onboarded = true, totalXp = 50, xpByDay = mapOf(day.minusDays(1) to 50))
        val puts = mutableListOf<Int>()
        val tokens = MemoryTokens(Session("acc", "e", "p1", "Ana", "tok", "r"))
        val api = ApiClient("http://server", tokens, transport = { method, _, body, _ ->
            if (method == "GET") 200 to """{"version":1,"schema":"profile_v1","data":{}}"""
            else {
                val base = JSONObject(body!!).getInt("base_version")
                puts += base
                if (base == 1) 409 to JSONObject().put("version", 2).put("schema", "profile_v1")
                    .put("data", JSONObject(ProfileCodec.encode(server))).toString()
                else 200 to JSONObject().put("version", 3).put("schema", "profile_v1").put("data", JSONObject(body).getJSONObject("data")).toString()
            }
        })
        val local = UserProfile(onboarded = true, totalXp = 10, xpByDay = mapOf(day to 10))
        val out = ProgressSync(api).sync(local) as SyncOutcome.Synced
        assertEquals(listOf(1, 2), puts)
        assertEquals(3, out.version)
        assertEquals(50, out.profile.totalXp)
        assertEquals(mapOf(day to 10, day.minusDays(1) to 50), out.profile.xpByDay)
    }
}
