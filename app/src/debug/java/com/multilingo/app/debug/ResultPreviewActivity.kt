package com.multilingo.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.LoadState
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.ui.lesson.ResultScreen
import com.multilingo.app.ui.theme.SoftTheme

/**
 * Debug only: the real result screen with a made-up result, for pages that are slow to reach by playing
 * (level passed, daily goal reached). Nothing is saved. `--es page level|unit|goal|lesson`.
 * adb shell am start -n com.multilingo.app.qa/com.multilingo.app.debug.ResultPreviewActivity --es page level
 */
class ResultPreviewActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val page = intent.getStringExtra("page") ?: "level"
        setContent {
            SoftTheme(vm.profile.settings) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val levels = vm.active?.levels
                    if (vm.loadState == LoadState.Ready && levels != null) ResultScreen(vm, sample(page, levels), {}, {}, {})
                }
            }
        }
    }

    private fun sample(page: String, levels: List<com.multilingo.app.data.LevelPack>): ResultSummary {
        val l1 = levels.first()
        val lessons = l1.units.flatMap { u -> u.lessons.map { it.id } }
        val lastUnit = l1.units.last().lessons.map { it.id }
        val allDone = CourseState(lessons.toSet())
        val (before, after) = when (page) {
            "level" -> allDone to allDone.copy(passedLevelTests = setOf(l1.ordinal))
            "unit" -> CourseState((lessons - lastUnit.last()).toSet()) to allDone
            else -> CourseState((lessons - lastUnit.last()).toSet()).let { it to it }
        }
        val test = page == "level"
        return ResultSummary(
            result = SessionResult(SessionKind.LESSON, "fr", if (test) null else lastUnit.last(),
                if (test) 50 else 10, 92, 185_000, 6, emptySet(), emptySet(), firstTryCorrect = 11, firstTryTotal = 12),
            streak = 4, streakExtended = page == "goal", freezeEarned = false, freezesUsed = 0,
            goalJustReached = page == "goal", courseCompleted = false,
            title = if (test) null else l1.units.last().title, testLevel = if (test) l1.ordinal else null,
            levelTestPassed = if (test) true else null, passMark = if (test) l1.test.passMark else null,
            level = l1.ordinal, before = before, after = after, todayXp = 30, goalXp = 30, lessonId = if (test) null else lastUnit.last(),
            sparks = if (test) 50 else if (page == "goal") 15 else 0,
            achievements = if (page == "goal") listOf("perfect_1", "streak_7", "level_5") else emptyList(),
        )
    }
}
