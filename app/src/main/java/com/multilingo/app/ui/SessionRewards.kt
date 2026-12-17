package com.multilingo.app.ui

import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.records.LessonDone
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.Achievement
import com.multilingo.app.domain.Boosts
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.PerfectRun
import com.multilingo.app.domain.Sparks
import java.time.LocalDate

internal class Earned(val sparks: Int, val boosts: List<String>, val waits: Boolean, val perfect: Int?, val perfectDone: Boolean,
                     val goalReached: Boolean, val goalMinutes: Int, val minutes: Int, val goalSparks: Int)

/**
 * Sparks and boosts for what a finished activity changed. Every reward has a once-only key, so nothing pays twice on any device.
 * Runs inside the same unit of saving as the activity.
 */
internal fun reward(repo: ProgressRepo, course: String, levels: List<LevelPack>, today: LocalDate, act: Activity?, now: Long, millisBefore: Long, before: CourseState, after: CourseState, lesson: LessonDone?,
                   firstPass: Boolean, newAch: List<Achievement>, streak: Int, bonus: Int?): Earned {
    var sparks = 0
    val partOnly = act is Activity.Lesson && lesson == null // part 1 or 2 of a lesson: no Sparks yet
    val boosts = ArrayList<String>()
    fun earn(key: String, n: Int, reason: String) { sparks += repo.earnSparks(key, n, reason) }
    fun boost(key: String, mult: Int, minutes: Int, source: String) { if (repo.addBoost(key, mult, minutes, source, now)) boosts += key }
    var perfect: Int? = null
    var perfectDone = false
    if (lesson?.first == true && act is Activity.Lesson) {
        earn("lesson|$course|${act.lessonId}", Sparks.LESSON + if (lesson.accuracy == 100) Sparks.PERFECT else 0, "lesson")
        val firsts = repo.firstCompletions()
        perfect = PerfectRun.count(firsts)
        perfectDone = PerfectRun.completes(firsts)
        if (perfectDone) { boost("perfect|${firsts.size}", 3, 60, "perfect"); earn("perfect|${firsts.size}", Sparks.PERFECT_RUN, "perfect") }
    }
    for (u in levels.flatMap { it.units }) {
        fun done(s: CourseState) = u.lessons.isNotEmpty() && u.lessons.all { it.id in s.completedLessons }
        if (done(after) && !done(before)) earn("unit|$course|${u.id}", Sparks.UNIT, "unit")
    }
    if (firstPass && act is Activity.LevelTest) earn("level|$course|${act.level}", Sparks.LEVEL_TEST, "level")
    newAch.forEach { earn("ach|${it.id}", Sparks.achievement(it.tier), "achievement") }
    Sparks.STREAKS.forEach { (days, n) -> if (streak >= days) earn("streak|$days", n, "streak") }
    if ((act == Activity.DailyReview || act == Activity.Mistakes) && repo.sparkEvents("review", today) < Sparks.REVIEWS_PER_DAY)
        earn("review|$today|${repo.sparkEvents("review", today)}", Sparks.REVIEW, "review")
    if (bonus != null) earn("bonus|" + java.util.UUID.randomUUID(), Sparks.bonus(bonus), "bonus")
    val goal = repo.goalPlan().on(today)
    val millis = repo.timeOn(today)
    val reached = goal > 0 && millisBefore < goal * 60_000L && millis >= goal * 60_000L
    if (reached) boost("goal|$today", 3, 120, "goal")
    // The goal's Sparks wait while a lesson is only partly done: they come with the whole lesson (or the next finished activity
    // that day), on the same reward screen. Once a day, by key. shortcut: a goal reached in a part left unfinished past midnight pays nothing.
    var goalSparks = 0
    if (goal > 0 && millis >= goal * 60_000L && !partOnly) {
        goalSparks = repo.earnSparks("goal|$today", Sparks.goal(goal), "goal")
        sparks += goalSparks
    }
    val waits = boosts.lastOrNull()?.let { k -> Boosts.at(repo.boosts(), now).waiting.any { it.boost.id == k } } ?: false
    return Earned(sparks, boosts, waits, perfect, perfectDone, reached, goal, (millis / 60_000).toInt(), goalSparks)
}
