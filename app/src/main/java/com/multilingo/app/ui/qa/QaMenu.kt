package com.multilingo.app.ui.qa

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.Board
import com.multilingo.app.domain.BoardRow
import com.multilingo.app.domain.BoardSeen
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.domain.SessionResult
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.Unlock
import com.multilingo.app.ui.components.Buzz
import android.media.MediaPlayer
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.lesson.ResultScreen
import com.multilingo.app.ui.me.BoardList
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.learn.kindName
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Spacing
import com.multilingo.app.ui.theme.SoftType
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import java.time.LocalDate

// QA app only (BuildConfig.QA, built with -PqaApp). English on purpose: learners never see it, so it is not translated.

@Composable
internal fun QaLink(go: (String) -> Unit) = LinkRow("QA menu", "Open any lesson, or mark units and levels done", { go(Routes.QA) })

private const val ALL = "ALL"
private const val TEST = "TEST"

/** Every lesson and level test, filtered by type and level. A tap opens it, locked or not; the buttons mark things done. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QaMenu(vm: AppViewModel, onBack: () -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val prog = vm.progression ?: return
    val state = vm.courseState()
    var type by rememberSaveable { mutableStateOf(ALL) }
    var level by rememberSaveable { mutableStateOf(vm.position?.levelNumber ?: 1) } // 0 = all levels
    var confirm by rememberSaveable { mutableStateOf<Int?>(null) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    val kinds = remember(a) { a.levels.flatMap { l -> l.units.flatMap { u -> u.lessons.map { it.kind } } }.toSortedSet().toList() }

    preview?.let { return Preview(vm, it) { preview = null } }
    LazyScreen("QA menu", onBack = onBack, gap = Spacing.s) {
        item(key = "previews") { Previews(vm) { preview = it } }
        item(key = "types") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                FilterChip(type == ALL, { type = ALL }, label = { Text("All types") })
                kinds.forEach { k -> FilterChip(type == k.name, { type = k.name }, label = { Text(stringResource(kindName(k))) }) }
                FilterChip(type == TEST, { type = TEST }, label = { Text("Level test") })
            }
        }
        item(key = "levels") {
            SoftRow(gap = Spacing.s) {
                FilterChip(level == 0, { level = 0 }, label = { Text("All levels") })
                LazyRow(state = rememberLazyListState((level - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    items(a.levels) { l -> FilterChip(level == l.ordinal, { level = l.ordinal }, label = { Text("${l.ordinal}") }) }
                }
            }
        }
        for (l in a.levels) {
            if (level != 0 && level != l.ordinal) continue
            val n = l.ordinal
            item(key = "level$n") {
                SoftRow {
                    SoftHeading("Level $n · ${l.title}", Modifier.weight(1f))
                    QuietButton(if (n == 1) "Complete" else "Complete 1–$n", { confirm = n })
                }
            }
            l.units.forEachIndexed { i, u ->
                val shown = u.lessons.filter { type == ALL || type == it.kind.name }
                if (shown.isEmpty()) return@forEachIndexed
                item(key = u.id) {
                    SoftRow {
                        Text("Unit ${i + 1} · ${u.title}", Modifier.weight(1f), color = LocalSoft.current.muted)
                        if (u.lessons.any { it.id !in state.completedLessons }) QuietButton("Complete unit", { vm.qaComplete(u.lessons.map { it.id }, emptyList()) })
                    }
                }
                items(shown, key = { it.id }) { k ->
                    val kind = stringResource(kindName(k.kind))
                    Entry(k.title ?: kind, kind, prog.lessonState(k.id, state), { vm.startLesson(k.id, startSession) }) { vm.qaComplete(listOf(k.id), emptyList()) }
                }
            }
            if (type == ALL || type == TEST) item(key = "test$n") {
                Entry("Level $n test", "Level test", prog.levelTestState(n, state), { vm.startLevelTest(n, startSession) }) { vm.qaComplete(emptyList(), listOf(n)) }
            }
        }
    }

    confirm?.let { n ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (n == 1) "Complete Level 1?" else "Complete Levels 1–$n?") },
            text = { Text("Marks every lesson and level test done. This can't be undone, except by resetting all progress in Settings.") },
            confirmButton = {
                TextButton(onClick = {
                    val done = a.levels.filter { it.ordinal <= n }
                    vm.qaComplete(done.flatMap { l -> l.units.flatMap { u -> u.lessons.map { it.id } } }, done.map { it.ordinal })
                    confirm = null
                }) { Text("Complete") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}

/** Every reward animation on demand, with sample data. Nothing is saved (no XP, Sparks, boost or achievement changes), except "Run a 1-min boost", which starts a real one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Previews(vm: AppViewModel, open: (String) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val context = LocalContext.current
    QuietButton(if (shown) "Hide reward previews" else "Reward previews (sample data)", { shown = !shown })
    if (shown) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        @Composable fun chip(name: String, act: () -> Unit) = AssistChip(act, label = { Text(name) })
        fun show(u: Unlock) { vm.unlocks += u }
        chip("Achievement") { show(Unlock.Badge("first_lesson")) }
        chip("Gold achievement") { show(Unlock.Badge("level_5")) }
        chip("Booster") { show(Unlock.Booster(3, 120, "goal", false)) }
        chip("Booster, waiting") { show(Unlock.Booster(2, 30, "offer", true)) }
        chip("Run a 1-min boost") { vm.qaBoost(3, 1) }
        Text("Booster sounds: tap one to hear it (A is in use now)", Modifier.fillMaxWidth().padding(top = Spacing.s), style = SoftType.strong)
        listOf("On" to listOf(R.raw.sfx_boost_on, R.raw.sfx_boost_on_b, R.raw.sfx_boost_on_c),
            "Saved" to listOf(R.raw.sfx_boost_saved, R.raw.sfx_boost_saved_b, R.raw.sfx_boost_saved_c),
            "Up" to listOf(R.raw.sfx_boost_up, R.raw.sfx_boost_up_b, R.raw.sfx_boost_up_c),
            "Ended" to listOf(R.raw.sfx_boost_end, R.raw.sfx_boost_end_b, R.raw.sfx_boost_end_c)).forEach { (name, options) ->
            options.forEachIndexed { i, res -> chip("▶ $name ${"ABC"[i]}") { MediaPlayer.create(context, res)?.run { setOnCompletionListener { it.release() }; start() } } }
        }
        chip("Item: theme") { show(Unlock.Theme(1, "Sample")) }
        chip("Item: freeze") { show(Unlock.Freeze(1)) }
        listOf("Sample leaderboard", "Level up", "All rewards", "Rank up", "Rank down").forEach { p -> chip(p) { open(p) } }
        Buzz.entries.forEach { b -> chip("Haptic: " + b.name.lowercase().replace('_', ' ')) { haptics.play(b) } }
    }
}

@Composable
private fun Preview(vm: AppViewModel, what: String, close: () -> Unit) {
    BackHandler { close() }
    if (what == "Sample leaderboard") return SampleBoard(close)
    if (what.startsWith("Rank")) {
        val up = what == "Rank up"
        val place = if (up) 5 else 8
        val rows = (1..10).map { BoardRow("sample$it", it, if (it == place) "You" else "Sample $it", 400 - 30 * it, it == place) }
        val b = Board(true, LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 11), 31, rows)
        return BoardList("SAMPLE leaderboard", "Made-up rows for testing the movement. Not real learners.", b,
            { BoardSeen("sample$place", if (up) 8 else 5, if (up) 160 else rows[place - 1].xp) }, {}, close)
    }
    val l = vm.active?.levels?.firstOrNull() ?: return
    val all = CourseState(l.units.flatMap { u -> u.lessons.map { it.id } }.toSet())
    val level = what == "Level up"
    ResultScreen(vm, remember { ResultSummary(
        result = SessionResult(SessionKind.PRACTICE, "fr", null, 100, 92, 185_000, 6, emptySet(), emptySet()),
        streak = 7, streakExtended = !level, freezeEarned = false, freezesUsed = 0, goalJustReached = !level, courseCompleted = false,
        title = "Sample", testLevel = if (level) l.ordinal else null, levelTestPassed = if (level) true else null, level = l.ordinal,
        before = all, after = if (level) all.copy(passedLevelTests = setOf(l.ordinal)) else all, sparks = 50,
        achievements = if (level) listOf("level_1") else listOf("perfect_1", "streak_7", "level_5"),
    ) }, close, close)
}

/**
 * A leaderboard you can change: you earn XP and climb, or others earn XP and pass you. Made-up learners, kept in their own QA file
 * (not the real board, not your progress), so leaving and coming back shows a change once and then never again.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SampleBoard(close: () -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("qa_sample_board", 0)
    fun load() = (prefs.getString("xp", null) ?: SAMPLE_XP).split(',').map { it.toInt() }
    var xp by remember { mutableStateOf(load()) } // [0] is you, then Sample 1..12
    fun save(n: List<Int>) { prefs.edit().putString("xp", n.joinToString(",")).apply(); xp = n }
    val rows = xp.withIndex().sortedWith(compareByDescending<IndexedValue<Int>> { it.value }.thenBy { it.index })
        .mapIndexed { i, (who, x) -> BoardRow("qa$who", i + 1, if (who == 0) "You" else "Sample $who", x, who == 0) }
    val me = rows.first { it.me }
    val b = Board(true, LocalDate.now().with(java.time.DayOfWeek.MONDAY), LocalDate.now().with(java.time.DayOfWeek.SUNDAY),
        rows.getOrNull(me.rank - 2)?.let { it.xp - me.xp + 1 }, rows)
    BoardList("SAMPLE leaderboard", "Made-up learners for testing. Not real, and not saved to your progress.", b,
        { BoardSeen.parse(prefs.getString("seen", null)) }, { prefs.edit().putString("seen", BoardSeen(it.id, it.rank, it.xp).toString()).apply() }, close) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            AssistChip({ save(xp.toMutableList().also { it[0] += 50 }) }, label = { Text("You earn 50 XP") })
            AssistChip({ save(xp.toMutableList().also { it[0] += 150 }) }, label = { Text("You earn 150 XP") })
            AssistChip({
                // the two learners just below you get past you
                val below = rows.drop(me.rank).take(2).map { it.id.removePrefix("qa").toInt() }
                save(xp.mapIndexed { i, x -> if (i in below) xp[0] + 10 + 5 * below.indexOf(i) else x })
            }, label = { Text("Two others pass you") })
            AssistChip({ prefs.edit().clear().apply(); xp = load() }, label = { Text("Reset sample") })
        }
    }
}

private const val SAMPLE_XP = "120,420,360,310,270,240,200,170,150,100,80,60,30"

@Composable
private fun Entry(title: String, kind: String, st: NodeState, open: () -> Unit, done: () -> Unit) {
    val word = when (st) { NodeState.COMPLETED -> "done"; NodeState.AVAILABLE -> "open"; NodeState.LOCKED -> "locked in the course" }
    LinkRow(title, "$kind · $word", open, end = {
        if (st == NodeState.COMPLETED) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = LocalSoft.current.done)
        else QuietButton("Mark done", done)
    })
}
