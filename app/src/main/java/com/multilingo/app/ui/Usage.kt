package com.multilingo.app.ui

/** Usage statistics of one session: the event's name and its data (content ids and numbers only). [score]: share right on the first try. [answered]: only for a session left unfinished, instead of a score. */
internal fun usageEvent(act: Activity, score: Int, seconds: Long, passed: Boolean? = null, complete: Boolean = false, answered: Int? = null): Pair<String, Map<String, Any>> {
    val level = when (act) { is Activity.Lesson -> act.level; is Activity.LevelTest -> act.level; is Activity.LessonTest -> act.level; is Activity.Episode -> act.level; is Activity.Bonus -> act.level; else -> null }
    val item = when (act) { is Activity.Lesson -> act.lessonId; is Activity.LessonTest -> act.lessonId; is Activity.Episode -> act.episodeId; else -> null }
    val data = buildMap<String, Any> {
        put("activity", act.source); put("seconds", seconds)
        if (answered == null) put("score", score) else put("answered", answered)
        level?.let { put("level", it) }
        item?.let { put("content_id", it) }
        if (act is Activity.Lesson) put("part", act.part.index + 1)
    }
    return when {
        answered != null -> "session_quit"
        act is Activity.LevelTest -> if (passed == true) "level_test_passed" else "level_test_failed"
        complete -> "lesson_completed" // the last part; earlier parts are session_done
        else -> "session_done"
    } to data
}
