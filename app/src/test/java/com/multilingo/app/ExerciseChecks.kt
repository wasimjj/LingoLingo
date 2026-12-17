package com.multilingo.app

import com.multilingo.app.data.Course
import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.LessonStatus
import com.multilingo.app.data.lessonStatus
import com.multilingo.app.data.nextLesson
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.ExerciseGenerator
import com.multilingo.app.domain.GeneratorOptions
import com.multilingo.app.domain.Grader
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

/** Shared checks: every generated exercise must accept its own correct answer. */
object ExerciseChecks {
    /** The answer a perfect learner would give. */
    fun correctAnswer(ex: Exercise): UserAnswer = when (ex) {
        is Exercise.PictureSelect -> UserAnswer.Choice(ex.correctIndex)
        is Exercise.SelectTranslation -> UserAnswer.Choice(ex.correctIndex)
        is Exercise.FillBlank -> UserAnswer.Choice(ex.correctIndex)
        is Exercise.TypeAnswer -> UserAnswer.Text(ex.accepted.first())
        is Exercise.WordBank -> UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first()))
        is Exercise.ListenTap -> UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first()))
        is Exercise.MatchPairs, is Exercise.Crossword -> UserAnswer.MatchResult(emptySet())
        is Exercise.Speak -> UserAnswer.Text(ex.accepted.first())
        is Exercise.TrueFalse -> UserAnswer.Choice(ex.correctIndex)
    }

    fun assertAcceptsOwnAnswer(lessonId: String, ex: Exercise) {
        val answer: UserAnswer = when (ex) {
            is Exercise.PictureSelect -> { assertDistinct(ex.options.map { it.target }); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.SelectTranslation -> { assertDistinct(ex.options); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.FillBlank -> { assertDistinct(ex.options); UserAnswer.Choice(ex.correctIndex) }
            is Exercise.TypeAnswer -> UserAnswer.Text(ex.accepted.first())
            is Exercise.WordBank -> { assertTokensAvailable(ex.bank, ex.accepted.first()); UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first())) }
            is Exercise.ListenTap -> { assertTokensAvailable(ex.bank, ex.accepted.first()); UserAnswer.Tokens(AnswerChecker.tokenize(ex.accepted.first())) }
            is Exercise.Speak -> UserAnswer.Text(ex.accepted.first())
            is Exercise.TrueFalse -> UserAnswer.Choice(ex.correctIndex)
            is Exercise.MatchPairs -> {
                assertDistinct(ex.pairs.map { it.first }); assertDistinct(ex.pairs.map { it.second })
                UserAnswer.MatchResult(emptySet())
            }
            is Exercise.Crossword -> { assertDistinct(ex.entries.map { it.clue }); UserAnswer.MatchResult(emptySet()) }
        }
        assertTrue("$lessonId: $ex should accept its answer", Grader.grade(ex, answer).correct)
    }

    fun assertDistinct(values: List<String>) {
        val norm = values.map { AnswerChecker.normalize(it) }
        assertEquals("Duplicate options in $values", norm.size, norm.toSet().size)
    }

    fun assertTokensAvailable(bank: List<String>, answer: String) {
        val pool = bank.toMutableList()
        AnswerChecker.tokenize(answer).forEach { t -> assertTrue("Missing tile '$t' in $bank", pool.remove(t)) }
    }
}
