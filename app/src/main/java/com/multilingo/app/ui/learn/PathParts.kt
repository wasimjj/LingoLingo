package com.multilingo.app.ui.learn

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.LevelView
import com.multilingo.app.domain.PathNews
import com.multilingo.app.domain.Progression
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.home.openingMotion
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.StepMarker
import com.multilingo.app.ui.soft.StepState
import com.multilingo.app.ui.soft.UnitSegments
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import kotlinx.coroutines.delay

/**
 * What a path screen draws: first what it showed the last time it was open, then, shortly after, how things are now. So progress made
 * in between is seen to happen. Memory only; buttons always use the real state.
 */
@Composable
internal fun courseMapArriving(vm: AppViewModel, place: String, prog: Progression): Pair<CourseMap, PathNews?> {
    val levels = vm.active?.levels.orEmpty()
    val now = vm.courseState()
    val key = vm.active?.course?.id + "|" + place
    val start = remember(key) { vm.seen[key] ?: now }
    var late by remember(key) { mutableStateOf(start) }
    val reduce = LocalReduceMotion.current
    LaunchedEffect(key, now) {
        if (late != now) delay(650) // after the screen has faded in
        late = now
        vm.seen[key] = now
    }
    val shown: CourseState = if (reduce) now else late
    val map = remember(levels, prog, shown) { CourseMap.of(levels, prog, shown) }
    return Pair(map, remember(start, shown) { CourseMap.news(levels, start, shown) })
}

@Composable
internal fun StepStatus.Marker(number: Int, progress: Float, size: Dp = 44.dp) = StepMarker(
    when (this) {
        StepStatus.DONE -> StepState.DONE
        StepStatus.CURRENT -> StepState.CURRENT
        StepStatus.OPEN -> StepState.NEXT
        StepStatus.NEXT, StepStatus.LOCKED -> StepState.LOCKED
    },
    number.toString(), progress, painterResource(R.drawable.ic_check), painterResource(R.drawable.ic_lock), size.withText(),
)

@Composable
internal fun StepStatus.word(): String = stringResource(
    when (this) {
        StepStatus.DONE -> R.string.path_completed
        StepStatus.CURRENT -> R.string.path_now
        StepStatus.OPEN -> R.string.path_open
        StepStatus.NEXT -> R.string.path_next
        StepStatus.LOCKED -> R.string.path_later
    },
)

/** "You are here" has the only coloured outline. Full strength in high contrast, where shadows are off. */
@Composable
internal fun hereEdge(): Color = LocalSoft.current.let { if (it.depth) it.accent.copy(alpha = .45f) else it.accent }

@Composable
internal fun Segments(l: LevelView) =
    UnitSegments(l.units.map { it.share }, l.units.map { it.total }, stringResource(R.string.level_units_done, l.unitsDone, l.units.size))

/** What is left of a level, in one sentence. */
@Composable
internal fun leftOf(l: LevelView): String = when {
    l.lessonsLeft > 0 && l.testPassed -> plural(R.plurals.path_lessons_open, l.lessonsLeft, l.lessonsLeft)
    l.lessonsLeft > 0 -> plural(R.plurals.course_lessons_left, l.lessonsLeft, l.lessonsLeft)
    l.testPassed -> stringResource(R.string.path_completed)
    else -> stringResource(R.string.course_test_left)
}

/** What passing the level's test makes available. */
@Composable
internal fun opensAfter(l: LevelView, next: LevelView?): String = when {
    next == null -> stringResource(R.string.path_last_level)
    next.level.scenarios.isEmpty() -> stringResource(R.string.path_test_opens, next.number, next.level.title)
    else -> plural(R.plurals.path_test_opens_talks, next.level.scenarios.size, next.number, next.level.title, next.level.scenarios.size)
}

@Composable
internal fun newsTitle(n: PathNews): String = when (n) {
    is PathNews.LevelDone -> stringResource(R.string.path_level_done, n.level.ordinal)
    is PathNews.UnitDone -> stringResource(R.string.reward_unit_complete, n.unit.title)
}

@Composable
internal fun newsNext(n: PathNews): String = when (n) {
    is PathNews.LevelDone -> n.opened?.let { stringResource(R.string.path_level_opened, it.ordinal, it.title) } ?: stringResource(R.string.home_course_done_body)
    is PathNews.UnitDone -> n.next?.let { stringResource(R.string.reward_next, it.title) } ?: stringResource(R.string.reward_next_test)
}

/** Kami notices a finished unit or level. Nothing waits for it. */
@Composable
internal fun NewsNote(n: PathNews) = GuideNote(newsNext(n), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, title = newsTitle(n)) {
    Buddy(Modifier.size(64.dp), anim = BuddyAnim.CHEER, playing = openingMotion())
}
