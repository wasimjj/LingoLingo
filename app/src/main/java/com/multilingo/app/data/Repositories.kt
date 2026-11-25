package com.multilingo.app.data

import android.content.Context
import androidx.core.content.edit

/** Loads bundled courses from assets. Everything ships with the APK, so lessons work fully offline. */
class ContentRepository(private val context: Context) {

    data class LoadResult(val courses: List<Course>, val failures: List<String>)

    fun load(): LoadResult {
        val assets = context.assets
        val files = CourseParser.parseIndex(assets.open("courses/index.json").bufferedReader().use { it.readText() })
        val courses = ArrayList<Course>()
        val failures = ArrayList<String>()
        for (file in files) {
            try {
                courses += CourseParser.parseCourse(assets.open("courses/$file").bufferedReader().use { it.readText() })
            } catch (e: Exception) {
                failures += "$file: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return LoadResult(courses, failures)
    }
}

/** Saves the profile to SharedPreferences as a single JSON document. */
class ProfileStore(context: Context) {
    private val prefs = context.getSharedPreferences("multilingo_profile", Context.MODE_PRIVATE)

    fun load(): UserProfile = ProfileCodec.decode(prefs.getString(KEY, null))

    fun save(profile: UserProfile) {
        prefs.edit { putString(KEY, ProfileCodec.encode(profile)) }
    }

    fun clear() {
        prefs.edit { clear() }
    }

    private companion object {
        const val KEY = "profile_v1"
    }
}
