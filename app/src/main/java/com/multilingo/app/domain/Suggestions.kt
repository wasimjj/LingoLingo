package com.multilingo.app.domain

import com.multilingo.app.data.ScenarioPack

/** When a learner finds the course too easy: which level to offer. Only ever a suggestion; the test decides. */
object JumpAdvice {
    const val LESSONS = 8
    const val GREAT = 95

    /**
     * The level this learner is probably at, or null when they are fine where they are. [recent]: first-try accuracy of first lesson
     * completions, oldest first. [strongJumps]: tests passed with at least [GREAT] % without doing that level's lessons; each one
     * doubles the next step (1, 2, 4, then 8 levels), so a strong learner gets to their level in a few tests.
     */
    fun level(current: Int, last: Int, recent: List<Int>, strongJumps: Int): Int? {
        val r = recent.takeLast(LESSONS)
        if (r.isNotEmpty() && r.average() < GREAT) return null
        if (strongJumps == 0 && r.size < LESSONS) return null
        return minOf(last, current + (1 shl minOf(strongJumps, 3))).takeIf { it > current }
    }
}

/** Why someone learns, and the kinds of conversation that help with it. The ids are stored: never change them. */
enum class Reason(val id: String, val categories: Set<String>) {
    TRAVEL("travel", setOf("transport", "hotel", "cafe", "shopping")),
    LIVING("living", setOf("everyday", "problems", "shopping", "transport")),
    WORK("work", setOf("work", "greetings")),
    PEOPLE("people", setOf("greetings", "everyday", "cafe")),
    STUDIES("studies", setOf("work", "everyday", "greetings")),
    FUN("fun", emptySet());

    /** The next conversations for this reason, not played yet, nearest to [level]: the newest open ones, then what opens next. For fun, any kind. */
    fun next(all: Collection<ScenarioPack>, played: Set<String>, level: Int, n: Int = 2): List<ScenarioPack> {
        val (open, later) = all.filter { it.id !in played && (categories.isEmpty() || it.category in categories) }.partition { it.unlockLevel <= level }
        return (open.sortedByDescending { it.unlockLevel } + later.sortedBy { it.unlockLevel }).take(n)
    }

    companion object { fun of(id: String) = entries.firstOrNull { it.id == id } }
}
