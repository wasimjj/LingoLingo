package com.multilingo.app

import com.multilingo.app.data.records.InMemoryRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.domain.Boost
import com.multilingo.app.domain.Boosts
import com.multilingo.app.domain.GoalPlan
import com.multilingo.app.domain.Offer
import com.multilingo.app.domain.Offers
import com.multilingo.app.domain.PerfectRun
import com.multilingo.app.domain.Sparks
import com.multilingo.app.domain.Xp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EconomyTest {
    private val min = 60_000L
    private fun b(id: String, mult: Int, minutes: Int, at: Long) = Boost(id, mult, minutes, at * min, "test")

    @Test fun lessonXpFollowsTheFormulaAndItsCaps() {
        assertEquals(25, Xp.lesson(0, 8, 1, speaking = false, checkpoint = false))
        assertEquals(25 + 8 + 3 + 4, Xp.lesson(4, 15, 3, speaking = false, checkpoint = false))
        assertEquals(25 + 20 + 10 + 8 + 5 + 10, Xp.lesson(30, 40, 5, speaking = true, checkpoint = true)) // 78 only if both, never in content
        assertEquals(30, Xp.bonus(50))
    }

    @Test fun goalSparksGrowMoreSlowlyAndCustomGoalsRoundDown() {
        assertEquals(listOf(5, 10, 15, 20, 25, 30), GoalPlan.OPTIONS.map(Sparks::goal))
        assertEquals(20, Sparks.goal(25))
        assertEquals(30, Sparks.goal(60))
    }

    @Test fun aGoalChangeWaitsForTomorrowButTheFirstChoiceDoesNot() {
        val d = LocalDate.of(2026, 12, 5)
        val first = GoalPlan().choose(10, d)
        assertEquals(10, first.on(d))
        val changed = first.choose(5, d)
        assertEquals(10, changed.on(d))
        assertEquals(5, changed.on(d.plusDays(1)))
        assertEquals(10, changed.choose(10, d).on(d.plusDays(1))) // changing back cancels the pending change
    }

    @Test fun perfectLessonsCountInARowAndAMissResets() {
        assertEquals(2, PerfectRun.count(listOf(100, 100)))
        assertTrue(PerfectRun.completes(listOf(100, 100, 100)))
        assertEquals(0, PerfectRun.count(listOf(100, 100, 90)))
        assertFalse(PerfectRun.completes(listOf(100, 90, 100)))
        assertEquals(1, PerfectRun.count(listOf(100, 100, 100, 100)))
    }

    @Test fun aBoostRunsForItsTimeThenEnds() {
        val all = listOf(b("a", 3, 120, 0))
        assertEquals(3, Boosts.at(all, 119 * min).multiplier)
        assertEquals(1, Boosts.at(all, 120 * min).multiplier)
    }

    @Test fun aStrongerBoostPausesTheCurrentOneWhichResumesWithItsTimeLeft() {
        val all = listOf(b("two", 2, 60, 0), b("three", 3, 30, 20))
        val s = Boosts.at(all, 25 * min)
        assertEquals("three", s.active?.boost?.id)
        assertEquals(40 * min, s.waiting.single().leftMs)
        val later = Boosts.at(all, 55 * min) // three ended at 50, two resumes with 40 left
        assertEquals("two", later.active?.boost?.id)
        assertEquals(90 * min, later.active?.endsAt)
    }

    @Test fun anEqualBoostWaitsAndNeverAddsTimeToTheRunningOne() {
        val all = listOf(b("a", 3, 60, 0), b("b", 3, 60, 10))
        val s = Boosts.at(all, 20 * min)
        assertEquals(60 * min, s.active?.endsAt)
        assertEquals("b", s.waiting.single().boost.id)
        assertEquals(120 * min, Boosts.at(all, 61 * min).active?.endsAt)
        assertEquals(3, Boosts.at(all, 61 * min).multiplier) // never 6×
    }

    @Test fun noBoostIsDroppedAndWaitingBoostsExpireAfterSevenDays() {
        val all = listOf(b("run", 3, 60, 0)) + (1..4).map { b("w$it", 2, 60, it.toLong()) }
        assertEquals(4, Boosts.at(all, 5 * min).waiting.size)
        val week = Boosts.KEEP_MS / min
        // a boost that arrived while another ran, and whose week ran out before its turn, is gone
        val late = listOf(b("long", 3, (week + 10).toInt(), 0), b("w", 2, 60, 1))
        assertNull(Boosts.at(late, (week + 11) * min).active)
    }

    @Test fun aRunningBoostCanBeExtendedUpTo40MinutesWithAtLeastAMinuteLeft() {
        val goal = b("goal", 3, 120, 0)
        val s = Boosts.at(listOf(goal), 30 * min)
        assertTrue(Boosts.canExtend(s, 30 * min, 10) && Boosts.canExtend(s, 30 * min, 20))
        assertFalse(Boosts.canExtend(s, 30 * min, 15)) // only the listed options
        val twice = goal.copy(extended = 40)
        assertEquals(160 * min, Boosts.at(listOf(twice), 30 * min).active?.endsAt) // 2 h + 40 min
        assertFalse(Boosts.canExtend(Boosts.at(listOf(twice), 30 * min), 30 * min, 10)) // limit reached
        assertFalse(Boosts.canExtend(Boosts.at(listOf(goal.copy(extended = 30)), 30 * min), 30 * min, 20))
        assertFalse(Boosts.canExtend(Boosts.at(listOf(goal), 119 * min + 30_000), 119 * min + 30_000, 10)) // under a minute left
        assertFalse(Boosts.canExtend(Boosts.at(emptyList(), 0), 0, 10)) // nothing running
        // A waiting boost cannot be extended; a paused one keeps its bought minutes when it resumes.
        val paused = Boosts.at(listOf(b("two", 2, 60, 0).copy(extended = 20), b("three", 3, 30, 10)), 20 * min)
        assertEquals(70 * min, paused.waiting.single().leftMs)
    }

    @Test fun extraTimeOptionsStopAt90Seconds() {
        assertEquals(listOf(30 to 5, 60 to 8), Sparks.extraTime(0))
        assertEquals(listOf(30 to 5, 60 to 8), Sparks.extraTime(30))
        assertEquals(listOf(30 to 5), Sparks.extraTime(60))
        assertEquals(emptyList<Pair<Int, Int>>(), Sparks.extraTime(90))
    }

    /** The balance check behind the approved prices (docs/ECONOMY_PROPOSAL.md): Sparks cannot be farmed and time is not free. */
    @Test fun pricesCannotBeFarmed() {
        val fullTime = Sparks.extraTime(0).first { it.first == 60 }.second + Sparks.extraTime(60).single().second // +90 s
        assertEquals(13, fullTime)
        // Even 90 s of perfect answers (about one every 3 s) earns back less than it costs.
        assertTrue(Sparks.bonus(30 + 30) - Sparks.bonus(30) < fullTime)
        // A full extension costs more than the most a day's goal pays, so it is a choice, not an automatic win.
        assertTrue(Sparks.EXTEND.filter { it.first == 20 }.sumOf { it.second } * 2 > Sparks.goal(45))
    }

    @Test fun nowNeverGoesBack() = assertEquals(500L, Boosts.steadyNow(wall = 100, highestSeen = 500))

    private val day = LocalDate.of(2026, 12, 5)
    private fun repo(store: InMemoryRecordStore = InMemoryRecordStore()) = ProgressRepo(store, clock = { 1L }, today = { day })

    @Test fun aRewardKeyPaysOnceAndSpendingNeverGoesBelowZero() {
        val r = repo()
        assertEquals(15, r.earnSparks("unit|fr|u1", 15, "unit"))
        assertEquals(0, r.earnSparks("unit|fr|u1", 15, "unit"))
        assertFalse(r.spendSparks(Sparks.FREEZE, "freeze"))
        assertTrue(r.spendSparks(10, "bonus_time"))
        assertEquals(5, r.sparks())
    }

    @Test fun boughtFreezesJoinTheStreakButNeverMoreThanTwo() {
        val r = repo()
        r.addXp("fr", 10, "Lesson", day.minusDays(1))
        r.earnSparks("x", 200, "test")
        repeat(3) { r.spendSparks(Sparks.FREEZE, "freeze") }
        assertEquals(2, r.streak().freezes)
    }

    @Test fun aBoostIsEarnedOnceAndTheGoalPlanIsKept() {
        val r = repo()
        assertTrue(r.addBoost("goal|$day", 3, 120, "goal", 0))
        assertFalse(r.addBoost("goal|$day", 3, 120, "goal", 0))
        r.saveGoalPlan(GoalPlan().choose(15, day).choose(5, day))
        assertEquals(15, r.goalPlan().on(day)); assertEquals(5, r.goalPlan().on(day.plusDays(1)))
    }

    @Test fun boughtMinutesAreSavedPerBoostAndAddUp() {
        val r = repo()
        r.addBoost("goal|$day", 3, 120, "goal", 0)
        r.extendBoost("goal|$day", 20); r.extendBoost("goal|$day", 10)
        assertEquals(30, r.boosts().single().extended)
        assertEquals(150, r.boosts().single().total)
    }

    private val zone = java.time.ZoneId.of("Europe/Paris")
    private fun at(day: Int, hour: Int) = java.time.ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun offersKeepTheirLimits() {
        assertNull("at night", Offers.due(emptyList(), at(7, 22), zone, false, 0.0))
        assertNull("already practised", Offers.due(emptyList(), at(7, 12), zone, true, 0.0))
        assertEquals(3, Offers.due(emptyList(), at(7, 12), zone, false, 0.01)?.mult)
        assertEquals(60, Offers.due(emptyList(), at(7, 12), zone, false, 0.2)?.minutes)
        assertNull("not every check", Offers.due(emptyList(), at(7, 12), zone, false, 0.9))
        val yesterday = listOf(Offer(at(6, 12), 2, 60, claimed = true))
        assertNull("never two days in a row", Offers.due(yesterday, at(7, 12), zone, false, 0.0))
        val twice = listOf(Offer(at(2, 12), 2, 60, true), Offer(at(4, 12), 2, 60, true))
        assertNull("two a week", Offers.due(twice, at(7, 12), zone, false, 0.0))
        val ignored = listOf(Offer(at(1, 12), 2, 60), Offer(at(3, 12), 2, 60), Offer(at(5, 12), 2, 60))
        assertNull("paused after three ignored", Offers.due(ignored, at(9, 12), zone, false, 0.0))
        assertEquals(Offer(at(7, 12), 2, 60), Offers.pending(listOf(Offer(at(7, 12), 2, 60)), at(8, 11)))
        assertNull("the claim window closes", Offers.pending(listOf(Offer(at(7, 12), 2, 60)), at(8, 13)))
    }
}
