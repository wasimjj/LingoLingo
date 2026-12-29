package com.multilingo.app.domain

/** Three short questions about a level, five answers each (1 to 5). Asked after the first unit of a level, for three levels at most. */
object Survey {
    /** Names in the statistics: never change one. */
    val QUESTIONS = listOf("like", "difficulty", "recommend")
    const val MAX_LEVELS = 3

    fun due(firstUnit: List<String>, completed: Set<String>, asked: Boolean, askedLevels: Int) =
        !asked && askedLevels < MAX_LEVELS && firstUnit.isNotEmpty() && completed.containsAll(firstUnit)
}
