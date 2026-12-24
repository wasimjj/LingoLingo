package com.multilingo.app.domain

import com.multilingo.app.BuildConfig

/** Totals the achievement rules look at. Built from progress records. */
data class LearnerStats(
    val lessonsCompleted: Int = 0,
    val perfectLessons: Int = 0,
    val checkpointsPassed: Int = 0,
    val levelsPassed: Int = 0,
    val longestStreak: Int = 0,
    val wordsLearned: Int = 0,
    val totalXp: Int = 0,
    val scenariosCompleted: Int = 0,
    val tutorConversations: Int = 0,
    val speakingExercises: Int = 0,
)

enum class AchievementTier { BRONZE, SILVER, GOLD }

/**
 * An achievement is data: an id, a tier and a rule. Titles and descriptions are UI strings looked up
 * by id in the interface language (Android string resources), so achievements are not tied to English.
 */
data class Achievement(val id: String, val tier: AchievementTier, val target: Int, val measure: (LearnerStats) -> Int) {
    fun progress(s: LearnerStats): Int = measure(s).coerceAtMost(target)
    fun unlocked(s: LearnerStats): Boolean = measure(s) >= target
}

/** [NEW]: unlocked, and not yet seen in the list of achievements. */
enum class AchievementState { LOCKED, IN_PROGRESS, NEW, UNLOCKED }

object Achievements {
    val all: List<Achievement> = listOf(
        Achievement("first_lesson", AchievementTier.BRONZE, 1) { it.lessonsCompleted },
        Achievement("lessons_10", AchievementTier.BRONZE, 10) { it.lessonsCompleted },
        Achievement("lessons_50", AchievementTier.SILVER, 50) { it.lessonsCompleted },
        Achievement("perfect_1", AchievementTier.BRONZE, 1) { it.perfectLessons },
        Achievement("perfect_10", AchievementTier.SILVER, 10) { it.perfectLessons },
        Achievement("checkpoint_1", AchievementTier.BRONZE, 1) { it.checkpointsPassed },
        Achievement("level_1", AchievementTier.SILVER, 1) { it.levelsPassed },
        Achievement("level_5", AchievementTier.GOLD, 5) { it.levelsPassed },
        Achievement("streak_3", AchievementTier.BRONZE, 3) { it.longestStreak },
        Achievement("streak_7", AchievementTier.SILVER, 7) { it.longestStreak },
        Achievement("streak_30", AchievementTier.GOLD, 30) { it.longestStreak },
        Achievement("words_50", AchievementTier.BRONZE, 50) { it.wordsLearned },
        Achievement("words_200", AchievementTier.SILVER, 200) { it.wordsLearned },
        Achievement("xp_500", AchievementTier.SILVER, 500) { it.totalXp },
        Achievement("scenario_1", AchievementTier.BRONZE, 1) { it.scenariosCompleted },
        Achievement("scenario_10", AchievementTier.SILVER, 10) { it.scenariosCompleted },
        Achievement("tutor_1", AchievementTier.BRONZE, 1) { it.tutorConversations },
        Achievement("speaker_20", AchievementTier.SILVER, 20) { it.speakingExercises },
    ).filter { it.id != "tutor_1" || BuildConfig.API_BASE_URL.isNotBlank() } // no server, no tutor to talk to

    fun state(a: Achievement, stats: LearnerStats, unlocked: Set<String>, new: Collection<String>): AchievementState = when {
        a.id in unlocked -> if (a.id in new) AchievementState.NEW else AchievementState.UNLOCKED
        a.progress(stats) > 0 -> AchievementState.IN_PROGRESS
        else -> AchievementState.LOCKED
    }

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** The one not reached yet that is closest, as a share of its target; ties go to the smaller target. Null when all are reached. */
    fun next(stats: LearnerStats): Achievement? = all.filter { !it.unlocked(stats) }
        .maxWithOrNull(compareBy<Achievement> { it.progress(stats).toFloat() / it.target }.thenByDescending { it.target })

    /** Achievements reached now that weren't unlocked before. */
    fun newlyUnlocked(stats: LearnerStats, alreadyUnlocked: Set<String>): List<Achievement> =
        all.filter { it.id !in alreadyUnlocked && it.unlocked(stats) }
}
