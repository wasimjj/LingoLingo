package com.multilingo.app.data

import com.multilingo.app.domain.StreakState
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val dailyGoalXp: Int = 20,
    val sound: Boolean = true,
    val haptics: Boolean = true,
    val listeningExercises: Boolean = true,
    val autoPlayAudio: Boolean = true,
    val speechRate: Float = 1.0f,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val textScale: Float = 1.0f,
    val highContrast: Boolean = false,
    val reduceMotion: Boolean = false,
)

data class LessonRecord(val timesCompleted: Int = 0, val bestAccuracy: Int = 0)

data class CourseProgress(
    val lessons: Map<String, LessonRecord> = emptyMap(),
    /** Units before this index were skipped via "I know some basics" and are open but not completed. */
    val startUnit: Int = 0,
) {
    fun isCompleted(lessonId: String) = (lessons[lessonId]?.timesCompleted ?: 0) > 0
}

data class Mistake(val courseId: String, val ref: ItemRef, val count: Int, val lastMissedEpochDay: Long)

data class UserProfile(
    val onboarded: Boolean = false,
    val name: String = "",
    val activeCourseId: String? = null,
    val courses: Map<String, CourseProgress> = emptyMap(),
    val totalXp: Int = 0,
    val xpByDay: Map<LocalDate, Int> = emptyMap(),
    val streak: StreakState = StreakState(),
    val mistakes: List<Mistake> = emptyList(),
    val settings: Settings = Settings(),
    /** Native / interface / translation / pronunciation languages (independent roles). */
    val languages: LanguagePrefs = LanguagePrefs(),
    /** Why they learn ([com.multilingo.app.domain.Reason] id); blank until answered. */
    val why: String = "",
    /** Usage statistics allowed; null until asked. */
    val shareUsage: Boolean? = null,
) {
    fun progressFor(courseId: String) = courses[courseId] ?: CourseProgress()
    fun xpOn(day: LocalDate) = xpByDay[day] ?: 0
    fun mistakesFor(courseId: String) = mistakes.filter { it.courseId == courseId }
}

enum class LessonStatus { LOCKED, AVAILABLE, COMPLETED }

/** Lessons unlock in order. Units below [CourseProgress.startUnit] are open from the start. */
fun lessonStatus(course: Course, progress: CourseProgress, lessonId: String): LessonStatus {
    if (progress.isCompleted(lessonId)) return LessonStatus.COMPLETED
    val idx = course.lessonIndex(lessonId)
    if (idx < 0) return LessonStatus.LOCKED
    if (idx == 0) return LessonStatus.AVAILABLE
    val unitIdx = course.unitIndexOf(lessonId)
    if (unitIdx < progress.startUnit) return LessonStatus.AVAILABLE
    val firstOfStartUnit = course.units.getOrNull(progress.startUnit)?.lessons?.firstOrNull()?.id
    if (lessonId == firstOfStartUnit) return LessonStatus.AVAILABLE
    return if (progress.isCompleted(course.lessons[idx - 1].id)) LessonStatus.AVAILABLE else LessonStatus.LOCKED
}

/** The lesson the learner should do next, or null if the course is complete. */
fun nextLesson(course: Course, progress: CourseProgress): Lesson? {
    val start = course.units.getOrNull(progress.startUnit)?.lessons?.firstOrNull()?.let { course.lessonIndex(it.id) } ?: 0
    return course.lessons.drop(start).firstOrNull { !progress.isCompleted(it.id) }
        ?: course.lessons.firstOrNull { !progress.isCompleted(it.id) }
}

/** JSON (de)serialization for [UserProfile]. Unknown or corrupt fields fall back to defaults. */
object ProfileCodec {
    const val VERSION = 1

    fun encode(p: UserProfile): String = JSONObject().apply {
        put("v", VERSION)
        put("onboarded", p.onboarded)
        put("name", p.name)
        p.activeCourseId?.let { put("activeCourseId", it) }
        put("totalXp", p.totalXp)
        put("courses", JSONObject().apply {
            p.courses.forEach { (id, cp) ->
                put(id, JSONObject().apply {
                    put("startUnit", cp.startUnit)
                    put("lessons", JSONObject().apply {
                        cp.lessons.forEach { (lid, r) ->
                            put(lid, JSONObject().put("n", r.timesCompleted).put("best", r.bestAccuracy))
                        }
                    })
                })
            }
        })
        put("xpByDay", JSONObject().apply { p.xpByDay.forEach { (d, xp) -> put(d.toString(), xp) } })
        put("streak", JSONObject().apply {
            put("current", p.streak.current)
            put("longest", p.streak.longest)
            put("freezes", p.streak.freezes)
            p.streak.lastActive?.let { put("last", it.toString()) }
        })
        put("mistakes", JSONArray().apply {
            p.mistakes.forEach {
                put(JSONObject().put("c", it.courseId).put("k", it.ref.key).put("n", it.count).put("d", it.lastMissedEpochDay))
            }
        })
        put("langs", JSONObject().apply {
            put("native", p.languages.native); put("ui", p.languages.ui)
            p.languages.translation?.let { put("translation", it) }
            p.languages.pronunciation?.let { put("pronunciation", it) }
        })
        put("settings", JSONObject().apply {
            val s = p.settings
            put("goal", s.dailyGoalXp); put("sound", s.sound); put("haptics", s.haptics)
            put("listening", s.listeningExercises); put("autoplay", s.autoPlayAudio)
            put("rate", s.speechRate.toDouble()); put("theme", s.theme.name); put("textScale", s.textScale.toDouble())
            put("contrast", s.highContrast); put("reduceMotion", s.reduceMotion)
        })
    }.toString()

    fun decode(json: String?): UserProfile {
        if (json.isNullOrBlank()) return UserProfile()
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return UserProfile()
        val d = Settings()
        val s = o.optJSONObject("settings")
        val settings = if (s == null) d else Settings(
            dailyGoalXp = s.optInt("goal", d.dailyGoalXp).coerceIn(1, 200),
            sound = s.optBoolean("sound", d.sound),
            haptics = s.optBoolean("haptics", d.haptics),
            listeningExercises = s.optBoolean("listening", d.listeningExercises),
            autoPlayAudio = s.optBoolean("autoplay", d.autoPlayAudio),
            speechRate = s.optDouble("rate", d.speechRate.toDouble()).toFloat().coerceIn(0.5f, 1.5f),
            theme = runCatching { ThemeMode.valueOf(s.optString("theme")) }.getOrDefault(d.theme),
            textScale = s.optDouble("textScale", d.textScale.toDouble()).toFloat().coerceIn(0.85f, 1.6f),
            highContrast = s.optBoolean("contrast", d.highContrast),
            reduceMotion = s.optBoolean("reduceMotion", d.reduceMotion),
        )
        val courses = HashMap<String, CourseProgress>()
        o.optJSONObject("courses")?.let { co ->
            co.keys().forEach { id ->
                val c = co.optJSONObject(id) ?: return@forEach
                val lessons = HashMap<String, LessonRecord>()
                c.optJSONObject("lessons")?.let { lo ->
                    lo.keys().forEach { lid ->
                        lo.optJSONObject(lid)?.let { lessons[lid] = LessonRecord(it.optInt("n"), it.optInt("best")) }
                    }
                }
                courses[id] = CourseProgress(lessons, c.optInt("startUnit", 0).coerceAtLeast(0))
            }
        }
        val xpByDay = HashMap<LocalDate, Int>()
        o.optJSONObject("xpByDay")?.let { xo ->
            xo.keys().forEach { k -> runCatching { LocalDate.parse(k) }.getOrNull()?.let { xpByDay[it] = xo.optInt(k) } }
        }
        val st = o.optJSONObject("streak")
        val streak = if (st == null) StreakState() else StreakState(
            current = st.optInt("current"),
            longest = st.optInt("longest"),
            lastActive = st.optString("last", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            freezes = st.optInt("freezes"),
        )
        val mistakes = ArrayList<Mistake>()
        o.optJSONArray("mistakes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i) ?: continue
                val ref = ItemRef.parse(m.optString("k")) ?: continue
                mistakes += Mistake(m.optString("c"), ref, m.optInt("n", 1), m.optLong("d"))
            }
        }
        val lo = o.optJSONObject("langs")
        val languages = if (lo == null) LanguagePrefs() else LanguagePrefs(
            native = lo.optString("native", "en").ifBlank { "en" },
            ui = lo.optString("ui", "en").ifBlank { "en" },
            translation = lo.optString("translation", "").ifBlank { null },
            pronunciation = lo.optString("pronunciation", "").ifBlank { null },
        )
        return UserProfile(
            languages = languages,
            onboarded = o.optBoolean("onboarded"),
            name = o.optString("name", ""),
            activeCourseId = o.optString("activeCourseId", "").ifBlank { null },
            courses = courses,
            totalXp = o.optInt("totalXp"),
            xpByDay = xpByDay,
            streak = streak,
            mistakes = mistakes,
            settings = settings,
        )
    }
}
