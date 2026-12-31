package com.multilingo.app.ui.home

import com.multilingo.app.ui.components.RollingNumber
import com.multilingo.app.ui.components.arrives
import com.multilingo.app.ui.components.MainAndActions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.CoursePosition
import com.multilingo.app.domain.DailyGoal
import com.multilingo.app.domain.TimeGoal
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.soft.MoreBelow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.UnitSegments
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay

/** A figure moves briefly when a screen first opens, never with reduced motion and not again on return. */
@Composable
internal fun openingMotion(): Boolean {
    var on by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2400); on = false }
    return on && !LocalReduceMotion.current
}

/** What to do next, as a label and the action behind it. One place, so Home and the goal screen always agree. */
internal class NextAction(val lessonTitle: String?, val start: () -> Unit)

internal fun nextAction(vm: AppViewModel, p: CoursePosition?, startSession: (Boolean) -> Unit): NextAction? = when {
    p == null || p.complete -> null
    p.lesson != null -> NextAction(p.lesson.title ?: p.unit?.title.orEmpty()) { vm.startLesson(p.lesson.id, startSession) }
    else -> NextAction(null) { vm.startLevelTest(p.levelNumber, startSession) }
}

/**
 * Today's goal and the course, side by side but never mixed: today is warm and round and starts again tomorrow; the course is a
 * blue ladder that only grows. Everything comes from [DailyGoal] and [CoursePosition]; this screen changes nothing.
 */
@Composable
fun DailyGoalScreen(vm: AppViewModel, onBack: () -> Unit, go: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val goal = vm.goal
    val time = vm.timeGoal
    val position = vm.position
    val next = nextAction(vm, position, startSession)
    val due = vm.dueCount()
    ScreenScaffold(stringResource(R.string.goal_title), onBack = onBack, scroll = false) {
        val scroll = rememberScrollState()
        val review: (@Composable () -> Unit)? = if (next != null && due > 0) ({ QuietButton(plural(R.plurals.home_review_count, due, due), { vm.startDailyReview(startSession) }, Modifier.fillMaxWidth()) }) else null
        // On a small screen or with large text only the main action stays fixed; the second one scrolls with the rest.
        val cramped = largeText() || LocalConfiguration.current.screenHeightDp < 640
        MainAndActions(scroll, { m -> Column(m.verticalScroll(scroll).padding(bottom = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            TodayCard(goal, time, vm.goalPlan.chosen)
            SoftCard(gap = Spacing.s) {
                SoftHeading(stringResource(if (vm.goalPlan.chosen) R.string.goal_change else R.string.goal_choose))
                GoalChooser(vm.goalPlan.next.takeIf { it > 0 } ?: vm.goalPlan.minutes) { vm.chooseGoal(it) }
                if (vm.goalPlan.next > 0) Muted(stringResource(R.string.goal_from_tomorrow, vm.goalPlan.next))
            }
            Text(stringResource(R.string.goal_counts_twice), style = SoftType.small, color = LocalSoft.current.muted)
            position?.let { CourseCard(it) }
            Muted(stringResource(R.string.goal_meaning) + if (vm.progress.enrolled > 1) " " + stringResource(R.string.goal_all_languages) else "")
            if (cramped) review?.invoke()
        } }) {
        // Always in view: one main action. After the goal it invites, it doesn't push.
        Column(Modifier.fillMaxWidth().padding(bottom = Spacing.s, start = Spacing.s), horizontalAlignment = Alignment.CenterHorizontally) {
            if (next != null) SoftButton(
                next.lessonTitle?.let { stringResource(if (time.reached) R.string.goal_continue_optional else R.string.goal_continue, it) } ?: stringResource(R.string.goal_take_test),
                next.start, Modifier.fillMaxWidth(),
            ) else if (due > 0) SoftButton(plural(R.plurals.home_review_count, due, due), { vm.startDailyReview(startSession) }, Modifier.fillMaxWidth())
            if (!cramped) review?.invoke()
        }
        }
    }
}

@Composable
private fun TodayCard(goal: DailyGoal, time: TimeGoal, chosen: Boolean) {
    val c = LocalSoft.current
    SoftCard(gap = Spacing.s) {
        TitleAndTag(stringResource(R.string.goal_today), stringResource(R.string.goal_resets), Tone.WARM)
        val figure = @Composable {
            if (time.reached) Buddy(Modifier.arrives("goal").size(96.dp), anim = BuddyAnim.CHEER, playing = openingMotion())
            else SoftRing(time.fraction, Modifier.arrives("goal"), size = 88.dp.withText(), stroke = 9.dp, color = c.warm, liquid = true) {
                RollingNumber(time.percent, SoftType.title, c.warm) { stringResource(R.string.result_percent_value, it) }
            }
        }
        val words = @Composable { m: Modifier ->
            Column(m.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                when {
                    !chosen -> Text(stringResource(R.string.goal_choose_body), style = SoftType.strong, color = c.text)
                    time.reached -> {
                        Text(stringResource(R.string.goal_done_title), style = SoftType.title, color = c.done)
                        Text(stringResource(R.string.goal_min_today, time.minutes), style = SoftType.strong, color = c.text)
                        Muted(stringResource(R.string.goal_done_body))
                    }
                    else -> {
                        Text(stringResource(R.string.goal_left, time.target - time.minutes), style = SoftType.title, color = c.text)
                        Text(stringResource(R.string.goal_min_of, time.minutes, time.target), style = SoftType.strong, color = c.warm)
                    }
                }
                Muted(stringResource(R.string.goal_xp_today, goal.xp))
            }
        }
        if (largeText()) { figure(); words(Modifier) } else SoftRow(gap = Spacing.l) { figure(); words(Modifier.weight(1f)) }
        HorizontalDivider(color = c.line)
        Text(stringResource(if (goal.reached) R.string.goal_achieved else R.string.goal_done_so_far), style = SoftType.label, color = c.muted)
        if (goal.activities == 0) Muted(stringResource(R.string.goal_nothing_yet))
        else if (largeText()) {
            FactLine(goal.activities, plural(R.plurals.goal_activities, goal.activities))
            FactLine(goal.lessons, plural(R.plurals.goal_lessons, goal.lessons))
            FactLine(goal.items, plural(R.plurals.goal_items, goal.items))
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Fact(goal.activities, plural(R.plurals.goal_activities, goal.activities), Modifier.weight(1f))
            Fact(goal.lessons, plural(R.plurals.goal_lessons, goal.lessons), Modifier.weight(1f))
            Fact(goal.items, plural(R.plurals.goal_items, goal.items), Modifier.weight(1f))
        }
    }
}

@Composable
private fun FactLine(n: Int, label: String) = SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
    Text(n.toString(), style = SoftType.title, color = LocalSoft.current.warm)
    Text(label, Modifier.weight(1f), style = SoftType.small, color = LocalSoft.current.muted)
}

/** A title with its label beside it, or below it when the text is large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TitleAndTag(title: String, tag: String, tone: Tone) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    SoftHeading(title, Modifier.padding(end = Spacing.m))
    SoftTag(tag, tone)
}

@Composable
private fun Fact(n: Int, label: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(n.toString(), style = SoftType.title, color = LocalSoft.current.warm)
    Text(label, style = SoftType.label, color = LocalSoft.current.muted, textAlign = TextAlign.Center)
}

/** Lesson → unit → level → course, each step inside the next one. */
@Composable
private fun CourseCard(p: CoursePosition) {
    val c = LocalSoft.current
    SoftCard(gap = Spacing.s) {
        TitleAndTag(stringResource(R.string.course_title), stringResource(R.string.course_never_resets), Tone.ACCENT)
        Column {
            val unit = p.unit
            if (unit != null && p.lesson != null) {
                Rung(c.accent, stringResource(R.string.course_next_lesson), p.lesson.title ?: unit.title) {
                    Muted(stringResource(R.string.course_lesson_of, p.lessonNumber, unit.lessons.size))
                }
                Rung(c.accent, stringResource(R.string.course_unit, p.unitNumber, p.level.units.size), unit.title) {
                    SoftProgress(p.unitDone.toFloat() / unit.lessons.size, height = 8.dp)
                    Muted(stringResource(R.string.course_unit_lessons, p.unitDone, unit.lessons.size))
                }
            } else if (!p.complete) Rung(c.accent, stringResource(R.string.course_next_step), stringResource(R.string.home_level_test, p.levelNumber)) {}
            Rung(if (p.levelProgress >= 1f) c.done else c.accent, stringResource(R.string.course_level, p.levelNumber, p.levels), p.level.title,
                stringResource(R.string.result_percent_value, (p.levelProgress * 100).toInt())) {
                LevelSegments(p)
                Muted(if (p.complete) stringResource(R.string.path_completed) else if (p.lessonsLeft > 0) plural(R.plurals.course_lessons_left, p.lessonsLeft, p.lessonsLeft) else stringResource(R.string.course_test_left))
            }
            Rung(if (p.complete) c.done else c.accent, stringResource(R.string.course_course), stringResource(R.string.course_levels_done, p.levelsDone, p.levels),
                stringResource(R.string.result_percent_value, (p.courseProgress * 100).toInt()), last = true) {}
        }
    }
}

@Composable
internal fun LevelSegments(p: CoursePosition) {
    val percent = (p.levelProgress * 100).toInt()
    UnitSegments(p.unitShares, p.level.units.map { it.lessons.size }, plural(R.plurals.a11y_progress_percent, percent, percent))
}

@Composable
private fun Rung(color: Color, label: String, title: String, value: String? = null, last: Boolean = false, below: @Composable () -> Unit) {
    val c = LocalSoft.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Column(Modifier.width(14.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(top = 4.dp).size(14.dp).clip(CircleShape).background(color))
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(c.line))
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else Spacing.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SoftRow {
                Column(Modifier.weight(1f)) {
                    Text(label, style = SoftType.label, color = c.muted)
                    Text(title, style = SoftType.strong, color = c.text)
                }
                value?.let { Text(it, style = SoftType.heading, color = color) }
            }
            below()
        }
    }
}
