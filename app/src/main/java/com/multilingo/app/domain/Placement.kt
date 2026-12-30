package com.multilingo.app.domain

import com.multilingo.app.data.Course
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.Sentence
import kotlin.random.Random

/** "What does this mean?" with a sentence of [level]. */
data class PlacementQuestion(val level: Int, val prompt: String, val options: List<String>, val correct: Int)

/**
 * Finds the level to start at in [QUESTIONS] questions: each one halves what is left. A right answer means the learner knows that
 * level; a wrong one, or "I don't know", means they start there or before. Only a suggestion: the learner can choose another level.
 */
data class Placement(val levels: List<Int>, val questions: Map<Int, PlacementQuestion>, private val lo: Int = 0, private val hi: Int = levels.lastIndex, val asked: Int = 0) {
    /** Null when the level is found. */
    val question: PlacementQuestion? get() = if (asked >= QUESTIONS || lo >= hi) null else questions[levels[(lo + hi) / 2]]
    /** The lowest level still possible, so nobody lands above what they showed. */
    val start: Int get() = levels.getOrElse(lo) { 1 }

    fun answer(right: Boolean): Placement = ((lo + hi) / 2).let { if (right) copy(lo = it + 1, asked = asked + 1) else copy(hi = it, asked = asked + 1) }

    companion object {
        const val QUESTIONS = 5
        private const val OPTIONS = 4

        fun of(levels: List<LevelPack>, course: Course, random: Random): Placement {
            val index = ItemIndex(course)
            val questions = levels.mapNotNull { l ->
                val all = l.test.sentences.mapNotNull(index::ref).filter { it.kind == ItemKind.SENTENCE }.mapNotNull { course.resolve(it) as? Sentence }.distinctBy { AnswerChecker.normalize(it.native) }
                if (all.size < OPTIONS) return@mapNotNull null
                // The longer half: a greeting is known, or guessed, without knowing the level.
                val asked = all.sortedByDescending { it.target.length }.take(maxOf(1, all.size / 2)).random(random)
                val same = (listOf(asked.native) + asked.nativeAlternatives).map(AnswerChecker::normalize).toSet()
                // Wrong answers of about the same length, so the length gives nothing away.
                val others = all.filter { it != asked && AnswerChecker.normalize(it.native) !in same }.sortedBy { kotlin.math.abs(it.native.length - asked.native.length) }.take(OPTIONS - 1)
                val options = (others.map { it.native } + asked.native).shuffled(random)
                PlacementQuestion(l.ordinal, asked.target, options, options.indexOf(asked.native))
            }.associateBy { it.level }
            return Placement(levels.map { it.ordinal }.sorted(), questions)
        }
    }
}
