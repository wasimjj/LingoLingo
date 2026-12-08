package com.multilingo.app

import com.multilingo.app.data.CourseProgress
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.data.LessonRecord
import com.multilingo.app.data.Mistake
import com.multilingo.app.data.ProfileCodec
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.data.UserProfile
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.StreakState
import com.multilingo.app.domain.UserAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LessonSessionTest {
    private val r1 = ItemRef("l1", ItemKind.WORD, 0)
    private val r2 = ItemRef("l1", ItemKind.WORD, 1)
    private fun mc(ref: ItemRef) = Exercise.SelectTranslation(ref, "hola", true, listOf("hello", "bye"), 0)

    @Test fun wrongAnswerIsRequeuedAndCounted() {
        val s = LessonSession(SessionKind.LESSON, "es", "l1", listOf(mc(r1), mc(r2)), clock = { 0L })
        assertFalse(s.submit(UserAnswer.Choice(1)).correct)
        s.advance()
        assertEquals(0f, s.progress)
        assertTrue(s.submit(UserAnswer.Choice(0)).correct); s.advance()
        assertTrue(s.isRetry)
        assertTrue(s.submit(UserAnswer.Choice(0)).correct); s.advance()
        assertTrue(s.isFinished)
        val r = s.result()
        assertEquals(50, r.accuracy)
        assertEquals(setOf(r1), r.missed)
        assertEquals(setOf(r2), r.mastered)
        assertEquals(LessonSession.LESSON_XP, r.xp)
    }

    @Test fun timeLeftInBackgroundIsNotCounted() {
        var now = 0L
        val s = LessonSession(SessionKind.LESSON, "es", "l1", listOf(mc(r1)), clock = { now })
        now = 5 * 60 * 60_000L // the part sat open for five hours
        s.submit(UserAnswer.Choice(0)); s.advance()
        assertEquals(com.multilingo.app.domain.GoalPlan.MAX_GAP_MS, s.result().durationMillis)
    }

    @Test fun retriesAreCapped() {
        val s = LessonSession(SessionKind.LESSON, "es", "l1", listOf(mc(r1)))
        repeat(LessonSession.MAX_RETRIES + 1) { s.submit(UserAnswer.Choice(1)); s.advance() }
        assertTrue(s.isFinished)
    }

    @Test fun perfectLessonGetsBonus() {
        val s = LessonSession(SessionKind.LESSON, "es", "l1", listOf(mc(r1)))
        s.submit(UserAnswer.Choice(0)); s.advance()
        assertEquals(LessonSession.LESSON_XP + LessonSession.PERFECT_BONUS, s.result().xp)
        assertEquals(1, s.bestCombo)
    }

    @Test fun skipDoesNotAffectAccuracy() {
        val s = LessonSession(SessionKind.PRACTICE, "es", null, listOf(mc(r1), mc(r2)))
        s.submit(UserAnswer.Skip); s.advance()
        s.submit(UserAnswer.Choice(0)); s.advance()
        assertTrue(s.isFinished)
        assertEquals(100, s.result().accuracy)
    }

    @Test fun profileRoundTrip() {
        val p = UserProfile(
            onboarded = true, name = "Sam", activeCourseId = "fr",
            courses = mapOf("fr" to CourseProgress(mapOf("fr-u1-l1" to LessonRecord(2, 90)), startUnit = 1)),
            totalXp = 42, xpByDay = mapOf(LocalDate.of(2026, 3, 1) to 15),
            streak = StreakState(3, 9, LocalDate.of(2026, 3, 1), 1),
            mistakes = listOf(Mistake("fr", r1, 2, 20000)),
            settings = Settings(dailyGoalXp = 30, theme = ThemeMode.DARK, textScale = 1.25f, highContrast = true),
        )
        assertEquals(p, ProfileCodec.decode(ProfileCodec.encode(p)))
    }

    @Test fun corruptProfileFallsBackToDefaults() {
        assertEquals(UserProfile(), ProfileCodec.decode("not json"))
        assertEquals(UserProfile(), ProfileCodec.decode(null))
    }
}
