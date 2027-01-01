package com.multilingo.app.ui.home

import com.multilingo.app.ui.components.RollingNumber
import com.multilingo.app.ui.components.travels
import com.multilingo.app.ui.components.riseIn
import com.multilingo.app.ui.components.rememberListReveal
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.Motion
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.LevelView
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.Xp
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.popIn
import com.multilingo.app.ui.learn.LessonRow
import com.multilingo.app.ui.learn.Marker
import com.multilingo.app.ui.learn.Segments
import com.multilingo.app.ui.learn.UnitLine
import com.multilingo.app.ui.learn.courseMapArriving
import com.multilingo.app.ui.learn.word
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.learn.EpisodeCard
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/**
 * Home is the course as one path to scroll: every level, its units and their lessons, done, current and locked, with the
 * current lesson highlighted and Continue always at the bottom. The top bar shows only the Sparks balance; above the path, today's goal.
 * XP and the streak are on the Me screen, a running boost on the Sparks screen.
 * Details (grammar, outcomes, statistics) stay on the level and Me screens; reviews on the goal and Practice screens.
 */
@Composable
fun HomeDashboard(vm: AppViewModel, go: (String) -> Unit, startSession: (Boolean) -> Unit) {
    vm.active ?: return
    val prog = vm.progression ?: return
    val c = LocalSoft.current
    val map = courseMapArriving(vm, "home", prog).first
    val position = vm.position
    val current = position?.lesson?.id
    val next = nextAction(vm, position, startSession)
    val greeting = vm.profile.name.takeIf { it.isNotBlank() }?.let { stringResource(R.string.home_greeting_named, it) } ?: stringResource(R.string.home_greeting)
    // Opens at the current level: before it come the top row, the goal, and each earlier level with its units.
    // The level's newsroom episode follows Unit 2 (or the only unit) once it is open: optional, never in the way.
    fun episodeAt(l: LevelView) = l.level.episode?.let { vm.active?.episodes?.get(it) }
        ?.takeIf { l.units.getOrNull(minOf(1, l.units.lastIndex))?.status == StepStatus.DONE || vm.episodeBest(it.id) != null }
    val here = map.levels.indexOfFirst { it.status == StepStatus.CURRENT }
    val list = rememberLazyListState(if (here <= 0) 0 else 2 + map.levels.take(here).sumOf { 1 + it.units.size + (if (episodeAt(it) != null) 1 else 0) })
    // The current lesson in the middle of the screen: at once on the first visit, gliding there when a lesson was just finished.
    // Only when it changed, so coming back from another tab keeps the learner's own scrolling.
    val target = remember(map, current) {
        var i = 2
        for (l in map.levels) {
            i++ // the level header
            l.units.forEachIndexed { ui, u ->
                val k = u.unit.lessons.indexOfFirst { it.id == current }; if (k >= 0) return@remember i to k; i++
                if (ui == minOf(1, l.units.lastIndex) && episodeAt(l) != null) i++
            }
        }
        null
    }
    var centred by rememberSaveable { mutableStateOf<String?>(null) }
    var pulse by remember { mutableStateOf<String?>(null) }
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    LaunchedEffect(current) {
        val (item, k) = target ?: return@LaunchedEffect
        if (current == centred) return@LaunchedEffect
        val first = centred == null
        centred = current
        val h = snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        // The unit line, then rows of about 56 dp: this is the middle of row k inside its unit.
        val row = with(density) { (40.dp + 56.dp * k + 28.dp).toPx() } - h * .45f
        val seen = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == item }
        if (first || reduce) { list.scrollToItem(item); list.scrollBy(row) }
        else {
            // Off screen (a new level, or the learner had scrolled away): it glides there too, so nobody has to search for what opened.
            if (seen == null) list.animateScrollToItem(item, row.toInt()) else list.animateScrollBy(seen.offset + row, tween(Motion.EMPHASIS, easing = Motion.Enter))
            pulse = current
        }
    }

    val reveal = rememberListReveal()
    var boostSheet by remember { mutableStateOf(false) }
    if (boostSheet) BoostSheet(vm) { boostSheet = false }
    Box(Modifier.fillMaxSize()) {
    LazyScreen(greeting, onBack = null, state = list, gap = Spacing.m, actions = { Row(verticalAlignment = Alignment.CenterVertically) { BoostBadge(vm, onClick = { boostSheet = true }); SparksChip(vm.sparks, onClick = { go(Routes.SPARKS) }) } }, bottom = {
        if (position != null && next != null) {
            val worth = (position.lesson?.let { vm.lessonXpAtLeast(it, position.levelNumber) } ?: Xp.LEVEL_TEST) * vm.boostState(ticking(vm)).multiplier // ticks only this button, so it drops back when the boost ends
            SoftButton(stringResource(if (next.lessonTitle != null) R.string.home_start_lesson_xp else R.string.home_take_test_xp, worth), next.start, Modifier.fillMaxWidth())
        }
    }) {
        item(key = "top") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Box(Modifier.fillMaxWidth()) { Buddy(Modifier.size(48.dp).align(Alignment.CenterEnd), anim = BuddyAnim.WAVE, playing = openingMotion()) }
                OfferCards(vm)
            }
        }
        item(key = "goal") { Box(Modifier.riseIn("goal", reveal)) { GoalRow(vm) { go(Routes.GOAL) } } }
        map.levels.forEach { l ->
            item(key = "level-${l.number}") { Box(Modifier.riseIn("level-${l.number}", reveal)) { LevelHeader(l, pulse != null && pulse == l.units.firstOrNull()?.unit?.lessons?.firstOrNull()?.id) { go(Routes.level(l.number)) } } }
            l.units.forEachIndexed { ui, u ->
                item(key = "unit-${u.unit.id}") {
                    Column(Modifier.riseIn("unit-${u.unit.id}", reveal).padding(start = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        UnitLine(u)
                        u.unit.lessons.forEachIndexed { i, k ->
                            LessonRow(vm, k, i + 1, l.number, current, startSession, pulse = pulse == k.id)
                            if (k.id == current) { JumpCard(vm, startSession); UsageCard(vm); SurveyCard(vm) } // beside the current lesson: Home opens there
                        }
                        if (ui == l.units.lastIndex) LevelTestRow(vm, l, startSession)
                        if (current == null && ui == l.units.lastIndex && l.number == position?.levelNumber) SurveyCard(vm) // only the test is left
                        if (u.status == StepStatus.CURRENT || (current == null && l.status == StepStatus.CURRENT && ui == l.units.lastIndex)) TalksCard(vm, go)
                    }
                }
                if (ui == minOf(1, l.units.lastIndex)) episodeAt(l)?.let { ep -> item(key = "episode-${ep.id}") { Box(Modifier.padding(start = Spacing.xl)) { EpisodeCard(vm, ep, ui + 1, true) { go(Routes.news(it)) } } } }
            }
        }
        if (position == null || next == null) item(key = "done") {
            SoftCard {
                Text(stringResource(R.string.home_course_done), style = SoftType.heading, color = c.text)
                Text(stringResource(R.string.home_course_done_body), style = SoftType.body, color = c.muted)
            }
        }
    }
    }
}

/** A level on the path: its marker, title and where it stands. Tapping opens its details (grammar, outcomes, talks). [pulse]: just opened, so its marker bounces once. */
@Composable
private fun LevelHeader(l: LevelView, pulse: Boolean, onOpen: () -> Unit) {
    val c = LocalSoft.current
    val later = l.status == StepStatus.LOCKED || l.status == StepStatus.NEXT
    SoftRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.small)).clickable(role = Role.Button, onClick = onOpen)
        .heightIn(min = 48.dp).padding(top = Spacing.s), Spacing.m) {
        Box((if (pulse) Modifier.popIn() else Modifier).travels("level-${l.number}")) { l.status.Marker(l.number, l.progress) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.reward_level, l.number, l.level.title), Modifier.semantics { heading() }, style = SoftType.heading,
                color = if (later) c.muted else c.text)
            Text(when (l.status) {
                StepStatus.DONE -> stringResource(R.string.path_completed)
                StepStatus.LOCKED, StepStatus.NEXT -> stringResource(R.string.path_opens_after, l.number - 1)
                else -> l.status.word() + stringResource(R.string.dot_separator) + stringResource(R.string.course_unit_lessons, l.lessonsDone, l.lessons)
            }, style = SoftType.label, color = when (l.status) { StepStatus.DONE -> c.done; StepStatus.CURRENT, StepStatus.OPEN -> c.accent; else -> c.muted })
            if (l.status == StepStatus.CURRENT) Segments(l)
        }
    }
}

/** The level test closes each level on the path. */
@Composable
private fun LevelTestRow(vm: AppViewModel, l: LevelView, startSession: (Boolean) -> Unit) {
    val c = LocalSoft.current
    val st = if (l.testPassed) StepStatus.DONE else StepStatus.OPEN
    SoftRow(Modifier.clip(RoundedCornerShape(SoftShape.small))
        .clickable(enabled = st == StepStatus.OPEN, role = Role.Button) { vm.startLevelTest(l.number, startSession) }
        .heightIn(min = 48.dp).padding(horizontal = Spacing.s, vertical = Spacing.xs), Spacing.s) {
        st.Marker(l.units.last().unit.lessons.size + 1, 0f, 30.dp)
        Text(stringResource(R.string.home_level_test, l.number), Modifier.weight(1f), style = SoftType.strong, color = c.text)
        Text(if (st == StepStatus.OPEN && l.lessonsLeft > 0) stringResource(R.string.path_skip_ahead) else st.word(), style = SoftType.label, color = if (st == StepStatus.DONE) c.done else c.accent)
    }
}

/** Today's goal in one small row; the goal screen has the details and the reviews. */
@Composable
private fun GoalRow(vm: AppViewModel, onOpen: () -> Unit) {
    val c = LocalSoft.current
    val goal = vm.timeGoal
    SoftCard(onClick = onOpen) {
        SoftRow(gap = Spacing.l) {
            SoftRing(goal.fraction, Modifier.travels("goal"), size = 56.dp.withText(), stroke = 6.dp, color = if (goal.reached) c.done else c.warm, liquid = true) {
                RollingNumber(goal.percent, SoftType.label, if (goal.reached) c.done else c.warm) { stringResource(R.string.result_percent_value, it) }
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_goal_today), style = SoftType.label, color = c.muted)
                Text(when {
                    !vm.goalPlan.chosen -> stringResource(R.string.goal_choose)
                    goal.reached -> stringResource(R.string.goal_min_today, goal.minutes)
                    else -> stringResource(R.string.goal_min_of, goal.minutes, goal.target)
                }, style = SoftType.strong, color = c.text)
            }
        }
    }
}
