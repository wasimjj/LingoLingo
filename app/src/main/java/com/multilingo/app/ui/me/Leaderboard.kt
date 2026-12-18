package com.multilingo.app.ui.me

import com.multilingo.app.ui.components.SkeletonRows
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.multilingo.app.R
import com.multilingo.app.domain.AchievementTier
import com.multilingo.app.domain.Board
import com.multilingo.app.domain.BoardRow
import com.multilingo.app.domain.BoardSeen
import com.multilingo.app.domain.boardSteps
import com.multilingo.app.i18n.plural
import com.multilingo.app.i18n.resolve
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.countUp
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.stillMotion
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.delay

/** The weekly board: real learners who chose to join, nothing else. Signed out, not joined, loading and offline each say so. */
@Composable
fun LeaderboardScreen(vm: AppViewModel, onBack: () -> Unit, go: (String) -> Unit) {
    LaunchedEffect(vm.account.email) { vm.openBoard() }
    val b = vm.board
    if (b != null && b.joined && vm.account.email != null) {
        return BoardList(stringResource(R.string.board_title), stringResource(R.string.board_body), b, vm::boardSeen, vm::boardShown, onBack) {
            QuietButton(stringResource(R.string.board_leave), { vm.joinBoard(false) }, Modifier.fillMaxWidth())
        }
    }
    ScreenScaffold(stringResource(R.string.board_title), onBack = onBack) {
        val error = vm.boardError
        when {
            !vm.account.configured -> Muted(stringResource(R.string.net_not_configured))
            vm.account.email == null -> SoftCard {
                Text(stringResource(R.string.board_sign_in), style = SoftType.body)
                SoftButton(stringResource(R.string.account_sign_in), { go(Routes.PROFILE) }, Modifier.fillMaxWidth())
            }
            error != null -> SoftCard {
                Text(error.resolve(), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SoftType.body)
                SoftButton(stringResource(R.string.action_try_again), { vm.openBoard() }, Modifier.fillMaxWidth())
            }
            b == null -> SkeletonRows(stringResource(R.string.board_loading), LocalSoft.current.line.copy(alpha = .55f), LocalSoft.current.surface)
            else -> SoftCard {
                Text(stringResource(R.string.board_join_body, vm.boardName), style = SoftType.body)
                SoftButton(stringResource(R.string.board_join), { vm.joinBoard(true) }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** One row passes another. */
private const val STEP_MS = 340L

/**
 * The list with the learner's own card pinned below. When their place changed since they last looked ([before]), their XP counts up
 * first, then their row moves past the others one place at a time. Opening it again, or refreshing, moves nothing. [shown] notes the
 * place before the movement starts, so leaving half-way does not bring it back.
 */
@Composable
fun BoardList(title: String, about: String, b: Board, before: () -> BoardSeen?, shown: (BoardRow) -> Unit, onBack: () -> Unit, end: @Composable () -> Unit = {}) {
    val c = LocalSoft.current
    val still = stillMotion()
    val haptics = rememberHaptics()
    val me = b.me ?: return
    val from = remember(b) { before()?.takeIf { it.id == me.id } }
    val steps = remember(b) { if (from == null) listOf(b.rows) else boardSteps(b.rows, from.rank) }
    var rows by remember { mutableStateOf(if (still) b.rows else steps.first()) }
    var xp by remember { mutableIntStateOf(if (still) me.xp else from?.xp ?: me.xp) }
    var lifted by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(b) {
        shown(me)
        if (!still && steps.size > 1) {
            rows = steps.first()
            // Both places in view, with the row above the higher one staying put: the list keeps its first visible row in place.
            val top = minOf(steps.first().indexOfFirst { it.me }, b.rows.indexOfFirst { it.me })
            if (top > 2) list.scrollToItem(top) // the header is item 0, so this is the row above
            delay(Motion.REWARD.toLong()) // the old place first, then what changed it
            lifted = true
            xp = me.xp
            delay(Motion.REWARD + 100L)
            for (s in steps.drop(1)) { rows = s; delay(STEP_MS) }
        }
        rows = b.rows
        xp = me.xp
        lifted = false
        if (from != null && from.rank != me.rank) haptics.play(if (me.rank < from.rank) Buzz.RANK_UP else Buzz.RANK_DOWN)
    }
    val myXp by countUp(xp)
    val mine = rows.firstOrNull { it.me } ?: me
    LazyScreen(title, onBack, list, gap = Spacing.xs, bottom = { OwnCard(b, mine.rank, myXp, from?.let { it.rank - me.rank } ?: 0) }) {
        item(key = "head") {
            Column(Modifier.padding(bottom = Spacing.s)) {
                Text(week(b), style = SoftType.strong, color = c.text)
                Muted(about)
            }
        }
        items(rows, key = { it.id }) { r ->
            Row(r, if (r.me) myXp else r.xp, r.me && lifted,
                if (still) Modifier else Modifier.zIndex(if (r.me) 1f else 0f).animateItem(placementSpec = spring(dampingRatio = .8f, stiffness = Spring.StiffnessMediumLow)))
        }
        item(key = "end") { Box(Modifier.padding(top = Spacing.s)) { end() } }
    }
}

@Composable
private fun week(b: Board): String {
    fun at(d: LocalDate) = d.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    return DateUtils.formatDateRange(LocalContext.current, at(b.weekStart), at(b.weekEnd), DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR)
}

private fun medal(rank: Int): List<Color>? = when (rank) {
    1 -> tierColors(AchievementTier.GOLD); 2 -> tierColors(AchievementTier.SILVER); 3 -> tierColors(AchievementTier.BRONZE); else -> null
}

/** Rank, initial, name, XP. The first three carry a medal colour; the learner's own row is tinted and says "You". */
@Composable
private fun Row(r: BoardRow, xp: Int, lifted: Boolean, modifier: Modifier) {
    val c = LocalSoft.current
    val lift by animateFloatAsState(if (lifted) 1.03f else 1f, tween(Motion.STANDARD), label = "lift")
    val spoken = stringResource(R.string.board_row, r.rank, if (r.me) stringResource(R.string.board_you) else r.name, r.xp)
    val shape = RoundedCornerShape(SoftShape.control)
    SoftRow(modifier.graphicsLayer { scaleX = lift; scaleY = lift; shadowElevation = (lift - 1f) * 200.dp.toPx(); this.shape = shape }
        .clip(shape).background(if (r.me) c.accentSoft else c.surface).border(1.dp, if (r.me) c.accent else c.line, shape)
        .heightIn(min = if (r.rank <= 3) 56.dp else 48.dp).clearAndSetSemantics { contentDescription = spoken }.padding(horizontal = Spacing.m, vertical = Spacing.xs)) {
        val medal = medal(r.rank)
        Box(Modifier.widthIn(min = 30.dp).heightIn(min = 30.dp).clip(CircleShape).background(medal?.first() ?: Color.Transparent), contentAlignment = Alignment.Center) {
            Roll(r.rank, SoftType.strong, if (medal != null) Color(0xFF2B2111) else if (r.me) c.onAccentSoft else c.muted)
        }
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (r.me) c.accent else c.inset), contentAlignment = Alignment.Center) {
            Text(r.name.trim().take(1).uppercase(), style = SoftType.label, color = if (r.me) c.onAccent else c.muted)
        }
        Text(if (r.me) stringResource(R.string.board_you) else r.name, Modifier.weight(1f), style = SoftType.strong, color = if (r.me) c.onAccentSoft else c.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.board_xp, xp), style = SoftType.strong, color = if (r.me) c.onAccentSoft else c.warm)
    }
}

/** A number that rolls up or down to its new value. */
@Composable
private fun Roll(n: Int, style: TextStyle, color: Color) {
    val reduce = LocalReduceMotion.current
    AnimatedContent(n, transitionSpec = {
        if (reduce) EnterTransition.None togetherWith ExitTransition.None
        else { val s = if (targetState < initialState) 1 else -1
            (slideInVertically(tween(Motion.STANDARD)) { s * it } + fadeIn(tween(Motion.STANDARD))) togetherWith (slideOutVertically(tween(Motion.STANDARD)) { -s * it } + fadeOut(tween(Motion.QUICK))) }
    }) { Text(it.toString(), style = style, color = color, textAlign = TextAlign.Center) }
}

/** Always in view: the learner's place, this week's XP, how they moved ([moved] places, up is positive) and what the next place takes. */
@Composable
private fun OwnCard(b: Board, rank: Int, xp: Int, moved: Int) {
    val c = LocalSoft.current
    val me = b.me ?: return
    SoftCard(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, padding = Spacing.m, gap = Spacing.s, border = c.accent.copy(alpha = .45f)) {
        SoftRow {
            Roll(rank, SoftType.learn, c.accent)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.board_you), style = SoftType.strong, color = c.text)
                Muted(stringResource(R.string.board_xp, xp))
            }
            if (moved != 0 && rank == me.rank) Moved(moved)
        }
        val gap = b.toNext
        if (gap != null) {
            SoftProgress(me.xp.toFloat() / (me.xp + gap).coerceAtLeast(1), height = 8.dp)
            Muted(stringResource(R.string.board_next, gap, me.rank - 1))
        } else Muted(stringResource(R.string.board_first))
    }
}

/** Arrow, words and colour, so none of them stands alone. Down stays calm: the line below it says what brings the place back. */
@Composable
fun Moved(places: Int) =
    if (places > 0) SoftTag(plural(R.plurals.rank_up, places, places), Tone.DONE, rememberVectorPainter(Icons.Filled.KeyboardArrowUp))
    else SoftTag(plural(R.plurals.rank_down, -places, -places), Tone.NEUTRAL, rememberVectorPainter(Icons.Filled.KeyboardArrowDown))

/** On the last reward page, once the XP has reached the server and it really moved the learner up. */
@Composable
fun RankUpCard(from: Int, to: Int) {
    val c = LocalSoft.current
    val haptics = rememberHaptics()
    var rank by remember { mutableIntStateOf(from) }
    LaunchedEffect(Unit) { delay(Motion.EMPHASIS.toLong()); rank = to; haptics.play(Buzz.RANK_UP) }
    SoftCard(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        SoftRow {
            Roll(rank, SoftType.learn, c.accent)
            Text(stringResource(R.string.board_title), Modifier.weight(1f), style = SoftType.strong, color = c.text)
            Moved(from - to)
        }
    }
}
