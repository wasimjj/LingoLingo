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
    val greeting = vm.profile.name.takeIf { it.isNotBlank() }?.let { "Hi, $it!" } ?: "Welcome back!"

    ScreenScaffold(greeting, onBack = null, actions = {
        StatPill(R.drawable.ic_flame, vm.displayedStreak.toString(), app.streak, "${vm.displayedStreak} day streak")
        StatPill(R.drawable.ic_bolt, vm.todayXp.toString(), app.xp, "${vm.todayXp} XP today")
    }) {
        Box {
            TextButton(onClick = { menu = true }) {
                Text("${a.packs.first().flag} ${vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target}  ▾",
                    style = MaterialTheme.typography.titleMedium)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                vm.courses.forEach { c ->
                    DropdownMenuItem(text = { Text(vm.registry[c.target]?.displayName(vm.profile.languages.ui) ?: c.target) },
                        onClick = { menu = false; vm.switchCourse(c.id) })
                }
            }
        }

        SectionCard(if (vm.todayXp >= goal) "Daily goal reached! 🎯" else "Today's goal") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressBar(vm.todayXp.toFloat() / goal, Modifier.weight(1f), color = app.xp)
                Text("  ${vm.todayXp} / $goal XP", fontWeight = FontWeight.Bold)
            }
        }

        val next = vm.nextStep()
        SectionCard("Continue learning", container = MaterialTheme.colorScheme.primaryContainer) {
            when (next) {
                is NextStep.Lesson -> {
                    val lesson = a.course.lesson(next.lessonId)
                    val level = a.levels.first { it.ordinal == next.levelOrdinal }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        Tag("Level ${level.ordinal}"); Tag(level.cefr)
                    }
                    Text(lesson?.title ?: "", style = MaterialTheme.typography.titleLarge)
                    Text(level.title, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChunkyButton("Start lesson", { startSession(vm.startLesson(next.lessonId)) }, Modifier.fillMaxWidth())
                }
                is NextStep.LevelTest -> {
                    Text("Level ${next.levelOrdinal} test", style = MaterialTheme.typography.titleLarge)
                    Text("Pass it to unlock the next level. You can retry as often as you like.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChunkyButton("Take the test", { startSession(vm.startLevelTest(next.levelOrdinal)) }, Modifier.fillMaxWidth())
                }
                NextStep.CourseComplete, null -> {
                    Text("🏆 You've finished every level available so far.", style = MaterialTheme.typography.titleMedium)
                    Text("Keep your memory fresh with daily reviews and scenarios.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        val due = vm.dueCount()
        SectionCard("Daily review") {
            if (due > 0) {
                Text("$due word${if (due == 1) "" else "s"} and phrase${if (due == 1) "" else "s"} are ready to review, timed so you don't forget them.")
                ChunkyButton("Review now", { startSession(vm.startDailyReview()) }, Modifier.fillMaxWidth(), style = ButtonStyle.SECONDARY)
            } else {
                Text("Nothing to review right now. Items you learn come back here just before you'd forget them.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val mistakes = vm.mistakes()
        if (mistakes.isNotEmpty()) {
            SectionCard("Mistake notebook") {
                Text("${mistakes.size} item${if (mistakes.size == 1) "" else "s"} to practise. Answer them right to clear them.")
                mistakes.take(3).forEach { m ->
                    val text = a.vocab[m.itemId]?.text ?: a.sentences[m.itemId]?.text ?: m.itemId
                    Text("• $text  ×${m.count}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ChunkyButton("Practise mistakes", { startSession(vm.startMistakesReview()) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
            }
        }

        val done = vm.scenarioRecords()
        a.scenarios.values.filter { vm.scenarioUnlocked(it) && it.id !in done }.minByOrNull { it.unlockLevel }?.let { sc ->
            SectionCard("Try a real conversation", onClick = { go(Routes.scenario(sc.id)) }) {
                Text(sc.title, style = MaterialTheme.typography.titleMedium)
                Text(sc.description ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        SectionCard("Ask your AI tutor", onClick = { onTab(Routes.TUTOR) }) {
            Text("Questions about grammar, words or culture? Practise a free conversation.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
