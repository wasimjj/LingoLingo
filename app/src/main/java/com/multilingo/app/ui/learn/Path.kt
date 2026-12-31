package com.multilingo.app.ui.learn

import com.multilingo.app.ui.components.RollingNumber
import com.multilingo.app.ui.components.travels
import com.multilingo.app.ui.components.riseIn
import com.multilingo.app.ui.components.rememberListReveal
import com.multilingo.app.ui.me.achievementTitle
import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.domain.Achievements
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.LevelView
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.UnitView
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.home.nextAction
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** The course as chapters on a straight line: finished ones are one line, the current one is open, later ones say what opens them. */
@Composable
fun PathScreen(vm: AppViewModel, onLevel: (Int) -> Unit, onSounds: () -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val prog = vm.progression ?: return
    val (map, news) = courseMapArriving(vm, "path", prog)
    val next = nextAction(vm, vm.position, startSession)
    val here = map.levels.indexOfFirst { it.status == StepStatus.CURRENT }
    // A long course opens where the learner is; a short one at the top.
    val list = rememberLazyListState(if (here > 4) here else 0)
    val reveal = rememberListReveal()
    LazyScreen(stringResource(R.string.path_title), onBack = null, state = list, gap = Spacing.l, bottom = {
        next?.let { SoftButton(it.lessonTitle?.let { t -> stringResource(R.string.goal_continue, t) } ?: stringResource(R.string.goal_take_test), it.start, Modifier.fillMaxWidth()) }
    }) {
        item(key = "summary") { Summary(map, a.packs.first().stage.title, vm.totalXp, vm.stats()) }
        news?.let { item(key = "news") { NewsNote(it) } }
        // The sounds of the language, to hear before speaking: one tap away from the course.
        if (a.packs.first().sounds.isNotEmpty()) item(key = "sounds") {
            SoftCard(onClick = onSounds) {
                Text(stringResource(R.string.sounds_title), style = SoftType.heading, color = LocalSoft.current.text)
                Muted(stringResource(R.string.sounds_card_body))
            }
        }
        itemsIndexed(map.levels, key = { _, l -> l.level.id }) { i, l ->
            Box(Modifier.riseIn(l.level.id, reveal)) { Step(vm, l, map, last = i == map.levels.lastIndex) { onLevel(l.number) } }
        }
    }
}

/** The course in one bar. [totalXp] and [stats] add the XP total and the next achievement (the Learn tab); Home leaves them out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Summary(map: CourseMap, stage: String?, totalXp: Int? = null, stats: LearnerStats? = null) {
    val c = LocalSoft.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (!stage.isNullOrBlank()) Text(stage, style = SoftType.heading, color = c.text)
        SoftProgress(if (map.lessons == 0) 0f else (map.lessonsDone + map.levelsDone).toFloat() / (map.lessons + map.levels.size))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            Text(stringResource(R.string.course_levels_done, map.levelsDone, map.levels.size), style = SoftType.label, color = c.text)
            Text(stringResource(R.string.course_unit_lessons, map.lessonsDone, map.lessons), style = SoftType.label, color = c.muted)
            totalXp?.let { RollingNumber(it, SoftType.label, c.warm) { n -> stringResource(R.string.result_xp_total, n) } }
        }
        stats?.let(Achievements::next)?.let { a ->
            Text(stringResource(R.string.path_next_achievement, stringResource(achievementTitle(a.id)), a.progress(stats), a.target), style = SoftType.label, color = c.muted)
        }
    }
}

/** One level on the line. The line to the next level is drawn here, so it always connects, whatever the height of the text. */
@Composable
internal fun Step(vm: AppViewModel, l: LevelView, map: CourseMap, last: Boolean, onOpen: () -> Unit) {
    val c = LocalSoft.current
    val size = 44.dp.withText()
    val line by animateColorAsState(if (l.status == StepStatus.DONE) c.done else c.line, if (LocalReduceMotion.current) snap() else tween(500), label = "line")
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = (size / 2).toPx().let { if (layoutDirection == LayoutDirection.Rtl) this.size.width - it else it }
            if (!last) drawLine(line, Offset(x, size.toPx()), Offset(x, this.size.height + Spacing.l.toPx()), 2.dp.toPx())
        },
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Box(Modifier.travels("level-${l.number}")) { l.status.Marker(l.number, l.progress) }
        Box(Modifier.weight(1f)) { if (l.status == StepStatus.CURRENT) Current(vm, l, map.after(l.number), onOpen) else Line(l, onOpen) }
    }
}

@Composable
private fun Line(l: LevelView, onOpen: () -> Unit) {
    val c = LocalSoft.current
    val later = l.status == StepStatus.LOCKED || l.status == StepStatus.NEXT
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.small)).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 48.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.reward_level, l.number, l.level.title), style = SoftType.strong, color = if (later) c.muted else c.text)
        val units = plural(R.plurals.level_units, l.units.size, l.units.size)
        val lessons = plural(R.plurals.path_lessons, l.lessons, l.lessons)
        val dot = stringResource(R.string.dot_separator)
        when (l.status) {
            StepStatus.DONE -> {
                Text(stringResource(R.string.path_completed) + dot + stringResource(R.string.path_percent_done, l.percent), style = SoftType.label, color = c.done)
                Muted(if (l.lessonsLeft == 0) "$units$dot$lessons" else stringResource(R.string.course_unit_lessons, l.lessonsDone, l.lessons))
            }
            StepStatus.OPEN -> {
                Text(l.status.word() + dot + stringResource(R.string.course_unit_lessons, l.lessonsDone, l.lessons), style = SoftType.label, color = c.accent)
                Muted(stringResource(R.string.path_skipped))
            }
            StepStatus.NEXT -> {
                Text(l.status.word() + dot + stringResource(R.string.path_opens_after, l.number - 1), style = SoftType.label, color = c.accent)
                Muted("$units$dot$lessons" + if (l.level.scenarios.isEmpty()) "" else dot + plural(R.plurals.path_talks, l.level.scenarios.size, l.level.scenarios.size))
            }
            else -> Muted(stringResource(R.string.path_opens_after, l.number - 1) + dot + units)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Current(vm: AppViewModel, l: LevelView, next: LevelView?, onOpen: () -> Unit) {
    val c = LocalSoft.current
    SoftCard(onClick = onOpen, border = hereEdge()) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SoftTag(stringResource(R.string.path_here), Tone.ACCENT)
            if (l.level.coverage.isNotEmpty()) SoftTag(l.level.cefr)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.reward_level, l.number, l.level.title), style = SoftType.title, color = c.text)
            l.level.description?.let { Muted(it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Segments(l)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
                Text(stringResource(R.string.path_percent_done, l.percent), style = SoftType.strong, color = c.accent)
                Text(stringResource(R.string.course_unit_lessons, l.lessonsDone, l.lessons), style = SoftType.strong, color = c.muted)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) { l.units.forEach { UnitLine(it); if (it.status == StepStatus.CURRENT) UnitLessons(vm, it, l.number) } }
        Muted(leftOf(l))
        Text(opensAfter(l, next), style = SoftType.small, color = c.accent)
    }
}

@Composable
internal fun UnitLine(u: UnitView) {
    val c = LocalSoft.current
    val now = u.status == StepStatus.CURRENT
    val color = when (u.status) { StepStatus.DONE -> c.done; StepStatus.CURRENT, StepStatus.OPEN -> c.accent; else -> c.muted }
    val value = if (u.status == StepStatus.DONE) stringResource(R.string.path_completed) else if (now) stringResource(R.string.course_unit_lessons, u.done, u.total)
        else u.status.word()
    val title = @Composable { m: Modifier ->
        Text(stringResource(R.string.level_unit, u.number, u.unit.title), m, style = if (now) SoftType.strong else SoftType.small,
            color = if (now || u.status == StepStatus.DONE) c.text else c.muted)
    }
    if (largeText()) Column(Modifier.semantics(mergeDescendants = true) {}) { title(Modifier); Text(value, style = SoftType.label, color = color) }
    else SoftRow(Modifier.semantics(mergeDescendants = true) {}, Spacing.s) { title(Modifier.weight(1f)); Text(value, style = SoftType.label, color = color) }
}

/** The lessons of the unit the learner is in, with the part they are on: course → level → unit → lesson → part in one place. */
@Composable
private fun UnitLessons(vm: AppViewModel, u: UnitView, level: Int) {
    val c = LocalSoft.current
    val prog = vm.progression ?: return
    val s = vm.courseState()
    val here = vm.position?.lesson?.id
    Column(Modifier.padding(start = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        u.unit.lessons.forEachIndexed { i, k ->
            val st = when {
                k.id == here -> StepStatus.CURRENT
                k.id in s.completedLessons -> StepStatus.DONE
                prog.lessonState(k.id, s) == NodeState.AVAILABLE -> StepStatus.OPEN
                else -> StepStatus.LOCKED
            }
            val (parts, done) = vm.lessonParts(k.id, level)
            val value = if (st == StepStatus.CURRENT && parts.size > 1) stringResource(R.string.part_of, done.size + 1, parts.size) else st.word()
            val title = @Composable { m: Modifier ->
                Text(k.title ?: stringResource(kindName(k.kind)), m, style = if (st == StepStatus.CURRENT) SoftType.strong else SoftType.small,
                    color = if (st == StepStatus.LOCKED) c.muted else c.text)
            }
            val color = when (st) { StepStatus.DONE -> c.done; StepStatus.CURRENT, StepStatus.OPEN -> c.accent; else -> c.muted }
            SoftRow(Modifier.semantics(mergeDescendants = true) {}, Spacing.s) {
                st.Marker(i + 1, 0f, 30.dp)
                if (largeText()) Column(Modifier.weight(1f)) { title(Modifier); Text(value, style = SoftType.label, color = color) }
                else { title(Modifier.weight(1f)); Text(value, style = SoftType.label, color = color) }
            }
        }
    }
}
