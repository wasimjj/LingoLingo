package com.multilingo.app

import android.content.Assets
import java.io.File
import org.json.JSONObject
import kotlin.native.HiddenFromObjC

object BuildConfig {
    /** Firebase settings { apiKey, projectId }; without the file the app has no accounts, like an Android build without google-services.json. */
    val firebase: JSONObject? by lazy { File(Assets.path("firebase.json")).takeIf { it.exists() }?.let { JSONObject(it.readText()) } }
    val API_BASE_URL: String get() = if (firebase != null) "firebase" else ""
    /** shortcut: the languages and drafts a debug build shows stay hidden, so a test build is what learners get. */
    @HiddenFromObjC // a macro in Apple's C headers
    const val DEBUG = false
    const val QA = false
    const val ANALYTICS = false
    const val GOOGLE_CLIENT_ID = ""
}
