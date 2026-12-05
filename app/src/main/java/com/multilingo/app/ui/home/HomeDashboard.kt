package com.multilingo.app.ui.home

import com.multilingo.app.data.LessonKind
import com.multilingo.app.domain.Xp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.StatPill
import com.multilingo.app.ui.learn.Step
import com.multilingo.app.ui.learn.Summary
import com.multilingo.app.ui.learn.courseMapArriving
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** Home is the journey: the course in one bar, the next step, today in one small card, then every level with where the learner is. */
@Composable
fun HomeDashboard(vm: AppViewModel, go: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val c = LocalSoft.current
    val goal = vm.timeGoal
    val position = vm.position
    val next = nextAction(vm, position, startSession)
    var menu by remember { mutableStateOf(false) }
    val map = vm.progression?.let { courseMapArriving(vm, "home", it).first }
    val greeting = vm.profile.name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_greeting_named, it) } ?: stringResource(R.string.home_greeting)

    ScreenScaffold(greeting, onBack = null, actions = {
        StatPill(R.drawable.ic_flame, vm.displayedStreak.toString(), c.warm, plural(R.plurals.a11y_streak_days, vm.displayedStreak, vm.displayedStreak))
    }) {
        RewardChips(vm) { go(Routes.SPARKS) }
        OfferCards(vm)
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
            Buddy(Modifier.size(56.dp), anim = BuddyAnim.WAVE, playing = openingMotion())
        }

        map?.let { Summary(it, a.packs.first().stage.title) }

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
                // The least it pays (more for a long lesson); a boost multiplies it.
                val worth = (position.lesson?.let { vm.lessonXpAtLeast(it, position.levelNumber) } ?: Xp.LEVEL_TEST) * vm.boostState().multiplier
                SoftButton(stringResource(if (next.lessonTitle != null) R.string.home_start_lesson_xp else R.string.home_take_test_xp, worth), next.start, Modifier.fillMaxWidth())
            } else {
                Text(stringResource(R.string.home_course_done), style = SoftType.heading, color = c.text)
                Muted(stringResource(R.string.home_course_done_body))
            }
        }

        // Today: the goal, the reviews and the mistakes in one small card; the goal screen explains it.
        val due = vm.dueCount()
        val mistakes = vm.mistakes()
        SoftCard(onClick = { go(Routes.GOAL) }, gap = Spacing.s) {
            SoftRow(gap = Spacing.l) {
                SoftRing(goal.fraction, size = 48.dp.withText(), stroke = 6.dp, color = if (goal.reached) c.done else c.warm) {
                    Text(stringResource(R.string.result_percent_value, goal.percent), style = SoftType.label, color = if (goal.reached) c.done else c.warm)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.home_goal_today), style = SoftType.label, color = c.muted)
                    // Learners from before minute goals are asked once, here and on the goal screen.
                    Text(when {
                        !vm.goalPlan.chosen -> stringResource(R.string.goal_choose)
                        goal.reached -> stringResource(R.string.goal_min_today, goal.minutes)
                        else -> stringResource(R.string.goal_min_of, goal.minutes, goal.target)
                    }, style = SoftType.strong, color = c.text)
                    if (due == 0 && mistakes.isEmpty()) Muted(stringResource(R.string.home_nothing_due))
                }
            }
            // Two short buttons side by side; one under the other with large text.
            val review = @Composable { m: Modifier -> QuietButton(stringResource(R.string.home_review_short, due), { vm.startDailyReview(startSession) }, m) }
            val practise = @Composable { m: Modifier -> QuietButton(stringResource(R.string.home_mistakes_short, mistakes.size), { vm.startMistakesReview(startSession) }, m) }
            if (largeText()) {
                if (due > 0) review(Modifier.fillMaxWidth())
                if (mistakes.isNotEmpty()) practise(Modifier.fillMaxWidth())
            } else if (due > 0 || mistakes.isNotEmpty()) SoftRow(gap = Spacing.s) {
                if (due > 0) review(Modifier.weight(1f))
                if (mistakes.isNotEmpty()) practise(Modifier.weight(1f))
            }
        }

        // The whole course: every level, where the learner is, and what opens each locked one.
        map?.let { map ->
            SoftHeading(stringResource(R.string.path_title))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                map.levels.forEachIndexed { i, l -> Step(vm, l, map, last = i == map.levels.lastIndex) { go(Routes.level(l.number)) } }
            }
        }
    }
}
