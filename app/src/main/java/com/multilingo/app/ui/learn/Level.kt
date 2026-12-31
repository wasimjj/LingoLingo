package com.multilingo.app.ui.learn

import com.multilingo.app.ui.components.InFront
import com.multilingo.app.ui.components.RollingNumber
import com.multilingo.app.ui.components.arrives
import com.multilingo.app.ui.components.travels
import com.multilingo.app.ui.components.popIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.LessonPack
import com.multilingo.app.data.LoadedCourse
import com.multilingo.app.data.Outcome
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.LevelView
import com.multilingo.app.domain.NodeState
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.UnitView
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.home.nextAction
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
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** Learning outcomes. Drafts exist only in debug builds (see OutcomeFilter) and always carry a visible label. */
@Composable
private fun Outcomes(outcomes: List<Outcome>) = outcomes.forEach { o ->
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(if (o.review.approved) stringResource(R.string.level_goal_item, o.text) else o.text, style = SoftType.body, color = LocalSoft.current.text)
        if (!o.review.approved) Tag(stringResource(R.string.outcome_draft))
    }
}

internal fun kindName(k: LessonKind) = when (k) {
    LessonKind.LEARN -> R.string.kind_learn; LessonKind.PRACTICE -> R.string.kind_practice; LessonKind.LISTENING -> R.string.kind_listening
    LessonKind.SPEAKING -> R.string.kind_speaking; LessonKind.REVIEW -> R.string.kind_review; LessonKind.CHECKPOINT -> R.string.kind_checkpoint
}

private const val WORDS = 12

/** One level: how far, its units with their lessons, the test, what opens next, then conversations, goals and words. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelScreen(vm: AppViewModel, n: Int, onBack: () -> Unit, onVocab: (String) -> Unit, onScenario: (String) -> Unit, onLevel: (Int) -> Unit,
                startSession: (Boolean) -> Unit, onEpisode: (String) -> Unit = {}) {
    val a = vm.active ?: return
    val prog = vm.progression ?: return
    val (map, news) = courseMapArriving(vm, "level$n", prog)
    val l = map.level(n) ?: return
    val lv = l.level
    val position = vm.position
    val next = nextAction(vm, position, startSession)
    var grammarOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var allWords by rememberSaveable(n) { mutableStateOf(false) }

    LazyScreen(stringResource(R.string.tag_level, n), onBack = onBack, bottom = {
        if (position != null && next != null) {
            if (position.levelNumber == n) SoftButton(next.lessonTitle?.let { stringResource(R.string.goal_continue, it) } ?: stringResource(R.string.goal_take_test), next.start, Modifier.fillMaxWidth())
            else SoftButton(stringResource(R.string.level_go_current, position.levelNumber), { onLevel(position.levelNumber) }, Modifier.fillMaxWidth())
        }
    }) {
        item(key = "head") { Head(l) }
        news?.let { item(key = "news") { NewsNote(it) } }
        item(key = "progress") { Progress(l) }
        if (l.status == StepStatus.NEXT || l.status == StepStatus.LOCKED) item(key = "jump") {
            SoftCard {
                SoftHeading(stringResource(R.string.level_jump_title))
                Muted(stringResource(R.string.level_jump_body, n - 1))
                SoftButton(stringResource(R.string.jump_take, n - 1), { vm.startLevelTest(n - 1, startSession) }, Modifier.fillMaxWidth())
            }
        }
        // The newsroom episode sits after Unit 2, once its words are taught (or after the only unit).
        val after = minOf(1, l.units.lastIndex)
        l.units.forEachIndexed { i, u ->
            item(key = u.unit.id) { UnitCard(vm, a, u, n, { grammarOpen = it }, startSession) }
            if (i == after) lv.episode?.let { a.episodes[it] }?.let { ep -> item(key = "episode") { EpisodeCard(vm, ep, after + 1, u.status == StepStatus.DONE, onEpisode) } }
        }
        item(key = "test") { TestCard(vm, l, startSession) }
        item(key = "opens") {
            Column(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.level_opens_heading), style = SoftType.label, color = LocalSoft.current.muted)
                val after = map.after(n)
                Text(when {
                    !l.testPassed -> opensAfter(l, after)
                    after != null -> stringResource(R.string.path_level_opened, after.number, after.level.title)
                    else -> stringResource(R.string.path_last_level)
                }, style = SoftType.body, color = LocalSoft.current.text)
            }
        }
        if (lv.scenarios.isNotEmpty()) {
            item(key = "talks") { SoftHeading(stringResource(R.string.level_conversations)) }
            items(lv.scenarios.mapNotNull { a.scenarios[it] }, key = { it.id }) { sc ->
                val open = vm.scenarioUnlocked(sc)
                SoftCard(onClick = if (open) ({ onScenario(sc.id) }) else null, depth = if (open) 3.dp else 0.dp) {
                    SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
                        // Every row has the same slot in front, so titles line up whoever is drawn there.
                        Box(Modifier.travels("talk-${sc.id}").size(44.dp).clip(CircleShape).background(LocalSoft.current.inset), contentAlignment = Alignment.Center) { if (!open) Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(17.dp), tint = LocalSoft.current.muted) else sc.characters.firstNotNullOfOrNull { ch -> vm.roles.castFor(sc.id, ch.id)?.let(Cast::byId) }?.let {
                            CharacterAvatar(it, size = 44.dp, expression = Expression.HAPPY, ring = LocalSoft.current.line, background = LocalSoft.current.inset)
                        } ?: Icon(painterResource(R.drawable.ic_speaker), null, Modifier.size(20.dp), tint = LocalSoft.current.accent) }
                        Column(Modifier.weight(1f)) {
                            Text(sc.title, style = SoftType.strong, color = if (open) LocalSoft.current.text else LocalSoft.current.muted)
                            if (!open) Muted(stringResource(R.string.scenario_unlocks_at, sc.unlockLevel)) else sc.characters.firstOrNull()?.name?.let { Muted(it) }
                        }
                    }
                }
            }
        }
        if (lv.outcomes.isNotEmpty()) item(key = "goals") { SoftCard { SoftHeading(stringResource(R.string.level_goals)); Outcomes(lv.outcomes) } }
        item(key = "words") {
            SoftCard(gap = Spacing.s) {
                val words = lv.test.vocab.mapNotNull { a.vocab[it] }
                SoftHeading(stringResource(R.string.level_vocab))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    (if (allWords) words else words.take(WORDS)).forEach { v -> AssistChip(onClick = { onVocab(v.id) }, label = { Text((v.emoji?.let { "$it " } ?: "") + v.text) }) }
                }
                if (words.size > WORDS) QuietButton(if (allWords) stringResource(R.string.level_fewer_words) else plural(R.plurals.level_all_words, words.size, words.size), { allWords = !allWords }, Modifier.fillMaxWidth())
            }
        }
    }

    grammarOpen?.let { gid ->
        InFront()
        val g = a.grammar[gid]
        AlertDialog(
            onDismissRequest = { grammarOpen = null },
            title = { Text(g?.title ?: "") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { MarkdownText(g?.body ?: "") } },
            confirmButton = { TextButton(onClick = { grammarOpen = null }) { Text(stringResource(R.string.action_got_it)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Head(l: LevelView) {
    val c = LocalSoft.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(l.level.title, Modifier.semantics { heading() }, style = SoftType.title, color = c.text)
        l.level.description?.let { Text(it, style = SoftType.body, color = c.muted) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            SoftTag(
                when (l.status) {
                    StepStatus.CURRENT -> stringResource(R.string.path_here)
                    StepStatus.NEXT, StepStatus.LOCKED -> stringResource(R.string.path_opens_after, l.number - 1)
                    else -> l.status.word()
                },
                when (l.status) { StepStatus.DONE -> Tone.DONE; StepStatus.CURRENT, StepStatus.OPEN -> Tone.ACCENT; else -> Tone.NEUTRAL },
            )
            if (l.level.coverage.isNotEmpty()) SoftTag(l.level.cefr)
        }
    }
}

@Composable
private fun Progress(l: LevelView) {
    val c = LocalSoft.current
    val color = if (l.status == StepStatus.DONE) c.done else c.accent
    SoftCard {
        val ring = @Composable {
            SoftRing(l.progress, Modifier.arrives("level-${l.number}"), size = 72.dp.withText(), stroke = 7.dp, color = color) { RollingNumber(l.percent, SoftType.strong, color) { stringResource(R.string.result_percent_value, it) } }
        }
        val text = @Composable { m: Modifier ->
            Column(m) {
                Text(stringResource(R.string.level_units_done, l.unitsDone, l.units.size), style = SoftType.strong, color = c.text)
                Text(stringResource(R.string.course_unit_lessons, l.lessonsDone, l.lessons), style = SoftType.strong, color = c.muted)
                Muted(leftOf(l))
            }
        }
        if (largeText()) { ring(); text(Modifier) } else SoftRow(gap = Spacing.l) { ring(); text(Modifier.weight(1f)) }
        Segments(l)
    }
}

/** A flat card for what is done or later, a raised one for where the learner is. */
@Composable
private fun StepCard(here: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalSoft.current
    // The card itself grows and shrinks, not the space around it, so nothing below is left waiting.
    Column(
        Modifier.fillMaxWidth().raised(depth = if (here) 5.dp else 0.dp, color = if (here) c.surface else c.ground, border = if (here) hereEdge() else c.line)
            .then(if (LocalReduceMotion.current) Modifier else Modifier.animateContentSize(tween(250))).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.s), content = content,
    )
}

/** A unit: its state and progress always, its lessons when open. The current unit starts open; any unit can be opened to look inside. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitCard(vm: AppViewModel, a: LoadedCourse, u: UnitView, level: Int, onGrammar: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val c = LocalSoft.current
    val here = u.status == StepStatus.CURRENT
    var chosen by rememberSaveable(u.unit.id, here) { mutableStateOf<Boolean?>(null) }
    val open = chosen ?: here
    val openWord = stringResource(if (open) R.string.level_unit_open else R.string.level_unit_closed)
    StepCard(here) {
        SoftRow(Modifier.clip(RoundedCornerShape(SoftShape.small)).clickable(role = Role.Button) { chosen = !open }.heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) { stateDescription = openWord }) {
            u.status.Marker(u.number, u.share)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.level_unit_number, u.number) + stringResource(R.string.dot_separator) + u.status.word(), style = SoftType.label,
                    color = when (u.status) { StepStatus.DONE -> c.done; StepStatus.CURRENT, StepStatus.OPEN -> c.accent; else -> c.muted })
                Text(u.unit.title, style = SoftType.strong, color = if (u.status == StepStatus.LOCKED || u.status == StepStatus.NEXT) c.muted else c.text)
                Muted(stringResource(R.string.course_unit_lessons, u.done, u.total))
            }
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, Modifier.size(24.dp), tint = c.muted)
        }
        if (here) SoftProgress(u.share, height = 8.dp)
        if (open) {
            val current = vm.position?.lesson?.id
            u.unit.lessons.forEachIndexed { i, k -> LessonRow(vm, k, i + 1, level, current, startSession) }
            HorizontalDivider(color = c.line)
            u.unit.description?.let { Muted(it) }
            u.unit.tip?.let { Text(stringResource(R.string.tip_line, it), style = SoftType.small, color = c.text) }
            if (u.unit.grammar.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                u.unit.grammar.forEach { gid -> a.grammar[gid]?.let { g -> AssistChip(onClick = { onGrammar(gid) }, label = { Text(stringResource(R.string.level_grammar_chip, g.title.orEmpty())) }) } }
            }
            Outcomes(u.unit.outcomes)
        }
    }
}

@Composable
/** [current] is the id of the lesson the learner is on, worked out once by the caller: finding it walks the whole course. */
internal fun LessonRow(vm: AppViewModel, k: LessonPack, number: Int, level: Int, current: String?, startSession: (Boolean) -> Unit, pulse: Boolean = false) {
    val c = LocalSoft.current
    val prog = vm.progression ?: return
    val st = prog.lessonState(k.id, vm.courseState())
    val now = current == k.id
    val kind = stringResource(kindName(k.kind))
    val title = k.title ?: kind
    val best = vm.lessonBest(k.id)
    val a11y = stringResource(when (st) { NodeState.COMPLETED -> R.string.lesson_state_completed; NodeState.AVAILABLE -> R.string.lesson_state_available; NodeState.LOCKED -> R.string.lesson_state_locked }, title)
    var asking by remember { mutableStateOf(false) }
    if (asking) {
        InFront()
        // In a level that is open: a short test on the lessons before this one. In a later level: the test of the level before it.
        val inLevel = prog.levelUnlocked(level, vm.courseState())
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.level_jump_title)) },
            text = { Text(if (inLevel) stringResource(R.string.lesson_test_body) else stringResource(R.string.level_jump_body, level - 1)) },
            confirmButton = { TextButton(onClick = { asking = false; if (inLevel) vm.startLessonTest(level, k.id, startSession) else vm.startLevelTest(level - 1, startSession) }) {
                Text(if (inLevel) stringResource(R.string.lesson_test_take) else stringResource(R.string.jump_take, level - 1)) } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    val status = when (st) { NodeState.COMPLETED -> StepStatus.DONE; NodeState.LOCKED -> StepStatus.LOCKED; NodeState.AVAILABLE -> StepStatus.OPEN }
    SoftRow(
        Modifier.clip(RoundedCornerShape(SoftShape.small)).background(if (now) c.accentSoft else Color.Transparent)
            .clickable(role = Role.Button) { if (st == NodeState.LOCKED) asking = true else vm.startLesson(k.id, startSession) }
            .heightIn(min = 48.dp).padding(horizontal = Spacing.s, vertical = Spacing.xs).semantics(mergeDescendants = true) { contentDescription = a11y },
    ) {
        // [pulse]: just became the current lesson, so its marker bounces once.
        Box(if (pulse) Modifier.popIn() else Modifier) { status.Marker(number, 0f, 30.dp) }
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.travels("lesson-${k.id}"), style = SoftType.strong, color = if (now) c.onAccentSoft else if (st == NodeState.LOCKED) c.muted else c.text)
            val (parts, done) = vm.lessonParts(k.id, level)
            val steps = remember(k.id, parts) { vm.active?.course?.lesson(k.id)?.let { l -> parts.indices.sumOf { LessonParts.count(l, parts, it) } } ?: 0 }
            val size = stringResource(R.string.dot_separator) + when {
                parts.size < 2 -> plural(R.plurals.lesson_steps, steps, steps)
                done.isEmpty() -> plural(R.plurals.lesson_parts, parts.size, parts.size)
                else -> stringResource(R.string.part_of_done, done.size, parts.size)
            }
            Text((best?.let { stringResource(R.string.lesson_best, kind, it) } ?: kind) + size, style = SoftType.small, color = if (now) c.onAccentSoft else c.muted)
            if (now && parts.size > 1) com.multilingo.app.ui.lesson.PartSegments(parts.size, done, parts.indices.firstOrNull { it !in done },
                label = stringResource(R.string.part_of_done, done.size, parts.size), modifier = Modifier.padding(top = Spacing.xs), height = 8.dp)
        }
        if (now && !largeText()) Text(stringResource(R.string.path_now), style = SoftType.label, color = c.onAccentSoft)
    }
}

/** Kami Newsroom: optional and replayable, open once the unit before it is done. */
@Composable
internal fun EpisodeCard(vm: AppViewModel, ep: com.multilingo.app.data.EpisodePack, unit: Int, unitDone: Boolean, onEpisode: (String) -> Unit) {
    val c = LocalSoft.current
    val best = vm.episodeBest(ep.id)
    val open = unitDone || best != null
    SoftCard(onClick = if (open) ({ onEpisode(ep.id) }) else null, depth = if (open) 3.dp else 0.dp) {
        SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(c.inset), contentAlignment = Alignment.Center) {
                if (open) Text(ep.emoji ?: "📰", style = SoftType.strong) else Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(17.dp), tint = c.muted)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.newsroom_name), style = SoftType.label, color = if (open) c.accent else c.muted)
                Text(ep.title, style = SoftType.strong, color = if (open) c.text else c.muted)
                Muted(when {
                    best != null -> stringResource(R.string.scenario_best_score, best)
                    open -> stringResource(R.string.newsroom_card)
                    else -> stringResource(R.string.newsroom_opens, unit)
                })
            }
        }
        if (!ep.review.approved) Tag(stringResource(R.string.outcome_draft))
    }
}

@Composable
private fun TestCard(vm: AppViewModel, l: LevelView, startSession: (Boolean) -> Unit) {
    val c = LocalSoft.current
    val here = l.status == StepStatus.CURRENT && l.currentUnit == null && !l.testPassed
    StepCard(here) {
        SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
            (if (l.testPassed) StepStatus.DONE else StepStatus.OPEN).Marker(l.units.size + 1, 0f)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.level_test), style = SoftType.strong, color = c.text)
                Muted(if (l.testPassed) stringResource(R.string.level_test_passed) else stringResource(R.string.level_test_available, l.level.test.passMark))
                if (!l.testPassed && l.lessonsLeft > 0) Muted(stringResource(R.string.level_test_skip))
            }
        }
        // When the test is the next step, the main button at the bottom starts it.
        if (!here) QuietButton(stringResource(if (l.testPassed) R.string.level_test_retake else R.string.home_take_test),
            { vm.startLevelTest(l.number, startSession) }, Modifier.fillMaxWidth())
    }
}
