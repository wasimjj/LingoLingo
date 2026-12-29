package com.multilingo.app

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

    @Test fun deletingTheAccountEndsTheSessionOnlyWhenTheServerConfirms() = runBlocking {
        val signedIn = Session("acc", "ana@example.com", "p1", "Ana", "a1", "r1")
        val offline = MemoryTokens(signedIn)
        val failing = ApiClient("http://server", offline, transport = { _, _, _, _ -> throw IOException("refused") })
        assertTrue(failing.deleteAccount() is ApiResult.Offline)
        assertEquals(signedIn, offline.stored) // still signed in: nothing was deleted

        val tokens = MemoryTokens(signedIn)
        val calls = mutableListOf<String>()
        val api = ApiClient("http://server", tokens, transport = { method, url, _, bearer ->
            calls += "$method ${url.removePrefix("http://server")} $bearer"; 204 to ""
        })
        assertTrue(api.deleteAccount() is ApiResult.Ok)
        assertEquals(listOf("DELETE /v1/me a1"), calls)
        assertNull(api.session)
        assertNull(tokens.stored)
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
        assertEquals(com.multilingo.app.i18n.UiText.Raw("String should have at least 10 characters"), r.message)
        assertTrue(ApiClient("", MemoryTokens()).login("a", "b") is ApiResult.Offline)
    }
}
