package com.multilingo.app.domain

import com.multilingo.app.data.ItemRef

/** One generated exercise. Every exercise refers to the [items] it tests, for mistake tracking. */
sealed interface Exercise {
    val items: List<ItemRef>
    /** Whether a wrong answer sends this exercise back to the end of the lesson. */
    val requeueOnMistake: Boolean get() = true
    /** What to do, as a code; the UI shows it in the interface language. */
    val instruction: Instruction

    /** Pick the target-language word that matches a native word; options show emoji pictures. */
    data class PictureSelect(
        val item: ItemRef,
        val prompt: String,
        val options: List<PictureOption>,
        val correctIndex: Int,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = Instruction.PICTURE_SELECT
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
        override val instruction get() = if (fromTarget) Instruction.MEANING else Instruction.SAY_IN_TARGET
    }

    /**
     * Say a sentence out loud. The app's speech recognizer turns speech into text, which is graded with
     * the usual accent/typo tolerance plus a small similarity margin for recognition errors.
     * Never requeued: recognizers make mistakes the learner didn't.
     */
    data class Speak(
        val item: ItemRef,
        val text: String,
        val translation: String,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val requeueOnMistake get() = false
        override val instruction get() = Instruction.SPEAK
    }

    /**
     * Fill in a small crossword from the meanings of words already met. Each word is graded on its own, like the pairs of
     * [MatchPairs]: the answer is [UserAnswer.MatchResult] with the words that are wrong. Never repeats.
     */
    data class Crossword(val entries: List<CrossEntry>) : Exercise {
        override val items get() = entries.map { it.ref }
        override val requeueOnMistake get() = false
        override val instruction get() = Instruction.CROSSWORD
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
        override val instruction get() = Instruction.MATCH_PAIRS
    }

    /**
     * Build a sentence from tiles. [buildTarget] = answer is in the learned language. With [rewrite] ("Say it another way":
     * passive, reported or formal) the prompt is the same idea in another form, in the learned language too.
     */
    data class WordBank(
        val item: ItemRef,
        val prompt: String,
        val buildTarget: Boolean,
        val bank: List<String>,
        val accepted: List<String>,
        val rewrite: String? = null,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = if (rewrite != null) Instruction.REWRITE else Instruction.TRANSLATE
        /** The prompt is in the learned language: it can be heard and its words tapped. */
        val targetPrompt get() = !buildTarget || rewrite != null
    }

    /** Type the native translation of a target-language prompt. */
    data class TypeAnswer(
        val item: ItemRef,
        val prompt: String,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = Instruction.WRITE_TRANSLATION
    }

    /** Hear a sentence via text-to-speech and rebuild it from tiles. */
    data class ListenTap(
        val item: ItemRef,
        val audioText: String,
        val bank: List<String>,
        val accepted: List<String>,
    ) : Exercise {
        override val items get() = listOf(item)
        override val instruction get() = Instruction.LISTEN_TAP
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
        override val instruction get() = Instruction.FILL_BLANK
    }

    /**
     * Kami Newsroom: is this statement about the story true? [tr] is shown with the answer. It tests understanding, not one
     * word, so it has no item and nothing is scheduled; a wrong answer is not asked again (it would be a free guess).
     */
    data class TrueFalse(val statement: String, val tr: String?, val truth: Boolean) : Exercise {
        override val items get() = emptyList<ItemRef>()
        override val requeueOnMistake get() = false
        override val instruction get() = Instruction.TRUE_FALSE
        /** The two choices in order: true, then false. */
        val correctIndex get() = if (truth) 0 else 1
    }
}

/** Exercise instructions as codes (no interface text in the domain layer). */
enum class Instruction { PICTURE_SELECT, MEANING, SAY_IN_TARGET, SPEAK, MATCH_PAIRS, TRANSLATE, WRITE_TRANSLATION, LISTEN_TAP, FILL_BLANK, CROSSWORD, TRUE_FALSE, REWRITE }

/** Exercises graded word by word, whose answer lists the words that were wrong. */
val Exercise.perItem: Boolean get() = this is Exercise.MatchPairs || this is Exercise.Crossword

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
        // No answer text: "Correct answer: <the statement>" would read as if it were true. The marked choice says it.
        is Exercise.TrueFalse -> choice(answer, exercise.correctIndex, "")
        is Exercise.TypeAnswer -> AnswerChecker.check((answer as? UserAnswer.Text)?.value.orEmpty(), exercise.accepted)
        is Exercise.WordBank -> tokens(answer, exercise.accepted)
        is Exercise.ListenTap -> tokens(answer, exercise.accepted)
        is Exercise.Speak -> speak((answer as? UserAnswer.Text)?.value.orEmpty(), exercise.accepted)
        is Exercise.MatchPairs -> {
            val bad = (answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty()
            Grade(bad.isEmpty(), "", if (bad.isEmpty()) null else GradeNote.PAIRS)
        }
        // The words that were wrong, as taught, so the feedback can show and say them.
        is Exercise.Crossword -> {
            val bad = (answer as? UserAnswer.MatchResult)?.mismatchedRefs.orEmpty()
            Grade(bad.isEmpty(), exercise.entries.filter { it.ref in bad }.joinToString(", ") { it.taught })
        }
    }

    /** Recognized speech: normal checking, or at least 80% similar (recognizers drop/alter short words). */
    private fun speak(heard: String, accepted: List<String>): Grade {
        val g = AnswerChecker.check(heard, accepted)
        if (g.correct || heard.isBlank()) return g
        val h = AnswerChecker.stripDiacritics(AnswerChecker.normalize(heard))
        val best = accepted.maxByOrNull { similarity(h, AnswerChecker.stripDiacritics(AnswerChecker.normalize(it))) }!!
        val sim = similarity(h, AnswerChecker.stripDiacritics(AnswerChecker.normalize(best)))
        // Wrong: show the sentence the learner was asked to say, never an accepted variant they did not see.
        return if (sim >= 0.8) Grade(true, best, note = GradeNote.ALMOST) else Grade(false, accepted.first())
    }

    private fun similarity(a: String, b: String): Double {
        val longest = maxOf(a.length, b.length)
        return if (longest == 0) 1.0 else 1.0 - AnswerChecker.levenshtein(a, b).toDouble() / longest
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
