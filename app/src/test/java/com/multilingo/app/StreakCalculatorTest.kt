package com.multilingo.app

import com.multilingo.app.domain.Reminders
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.StreakState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StreakCalculatorTest {
    private val d0 = LocalDate.of(2026, 1, 10)

    @Test fun firstActivityStartsStreak() {
        val u = StreakCalculator.onActivity(StreakState(), d0)
        assertEquals(1, u.state.current)
        assertTrue(u.extended)
    }

    @Test fun sameDayDoesNotExtend() {
        val s = StreakState(3, 3, d0, 0)
        val u = StreakCalculator.onActivity(s, d0)
        assertFalse(u.extended)
        assertEquals(s, u.state)
    }

    @Test fun consecutiveDayExtends() =
        assertEquals(4, StreakCalculator.onActivity(StreakState(3, 3, d0, 0), d0.plusDays(1)).state.current)

    @Test fun missedDayWithoutFreezeResets() {
        val u = StreakCalculator.onActivity(StreakState(5, 5, d0, 0), d0.plusDays(2))
        assertEquals(1, u.state.current)
        assertEquals(5, u.state.longest)
    }

    @Test fun freezeCoversMissedDay() {
        val u = StreakCalculator.onActivity(StreakState(5, 5, d0, 1), d0.plusDays(2))
        assertEquals(6, u.state.current)
        assertEquals(0, u.state.freezes)
        assertEquals(1, u.freezesUsed)
    }

    @Test fun earnsFreezeEverySevenDaysCapped() {
        val u = StreakCalculator.onActivity(StreakState(6, 6, d0, 0), d0.plusDays(1))
        assertTrue(u.freezeEarned)
        assertEquals(1, u.state.freezes)
        val capped = StreakCalculator.onActivity(StreakState(13, 13, d0, 2), d0.plusDays(1))
        assertFalse(capped.freezeEarned)
        assertEquals(2, capped.state.freezes)
    }

    @Test fun displayedStreak() {
        val s = StreakState(4, 4, d0, 0)
        assertEquals(4, StreakCalculator.displayed(s, d0))
        assertEquals(4, StreakCalculator.displayed(s, d0.plusDays(1)))
        assertEquals(0, StreakCalculator.displayed(s, d0.plusDays(2)))
        assertEquals(4, StreakCalculator.displayed(s.copy(freezes = 1), d0.plusDays(2)))
    }

    @Test fun remindsOnceInTheEveningWhileThereIsAStreakToKeep() {
        val d = java.time.LocalDate.of(2026, 12, 29)
        val s = StreakState(5, 5, d.minusDays(1), 0)
        assertEquals(5, Reminders.due(s, d.atTime(18, 0), null))
        assertEquals(null, Reminders.due(s, d.atTime(16, 59), null))
        assertEquals(null, Reminders.due(s, d.atTime(21, 0), null))
        assertEquals("already reminded", null, Reminders.due(s, d.atTime(20, 0), d))
        assertEquals("lesson done", null, Reminders.due(s.copy(lastActive = d), d.atTime(18, 0), null))
        assertEquals("streak lost", null, Reminders.due(s.copy(lastActive = d.minusDays(2)), d.atTime(18, 0), null))
        assertEquals("a freeze still covers it", 5, Reminders.due(s.copy(lastActive = d.minusDays(2), freezes = 1), d.atTime(18, 0), null))
    }
}
