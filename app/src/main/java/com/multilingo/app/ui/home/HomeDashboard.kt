package com.multilingo.app.ui.home

import com.multilingo.app.data.LessonKind
import com.multilingo.app.domain.Rewards
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.StatPill
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** Home: where you are in the course (blue, with the one main action) and today's goal (warm). The goal screen explains both. */
@Composable
fun HomeDashboard(vm: AppViewModel, go: (String) -> Unit, startSession: (Boolean) -> Unit, onTab: (String) -> Unit) {
    val a = vm.active ?: return
    val c = LocalSoft.current
    val goal = vm.goal
    val position = vm.position
    val next = nextAction(vm, position, startSession)
    var menu by remember { mutableStateOf(false) }
    val greeting = vm.profile.name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_greeting_named, it) } ?: stringResource(R.string.home_greeting)

    ScreenScaffold(greeting, onBack = null, actions = {
        StatPill(R.drawable.ic_flame, vm.displayedStreak.toString(), c.warm, plural(R.plurals.a11y_streak_days, vm.displayedStreak, vm.displayedStreak))
    }) {
        SoftRow {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { menu = true }, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.home_course_picker, a.packs.first().flag, vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target), style = SoftType.strong)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    vm.courses.forEach { course ->
                        DropdownMenuItem(text = { Text(vm.registry[course.target]?.displayName(vm.profile.languages.ui) ?: course.target) },
                            onClick = { menu = false; vm.switchCourse(course.id) })
                    }
                }
            }
            Buddy(Modifier.size(76.dp), anim = BuddyAnim.WAVE, playing = openingMotion())
        }

        // The course: what comes next and where that is.
        SoftCard {
            if (position != null && next != null) {
                Column {
                    Text(stringResource(R.string.reward_level, position.levelNumber, position.level.title), style = SoftType.label, color = c.accent)
                    Text(next.lessonTitle ?: stringResource(R.string.home_level_test, position.levelNumber), style = SoftType.title, color = c.text)
                    val unit = position.unit
                    val (parts, partsDone) = position.lesson?.let { vm.lessonParts(it.id, position.levelNumber) } ?: (emptyList<Any>() to emptySet())
                    if (partsDone.isNotEmpty()) Text(stringResource(R.string.part_of, partsDone.size + 1, parts.size), style = SoftType.label, color = c.accent)
                    if (unit != null) Muted(unit.title + " · " + stringResource(R.string.course_where, position.unitNumber, position.lessonNumber, unit.lessons.size))
                    else Muted(stringResource(R.string.home_level_test_body))
                }
                LevelSegments(position)
                // What it is worth, before starting. The next lesson is never one already done, so this XP is really there to earn.
                val worth = when {
                    next.lessonTitle == null -> Rewards.LEVEL_TEST
                    position.lesson?.kind == LessonKind.CHECKPOINT -> Rewards.CHECKPOINT
                    else -> Rewards.LESSON
                }
                SoftButton(stringResource(if (next.lessonTitle != null) R.string.home_start_lesson_xp else R.string.home_take_test_xp, worth), next.start, Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.home_course_done), style = SoftType.heading, color = c.text)
                Muted(stringResource(R.string.home_course_done_body))
            }
        }

        // Today: a separate, warm, round thing that opens its own screen.
        SoftCard(onClick = { go(Routes.GOAL) }) {
            SoftRow(gap = Spacing.l) {
                SoftRing(goal.fraction, size = 64.dp.withText(), stroke = 7.dp, color = if (goal.reached) c.done else c.warm) {
                    Text(stringResource(R.string.result_percent_value, goal.percent), style = SoftType.label, color = if (goal.reached) c.done else c.warm)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_goal_today), style = SoftType.label, color = c.muted)
                    Text(if (goal.reached) stringResource(R.string.goal_done_title) else stringResource(R.string.goal_left, goal.remaining), style = SoftType.heading, color = c.text)
                    Muted(stringResource(R.string.goal_xp_of, goal.xp, goal.target))
                    Text(stringResource(R.string.home_details), style = SoftType.label, color = c.accent)
                }
            }
        }

        val due = vm.dueCount()
        SoftCard(gap = Spacing.s) {
            SoftHeading(stringResource(R.string.home_daily_review))
            if (due > 0) {
                Muted(plural(R.plurals.home_due, due, due))
                QuietButton(stringResource(R.string.home_review_now), { vm.startDailyReview(startSession) }, Modifier.fillMaxWidth())
            } else Muted(stringResource(R.string.home_nothing_due))
            val mistakes = vm.mistakes()
            if (mistakes.isNotEmpty()) {
                HorizontalDivider(color = c.line)
                Text(stringResource(R.string.home_mistakes), style = SoftType.strong, color = c.text)
                Muted(plural(R.plurals.home_mistakes_count, mistakes.size, mistakes.size))
                mistakes.take(3).forEach { m ->
                    Muted(stringResource(R.string.home_mistake_line, a.vocab[m.itemId]?.text ?: a.sentences[m.itemId]?.text ?: m.itemId, m.count))
                }
                QuietButton(stringResource(R.string.home_practise_mistakes), { vm.startMistakesReview(startSession) }, Modifier.fillMaxWidth())
            }
        }

        val done = vm.scenarioRecords()
        a.scenarios.values.filter { vm.scenarioUnlocked(it) && it.id !in done }.minByOrNull { it.unlockLevel }?.let { sc ->
            SoftCard(onClick = { go(Routes.scenario(sc.id)) }) {
                SoftRow {
                    sc.characters.firstNotNullOfOrNull { ch -> vm.roles.castFor(sc.id, ch.id)?.let(Cast::byId) }?.let {
                        CharacterAvatar(it, size = 48.dp, expression = Expression.HAPPY, ring = c.line, background = c.inset)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(stringResource(R.string.home_try_conversation), style = SoftType.label, color = c.muted)
                        Text(sc.title, style = SoftType.strong, color = c.text)
                        sc.description?.let { Muted(it) }
                    }
                }
            }
        }

        SoftCard(onClick = { onTab(Routes.TUTOR) }, gap = Spacing.xs) {
            Text(stringResource(R.string.home_ask_tutor), style = SoftType.strong, color = c.text)
            Muted(stringResource(R.string.home_ask_tutor_body))
        }
    }
}
