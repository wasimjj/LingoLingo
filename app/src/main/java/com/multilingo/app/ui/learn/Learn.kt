package com.multilingo.app.ui.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.multilingo.app.domain.NodeState
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Badge
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.components.ScreenScaffold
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
    ScreenScaffold("Your path", onBack = null) {
        Text(a.packs.first().stage.title ?: "", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        a.levels.forEach { lv ->
            val unlocked = prog.levelUnlocked(lv.ordinal, state)
            val done = prog.levelCompleted(lv.ordinal, state)
            val progress = prog.levelProgress(lv.ordinal, state)
            SectionCard(onClick = { onLevel(lv.ordinal) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                    Badge(if (done) "✓" else if (!unlocked) "🔒" else lv.ordinal.toString(),
                        if (done) app.success else if (!unlocked) app.locked else MaterialTheme.colorScheme.primary,
                        if (done) app.onSuccess else MaterialTheme.colorScheme.onPrimary)
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { Tag("Level ${lv.ordinal}"); Tag(lv.cefr) }
                        Text(lv.title, style = MaterialTheme.typography.titleLarge)
                        lv.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                ProgressBar(progress, color = if (done) app.success else MaterialTheme.colorScheme.primary)
                Text(when { done -> "Completed"; !unlocked -> "Pass the level ${lv.ordinal - 1} test to unlock"; else -> "${(progress * 100).toInt()}% done" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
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

    ScreenScaffold("Level $n · ${lv.title}", onBack = onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { Tag(lv.cefr); Tag("${lv.units.size} units") }
        lv.description?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        if (lv.goals.isNotEmpty()) SectionCard("You'll be able to") { lv.goals.forEach { Text("✓ $it") } }

        lv.units.forEachIndexed { ui, u ->
            SectionCard("Unit ${ui + 1} · ${u.title}") {
                u.description?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                u.tip?.let { Text("💡 $it", style = MaterialTheme.typography.bodyMedium) }
                if (u.grammar.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    u.grammar.forEach { gid -> a.grammar[gid]?.let { g -> AssistChip(onClick = { grammarOpen = gid }, label = { Text("📖 ${g.title}") }) } }
                }
                HorizontalDivider()
                u.lessons.forEach { k ->
                    val st = prog.lessonState(k.id, state)
                    val best = vm.lessonBest(k.id)
                    val enabled = st != NodeState.LOCKED
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled) { startSession(vm.startLesson(k.id)) }
                            .padding(vertical = Space.s).semantics {
                                contentDescription = "${k.title ?: ""}, ${when (st) { NodeState.COMPLETED -> "completed"; NodeState.AVAILABLE -> "available"; NodeState.LOCKED -> "locked" }}"
                            },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m),
                    ) {
                        Text(if (st == NodeState.LOCKED) "🔒" else kindLabel(k.kind), style = MaterialTheme.typography.titleLarge)
                        Column(Modifier.weight(1f)) {
                            Text(k.title ?: k.kind.name.lowercase(), style = MaterialTheme.typography.titleMedium,
                                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(k.kind.name.lowercase().replaceFirstChar { it.uppercase() } + (best?.let { " · best $it%" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (st == NodeState.COMPLETED) Text("✓", color = app.success, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }

        val testState = prog.levelTestState(n, state)
        SectionCard("Level test", container = if (testState == NodeState.COMPLETED) app.successContainer else null) {
            Text(when (testState) {
                NodeState.COMPLETED -> "Passed. You can retake it any time for practice."
                NodeState.AVAILABLE -> "${lv.test.passMark}% to pass. It mixes everything from this level."
                NodeState.LOCKED -> "Finish all lessons of this level to take the test."
            })
            ChunkyButton(if (testState == NodeState.COMPLETED) "Retake test" else "Take the test", { startSession(vm.startLevelTest(n)) },
                Modifier.fillMaxWidth(), enabled = testState != NodeState.LOCKED,
                style = if (testState == NodeState.COMPLETED) ButtonStyle.OUTLINE else ButtonStyle.PRIMARY)
        }

        if (lv.scenarios.isNotEmpty()) SectionCard("Real-life conversations") {
            lv.scenarios.mapNotNull { a.scenarios[it] }.forEach { sc ->
                TextButton(onClick = { onScenario(sc.id) }) { Text("💬 ${sc.title}") }
            }
        }

        SectionCard("Vocabulary in this level") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                lv.test.vocab.mapNotNull { a.vocab[it] }.forEach { v ->
                    AssistChip(onClick = { onVocab(v.id) }, label = { Text((v.emoji?.let { "$it " } ?: "") + v.text) })
                }
            }
        }
    }

    grammarOpen?.let { gid ->
        val g = a.grammar[gid]
        AlertDialog(
            onDismissRequest = { grammarOpen = null },
            title = { Text(g?.title ?: "") },
            text = { Column(Modifier) { MarkdownText(g?.body ?: "") } },
            confirmButton = { TextButton(onClick = { grammarOpen = null }) { Text("Got it") } },
        )
    }
}


/** Minimal Markdown for grammar notes: paragraphs, bullet lists, **bold**, *italic* and simple tables. */
@Composable
fun MarkdownText(md: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        md.trim().lines().forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> {}
                line.matches(Regex("^\\|[-| :]+\\|$")) -> {} // table separator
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
