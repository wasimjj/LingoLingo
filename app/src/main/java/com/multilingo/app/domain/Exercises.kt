package com.multilingo.app.domain

import com.multilingo.app.data.ItemRef

/** One generated exercise. Every exercise refers to the [items] it tests, for mistake tracking. */
sealed interface Exercise {
    val items: List<ItemRef>
    /** Whether a wrong answer sends this exercise back to the end of the lesson. */
    val requeueOnMistake: Boolean get() = true
    val instruction: String

    /** Pick the target-language word that matches a native word; options show emoji pictures. */
    data class PictureSelect(
        val item: ItemRef,
        val prompt: String,
        val options: List<PictureOption>,
        val correctIndex: Int,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = "Which one is “$prompt”?"
    }

    data class PictureOption(val emoji: String, val target: String)

    /** Choose the translation. [fromTarget] = prompt is in the learned language (speakable). */
    data class SelectTranslation(
        val item: ItemRef,
        val prompt: String,
        val fromTarget: Boolean,
        val options: List<String>,
        val correctIndex: Int,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = if (fromTarget) "What does this mean?" else "How do you say this?"
    }

    /** Tap target/native pairs. Wrong pairings are recorded but the exercise never repeats. */
    data class MatchPairs(
        val pairs: List<Pair<String, String>>,
        val refs: List<ItemRef>,
        val leftOrder: List<Int>,
        val rightOrder: List<Int>,
    ) : Exercise {
        override val items get() = refs
        override val requeueOnMistake get() = false
        override val instruction get() = "Tap the matching pairs"
    }

    /** Build a sentence from tiles. [buildTarget] = answer is in the learned language. */
    data class WordBank(
        val item: ItemRef,
        val prompt: String,
        val buildTarget: Boolean,
        val bank: List<String>,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = "Translate this sentence"
    }

    /** Type the native translation of a target-language prompt. */
    data class TypeAnswer(
        val item: ItemRef,
        val prompt: String,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = "Write this in English"
    }

    /** Hear a sentence via text-to-speech and rebuild it from tiles. */
    data class ListenTap(
        val item: ItemRef,
        val audioText: String,
        val bank: List<String>,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = "Tap what you hear"
    }

    /** A target sentence with one word missing. */
    data class FillBlank(
        val item: ItemRef,
        val before: String,
        val after: String,
        val hint: String,
        val options: List<String>,
        val correctIndex: Int,
        val fullSentence: String,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = "Fill in the blank"
    }
}

/** What the learner submitted. */
sealed interface UserAnswer {
    data class Choice(val index: Int) : UserAnswer
    data class Text(val value: String) : UserAnswer
    data class Tokens(val tokens: List<String>) : UserAnswer
    /** Match pairs report their outcome when all pairs are matched. */
    data class MatchResult(val mismatchedRefs: Set<ItemRef>) : UserAnswer
    /** Learner skipped (e.g. "can't listen now"). Not counted for or against. */
    data object Skip : UserAnswer
}

object Grader {
    fun grade(exercise: Exercise, answer: UserAnswer): Grade = when (exercise) {
        is Exercise.PictureSelect -> choice(answer, exercise.correctIndex, exercise.options[exercise.correctIndex].target)
        is Exercise.SelectTranslation -> choice(answer, exercise.correctIndex, exercise.options[exercise.correctIndex])
        is Exercise.FillBlank -> choice(answer, exercise.correctIndex, exercise.fullSentence)
        is Exercise.TypeAnswer -> AnswerChecker.check((answer as? UserAnswer.Text)?.value.orEmpty(), exercise.accepted)
        is Exercise.WordBank -> tokens(answer, exercise.accepted)
        is Exercise.ListenTap -> tokens(answer, exercise.accepted)
        is Exercise.MatchPairs -> {
            val bad = (answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty()
            Grade(bad.isEmpty(), "", if (bad.isEmpty()) null else "Keep practicing those pairs")
        }
    }

    private fun choice(answer: UserAnswer, correctIndex: Int, correctText: String) =
        Grade((answer as? UserAnswer.Choice)?.index == correctIndex, correctText)

    // Tile answers must match exactly (after normalization). No typo tolerance, because tiles can't have typos.
    private fun tokens(answer: UserAnswer, accepted: List<String>): Grade {
        val given = AnswerChecker.normalize((answer as? UserAnswer.Tokens)?.tokens.orEmpty().joinToString(" "))
        val hit = accepted.firstOrNull { AnswerChecker.normalize(it) == given }
        return Grade(hit != null, hit ?: accepted.first())
    }
}
