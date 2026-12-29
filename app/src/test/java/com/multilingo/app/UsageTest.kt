package com.multilingo.app

import com.multilingo.app.domain.Survey
import com.multilingo.app.ui.Activity
import com.multilingo.app.ui.usageEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageTest {
    @Test fun aFailedTestIsNotAPassedOneAndKeepsItsLevelAndTime() {
        assertEquals("level_test_failed" to mapOf("activity" to "LevelTest", "score" to 55, "seconds" to 120L, "level" to 7),
            usageEvent(Activity.LevelTest(7), 55, 120, passed = false))
        assertEquals("level_test_passed", usageEvent(Activity.LevelTest(7), 90, 120, passed = true).first)
    }

    /** Nothing answered yet counts as 100 % right inside a session, so an unfinished one reports no score. */
    @Test fun leavingATestIsNeitherPassedNorFailedAndHasNoScore() =
        assertEquals("session_quit" to mapOf("activity" to "LevelTest", "seconds" to 5L, "answered" to 0, "level" to 7), usageEvent(Activity.LevelTest(7), 100, 5, answered = 0))

    @Test fun theSurveyWaitsForTheFirstUnitAndStopsAfterThreeLevels() {
        val unit = listOf("a", "b")
        assertEquals(false, Survey.due(unit, setOf("a"), asked = false, askedLevels = 0))
        assertEquals(true, Survey.due(unit, setOf("a", "b", "c"), asked = false, askedLevels = 2))
        assertEquals(false, Survey.due(unit, setOf("a", "b"), asked = true, askedLevels = 1))
        assertEquals(false, Survey.due(unit, setOf("a", "b"), asked = false, askedLevels = 3))
    }

    @Test fun aReviewHasNoLevel() = assertEquals(setOf("activity", "score", "seconds"), usageEvent(Activity.DailyReview, 100, 30).second.keys)
}
