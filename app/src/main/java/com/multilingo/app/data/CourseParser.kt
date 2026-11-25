package com.multilingo.app.data

import org.json.JSONArray
import org.json.JSONObject

class CourseFormatException(message: String) : Exception(message)

/** Parses the bundled course JSON format (see assets/courses and README). Pure: no Android APIs beyond org.json. */
object CourseParser {

    fun parseIndex(json: String): List<String> {
        val arr = JSONObject(json).optJSONArray("courses") ?: throw CourseFormatException("index.json has no 'courses' array")
        return arr.strings()
    }

    fun parseCourse(json: String): Course {
        val root = JSONObject(json)
        val id = root.requireString("id")
        val units = root.optJSONArray("units")?.objects()?.map(::parseUnit).orEmpty()
        if (units.isEmpty()) throw CourseFormatException("Course '$id' has no units")
        val seen = HashSet<String>()
        units.flatMap { it.lessons }.forEach {
            if (!seen.add(it.id)) throw CourseFormatException("Duplicate lesson id '${it.id}' in course '$id'")
        }
        return Course(
            id = id,
            title = root.requireString("title"),
            nativeTitle = root.optString("nativeTitle", root.getString("title")),
            locale = root.optString("locale", id),
            flag = root.optString("flag", "🏳️"),
            units = units,
        )
    }

    private fun parseUnit(o: JSONObject): CourseUnit {
        val id = o.requireString("id")
        val lessons = o.optJSONArray("lessons")?.objects()?.map(::parseLesson).orEmpty()
        if (lessons.isEmpty()) throw CourseFormatException("Unit '$id' has no lessons")
        return CourseUnit(
            id = id,
            title = o.requireString("title"),
            description = o.optString("description", ""),
            tip = o.optString("tip", ""),
            lessons = lessons,
        )
    }

    private fun parseLesson(o: JSONObject): Lesson {
        val id = o.requireString("id")
        val words = o.optJSONArray("words")?.objects()?.map {
            Word(
                target = it.requireString("t"),
                native = it.requireString("n"),
                emoji = it.optString("e", "").ifBlank { null },
                nativeAlternatives = it.optJSONArray("nAlt")?.strings().orEmpty(),
            )
        }.orEmpty()
        val sentences = o.optJSONArray("sentences")?.objects()?.map {
            Sentence(
                target = it.requireString("t"),
                native = it.requireString("n"),
                nativeAlternatives = it.optJSONArray("nAlt")?.strings().orEmpty(),
                targetAlternatives = it.optJSONArray("tAlt")?.strings().orEmpty(),
            )
        }.orEmpty()
        if (words.size < 2) throw CourseFormatException("Lesson '$id' needs at least 2 words")
        return Lesson(id, o.requireString("title"), words, sentences)
    }

    private fun JSONObject.requireString(key: String): String {
        val v = optString(key, "")
        if (v.isBlank()) throw CourseFormatException("Missing '$key' in ${toString().take(80)}")
        return v
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
