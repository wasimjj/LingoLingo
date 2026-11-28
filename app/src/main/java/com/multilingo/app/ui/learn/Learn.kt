package com.multilingo.app.ui.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.i18n.plural
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.multilingo.app.data.LessonKind
import com.multilingo.app.data.Outcome
import com.multilingo.app.domain.NodeState
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Badge
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

/** The learning path: every level with its CEFR band and progress. */
@Composable
fun PathScreen(vm: AppViewModel, onLevel: (Int) -> Unit) {
    val a = vm.active ?: return
    val prog = vm.progression ?: return
    val state = vm.courseState()
    val app = LocalAppColors.current
    LazyScreen(stringResource(R.string.path_title), onBack = null) {
        item { Text(a.packs.first().stage.title ?: "", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(a.levels, key = { it.id }) { lv ->
            val unlocked = prog.levelUnlocked(lv.ordinal, state)
            val done = prog.levelCompleted(lv.ordinal, state)
            val progress = prog.levelProgress(lv.ordinal, state)
            SectionCard(onClick = { onLevel(lv.ordinal) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    Badge(if (done) "✓" else if (!unlocked) "🔒" else lv.ordinal.toString(),
                        if (done) app.success else if (!unlocked) app.locked else MaterialTheme.colorScheme.primary,
                        if (done) app.onSuccess else MaterialTheme.colorScheme.onPrimary)
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { Tag(stringResource(R.string.tag_level, lv.ordinal)); if (lv.coverage.isNotEmpty()) Tag(lv.cefr) }
                        Text(lv.title, style = MaterialTheme.typography.titleLarge)
                        lv.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                ProgressBar(progress, color = if (done) app.success else MaterialTheme.colorScheme.primary)
                Text(when { done -> stringResource(R.string.path_completed); !unlocked -> stringResource(R.string.path_unlock_hint, lv.ordinal - 1); else -> stringResource(R.string.path_percent_done, (progress * 100).toInt()) },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Learning outcomes. Drafts exist only in debug builds (see OutcomeFilter) and always carry a visible label. */
@Composable
private fun Outcomes(outcomes: List<Outcome>) = outcomes.forEach { o ->
    Column(Modifier.fillMaxWidth()) {
        Text(if (o.review.approved) stringResource(R.string.level_goal_item, o.text) else o.text)
        if (!o.review.approved) Tag(stringResource(R.string.outcome_draft))
    }
}

private fun kindName(k: LessonKind) = when (k) {
    LessonKind.LEARN -> R.string.kind_learn; LessonKind.PRACTICE -> R.string.kind_practice; LessonKind.LISTENING -> R.string.kind_listening
    LessonKind.SPEAKING -> R.string.kind_speaking; LessonKind.REVIEW -> R.string.kind_review; LessonKind.CHECKPOINT -> R.string.kind_checkpoint
}

private fun kindLabel(k: LessonKind) = when (k) {
    LessonKind.LEARN -> "📘" ; LessonKind.PRACTICE -> "💪"; LessonKind.LISTENING -> "🎧"
    LessonKind.SPEAKING -> "🎤"; LessonKind.REVIEW -> "🔁"; LessonKind.CHECKPOINT -> "🏁"
}

/** One level: goals, units with lessons and grammar, vocabulary, scenarios and the level test. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LevelScreen(vm: AppViewModel, n: Int, onBack: () -> Unit, onVocab: (String) -> Unit, onScenario: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val lv = a.levels.firstOrNull { it.ordinal == n } ?: return
    val prog = vm.progression ?: return
    val state = vm.courseState()
    val app = LocalAppColors.current
    var grammarOpen by rememberSaveable { mutableStateOf<String?>(null) }

    LazyScreen(stringResource(R.string.level_title, n, lv.title), onBack = onBack) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { if (lv.coverage.isNotEmpty()) Tag(lv.cefr); Tag(plural(R.plurals.level_units, lv.units.size, lv.units.size)) } }
        lv.description?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge) } }
        if (lv.outcomes.isNotEmpty()) item { SectionCard(stringResource(R.string.level_goals)) { Outcomes(lv.outcomes) } }

        itemsIndexed(lv.units, key = { _, u -> u.id }) { ui, u ->
            SectionCard(stringResource(R.string.level_unit, ui + 1, u.title.orEmpty())) {
                u.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                u.tip?.let { Text(stringResource(R.string.tip_line, it), style = MaterialTheme.typography.bodyMedium) }
                Outcomes(u.outcomes)
                if (u.grammar.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    u.grammar.forEach { gid -> a.grammar[gid]?.let { g -> AssistChip(onClick = { grammarOpen = gid }, label = { Text(stringResource(R.string.level_grammar_chip, g.title.orEmpty())) }) } }
                }
                HorizontalDivider()
                u.lessons.forEach { k ->
                    val st = prog.lessonState(k.id, state)
                    val best = vm.lessonBest(k.id)
                    val enabled = st != NodeState.LOCKED
                    val kind = stringResource(kindName(k.kind))
                    val title = k.title ?: kind
                    val a11y = stringResource(when (st) { NodeState.COMPLETED -> R.string.lesson_state_completed; NodeState.AVAILABLE -> R.string.lesson_state_available; NodeState.LOCKED -> R.string.lesson_state_locked }, title)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { vm.startLesson(k.id, startSession) }
                            .padding(vertical = Space.s).semantics { contentDescription = a11y },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
                    ) {
                        Text(if (st == NodeState.LOCKED) "🔒" else kindLabel(k.kind), style = MaterialTheme.typography.titleLarge)
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(best?.let { stringResource(R.string.lesson_best, kind, it) } ?: kind,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (st == NodeState.COMPLETED) Text("✓", color = app.success, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }

        val testState = prog.levelTestState(n, state)
        item { SectionCard(stringResource(R.string.level_test), container = if (testState == NodeState.COMPLETED) app.successContainer else null) {
            Text(when (testState) {
                NodeState.COMPLETED -> stringResource(R.string.level_test_passed)
                NodeState.AVAILABLE -> stringResource(R.string.level_test_available, lv.test.passMark)
                NodeState.LOCKED -> stringResource(R.string.level_test_locked)
            })
            ChunkyButton(stringResource(if (testState == NodeState.COMPLETED) R.string.level_test_retake else R.string.home_take_test), { vm.startLevelTest(n, startSession) },
                Modifier.fillMaxWidth(), enabled = testState != NodeState.LOCKED,
                style = if (testState == NodeState.COMPLETED) ButtonStyle.OUTLINE else ButtonStyle.PRIMARY)
        } }

        if (lv.scenarios.isNotEmpty()) item { SectionCard(stringResource(R.string.level_conversations)) {
            lv.scenarios.mapNotNull { a.scenarios[it] }.forEach { sc ->
                TextButton(onClick = { onScenario(sc.id) }) { Text(stringResource(R.string.level_scenario_item, sc.title)) }
            }
        } }

        item { SectionCard(stringResource(R.string.level_vocab)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                lv.test.vocab.mapNotNull { a.vocab[it] }.forEach { v ->
                    AssistChip(onClick = { onVocab(v.id) }, label = { Text((v.emoji?.let { "$it " } ?: "") + v.text) })
                }
            }
        } }
    }

    grammarOpen?.let { gid ->
        val g = a.grammar[gid]
        AlertDialog(
            onDismissRequest = { grammarOpen = null },
            title = { Text(g?.title ?: "") },
            text = { Column(Modifier) { MarkdownText(g?.body ?: "") } },
            confirmButton = { TextButton(onClick = { grammarOpen = null }) { Text(stringResource(R.string.action_got_it)) } },
        )
    }
}


private val TABLE_RULE = Regex("^\\|[-| :]+\\|$")

/** Minimal Markdown for grammar notes: paragraphs, bullet lists, **bold**, *italic* and simple tables. */
@Composable
fun MarkdownText(md: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        md.trim().lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> {}
                TABLE_RULE.matches(line) -> {} // table separator
                line.startsWith("|") -> Text(inline(line.trim('|').split("|").joinToString("   ") { it.trim() }),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                line.startsWith("- ") -> Text(inline("• " + line.removePrefix("- ")))
                else -> Text(inline(line))
            }
        }
    }
}

private fun inline(s: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < s.length) {
        when {
            s.startsWith("**", i) -> { val end = s.indexOf("**", i + 2); if (end < 0) { append(s.substring(i)); i = s.length } else { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.substring(i + 2, end)) }; i = end + 2 } }
            s[i] == '*' -> { val end = s.indexOf('*', i + 1); if (end < 0) { append(s[i]); i++ } else { withStyle(SpanStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(s.substring(i + 1, end)) }; i = end + 1 } }
            else -> { append(s[i]); i++ }
        }
    }
}
