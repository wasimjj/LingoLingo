package com.multilingo.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.multilingo.app.i18n.plural
import androidx.compose.ui.text.font.FontWeight
import com.multilingo.app.R
import com.multilingo.app.domain.NextStep
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.StatPill
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

@Composable
fun HomeDashboard(vm: AppViewModel, go: (String) -> Unit, startSession: (Boolean) -> Unit, onTab: (String) -> Unit) {
    val a = vm.active ?: return
    val app = LocalAppColors.current
    val goal = vm.profile.settings.dailyGoalXp
    var menu by remember { mutableStateOf(false) }
    val greeting = vm.profile.name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_greeting_named, it) } ?: stringResource(R.string.home_greeting)

    ScreenScaffold(greeting, onBack = null, actions = {
        StatPill(R.drawable.ic_flame, vm.displayedStreak.toString(), app.streak, plural(R.plurals.a11y_streak_days, vm.displayedStreak, vm.displayedStreak))
        StatPill(R.drawable.ic_bolt, vm.todayXp.toString(), app.xp, stringResource(R.string.a11y_xp_today, vm.todayXp))
    }) {
        Box {
            TextButton(onClick = { menu = true }) {
                Text(stringResource(R.string.home_course_picker, a.packs.first().flag, vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target),
                    style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                vm.courses.forEach { c ->
                    DropdownMenuItem(text = { Text(vm.registry[c.target]?.displayName(vm.profile.languages.ui) ?: c.target) },
                        onClick = { menu = false; vm.switchCourse(c.id) })
                }
            }
        }

        SectionCard(stringResource(if (vm.todayXp >= goal) R.string.home_goal_reached else R.string.home_goal_today)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressBar(vm.todayXp.toFloat() / goal, Modifier.weight(1f), color = app.xp)
                Text(stringResource(R.string.home_goal_progress, vm.todayXp, goal), Modifier.padding(start = Space.s), fontWeight = FontWeight.Bold)
            }
        }

        val next = vm.nextStep()
        SectionCard(stringResource(R.string.home_continue), container = MaterialTheme.colorScheme.primaryContainer) {
            when (next) {
                is NextStep.Lesson -> {
                    val lesson = a.course.lesson(next.lessonId)
                    val level = a.levels.first { it.ordinal == next.levelOrdinal }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Tag(stringResource(R.string.tag_level, level.ordinal)); if (level.coverage.isNotEmpty()) Tag(level.cefr)
                    }
                    Text(lesson?.title ?: "", style = MaterialTheme.typography.titleLarge)
                    Text(level.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChunkyButton(stringResource(R.string.home_start_lesson), { startSession(vm.startLesson(next.lessonId)) }, Modifier.fillMaxWidth())
                }
                is NextStep.LevelTest -> {
                    Text(stringResource(R.string.home_level_test, next.levelOrdinal), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.home_level_test_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChunkyButton(stringResource(R.string.home_take_test), { startSession(vm.startLevelTest(next.levelOrdinal)) }, Modifier.fillMaxWidth())
                }
                NextStep.CourseComplete, null -> {
                    Text(stringResource(R.string.home_course_done), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.home_course_done_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        val due = vm.dueCount()
        SectionCard(stringResource(R.string.home_daily_review)) {
            if (due > 0) {
                Text(plural(R.plurals.home_due, due, due))
                ChunkyButton(stringResource(R.string.home_review_now), { startSession(vm.startDailyReview()) }, Modifier.fillMaxWidth(), style = ButtonStyle.SECONDARY)
            } else {
                Text(stringResource(R.string.home_nothing_due),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val mistakes = vm.mistakes()
        if (mistakes.isNotEmpty()) {
            SectionCard(stringResource(R.string.home_mistakes)) {
                Text(plural(R.plurals.home_mistakes_count, mistakes.size, mistakes.size))
                mistakes.take(3).forEach { m ->
                    val text = a.vocab[m.itemId]?.text ?: a.sentences[m.itemId]?.text ?: m.itemId
                    Text(stringResource(R.string.home_mistake_line, text, m.count), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ChunkyButton(stringResource(R.string.home_practise_mistakes), { startSession(vm.startMistakesReview()) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
            }
        }

        val done = vm.scenarioRecords()
        a.scenarios.values.filter { vm.scenarioUnlocked(it) && it.id !in done }.minByOrNull { it.unlockLevel }?.let { sc ->
            SectionCard(stringResource(R.string.home_try_conversation), onClick = { go(Routes.scenario(sc.id)) }) {
                Text(sc.title, style = MaterialTheme.typography.titleMedium)
                Text(sc.description ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionCard(stringResource(R.string.home_ask_tutor), onClick = { onTab(Routes.TUTOR) }) {
            Text(stringResource(R.string.home_ask_tutor_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
