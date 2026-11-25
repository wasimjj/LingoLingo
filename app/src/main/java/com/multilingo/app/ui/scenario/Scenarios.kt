package com.multilingo.app.ui.scenario

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.multilingo.app.domain.MatchQuality
import com.multilingo.app.domain.ScenarioLine
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ChatLine
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

private val CATEGORY = linkedMapOf(
    "greetings" to "👋 Meeting people", "cafe" to "☕ Cafés and restaurants", "shopping" to "🛍️ Shopping",
    "transport" to "🚆 Getting around", "hotel" to "🏨 Hotels", "everyday" to "🏠 Everyday life",
    "work" to "💼 Work", "problems" to "⚠️ Unexpected situations",
)

/** Practice tab: real-life scenarios by category, plus quick reviews. */
@Composable
fun ScenarioListScreen(vm: AppViewModel, onScenario: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val records = vm.scenarioRecords()
    ScreenScaffold("Practice", onBack = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ChunkyButton("Daily review", { startSession(vm.startDailyReview()) }, Modifier.weight(1f), enabled = vm.dueCount() > 0, style = ButtonStyle.SECONDARY)
            ChunkyButton("Mistakes", { startSession(vm.startMistakesReview()) }, Modifier.weight(1f), enabled = vm.mistakes().isNotEmpty(), style = ButtonStyle.OUTLINE)
        }
        Text("Real-life conversations", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (a.scenarios.isEmpty()) Text("This course has no conversations yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        CATEGORY.forEach { (cat, label) ->
            val list = a.scenarios.values.filter { it.category == cat }.sortedBy { it.unlockLevel }
            if (list.isEmpty()) return@forEach
            Text(label, style = MaterialTheme.typography.titleMedium)
            list.forEach { sc ->
                val unlocked = vm.scenarioUnlocked(sc)
                val rec = records[sc.id]
                SectionCard(onClick = if (unlocked) ({ onScenario(sc.id) }) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sc.title, style = MaterialTheme.typography.titleMedium,
                                color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (unlocked) sc.description ?: "" else "Unlocks at level ${sc.unlockLevel}",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Tag(sc.cefr)
                    }
                    if (rec != null) Text("★".repeat(rec.stars) + "☆".repeat(3 - rec.stars) + "  best ${rec.best}%", color = LocalAppColors.current.xp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScenarioScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val a = vm.active ?: return
    val sc = a.scenarios[id] ?: return
    LaunchedEffect(id) { if (vm.scenario?.scenario?.id != id) vm.startScenario(id) }
    val s = vm.scenario?.takeIf { it.scenario.id == id } ?: return
    @Suppress("UNUSED_VARIABLE") val tick = vm.scenarioTick
    var started by rememberSaveable(id) { mutableStateOf(false) }
    var aiMode by rememberSaveable(id) { mutableStateOf(false) }
    var input by rememberSaveable(id) { mutableStateOf("") }
    var showTr by rememberSaveable { mutableStateOf(true) }
    var hint by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val names = sc.characters.associate { it.id to (it.name ?: it.id) }
    val app = LocalAppColors.current
    val listState = rememberLazyListState()

    if (!started) {
        ScreenScaffold(sc.title, onBack = onBack) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { Tag(sc.cefr); Tag(CATEGORY[sc.category] ?: sc.category) }
            SectionCard("The situation") { Text(sc.context ?: sc.description ?: "") }
            SectionCard("Your goals") { sc.objectives.forEach { Text("☐ ${it.text ?: it.id}") } }
            SectionCard("Useful words") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    sc.vocab.mapNotNull { a.vocab[it] }.forEach { v -> AssistChip(onClick = { onVocab(v.id) }, label = { Text("${v.text} · ${v.gloss.firstOrNull() ?: ""}") }) }
                }
            }
            SectionCard("How to play") {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    FilterChip(!aiMode, { aiMode = false }, label = { Text("Scripted (offline)") })
                    FilterChip(aiMode, { aiMode = true }, label = { Text("AI character") })
                }
                Text(if (aiMode) "An AI plays the character and can react to anything you say. AI can make mistakes; your goals are checked against reviewed answers. Needs sign-in and the server."
                    else "A written conversation with several possible paths. Type or tap your answers; it works offline.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ChunkyButton("Start conversation", { vm.startScenario(id); started = true }, Modifier.fillMaxWidth())
        }
        return
    }

    val met = if (aiMode) vm.aiScenarioMet else s.objectivesMet
    val finished = !aiMode && s.isFinished
    LaunchedEffect(s.lines.size, vm.aiScenarioLines.size) {
        val n = if (aiMode) vm.aiScenarioLines.size + 1 else s.lines.size
        if (n > 0) listState.animateScrollToItem(n - 1)
    }
    LaunchedEffect(s.lines.size) {
        if (!aiMode && vm.profile.settings.autoPlayAudio) (s.lines.lastOrNull() as? ScenarioLine.Character)?.let { vm.speak(it.text) }
    }

    ScreenScaffold(sc.title, onBack = onBack, scroll = false, actions = {
        TextButton(onClick = { showTr = !showTr }) { Text(if (showTr) "Hide translation" else "Translate") }
    }) {
        Text("Goals: " + sc.objectives.joinToString("  ") { (if (it.id in met) "✅ " else "⬜ ") + (it.text ?: it.id) },
            style = MaterialTheme.typography.bodySmall)
        if (aiMode) Tag("AI character · may make mistakes", app.xp.copy(alpha = 0.3f), MaterialTheme.colorScheme.onSurface)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (!aiMode) items(s.lines) { line ->
                when (line) {
                    is ScenarioLine.Character -> Bubble(false, "${names[line.characterId]}", line.text, if (showTr) line.translation else null, onSpeak = { vm.speak(line.text) })
                    is ScenarioLine.Learner -> Bubble(true, null, line.text, when (line.quality) {
                        MatchQuality.EXACT -> null
                        MatchQuality.CLOSE -> "✓ ${line.note ?: ""}"
                        MatchQuality.LOOSE -> "✓ Understood. Another way to say it: ${line.suggestion}"
                        MatchQuality.NONE -> "Not understood — try again or ask for a hint."
                    })
                }
            } else {
                item { Bubble(false, names[sc.turns.getValue(sc.start).by], sc.turns.getValue(sc.start).say, if (showTr) sc.turns.getValue(sc.start).tr else null, onSpeak = { vm.speak(sc.turns.getValue(sc.start).say) }) }
                items(vm.aiScenarioLines) { l: ChatLine ->
                    Bubble(l.fromLearner, if (l.fromLearner) null else names[sc.characters.first().id] + (l.model?.takeIf { it.isNotBlank() }?.let { " · AI ($it)" } ?: ""),
                        l.text, null, error = l.error, onSpeak = if (!l.fromLearner && !l.error) ({ vm.speak(l.text) }) else null)
                }
            }
        }
        hint?.let { Text("💡 $it", Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (finished) {
            val score = s.score()
            SectionCard("Conversation complete!", container = app.successContainer) {
                Text("★".repeat(score.stars) + "☆".repeat(3 - score.stars), style = MaterialTheme.typography.headlineSmall, color = app.xp)
                Text("Score ${score.percent}% · goals ${score.objectivesMet}/${score.objectivesTotal} · hints ${score.hintsUsed}")
                sc.reviewNote?.let { Text("💡 $it") }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    ChunkyButton("Play again", { vm.startScenario(id); hint = null }, Modifier.weight(1f), style = ButtonStyle.OUTLINE)
                    ChunkyButton("Done", onBack, Modifier.weight(1f))
                }
            }
        } else {
            if (!aiMode && (sc.cefr.startsWith("Pre") || sc.cefr.startsWith("A1"))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    s.suggestions().forEach { sug -> AssistChip(onClick = { input = sug }, label = { Text(sug) }) }
                }
            }
            Row(Modifier.imePadding().navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(input, { input = it.take(300) }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Your answer in ${vm.registry[a.target]?.displayName(vm.profile.languages.ui)}") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (aiMode) vm.sendAiScenario(input) else vm.answerScenario(input); input = ""; hint = null
                    }))
                ChunkyButton("Send", { if (aiMode) vm.sendAiScenario(input) else vm.answerScenario(input); input = ""; hint = null },
                    enabled = input.isNotBlank() && !vm.aiBusy)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (!aiMode) TextButton(onClick = { hint = vm.scenarioHint() }) { Text(if (s.shouldOfferHint) "💡 Need a hint?" else "Hint") }
                if (aiMode) TextButton(onClick = { vm.finishAiScenario(); onBack() }) { Text("Finish and save") }
                if (vm.aiBusy) Text("…", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

@Composable
private fun Bubble(mine: Boolean, who: String?, text: String, sub: String?, error: Boolean = false, onSpeak: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        Column(
            Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(16.dp))
                .background(when { error -> scheme.errorContainer; mine -> scheme.primaryContainer; else -> scheme.surfaceVariant })
                .padding(Space.m),
        ) {
            who?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant) }
            Text(text, style = MaterialTheme.typography.bodyLarge)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        }
        onSpeak?.let { SpeakerButton(it, size = 40.dp, label = "Play") }
    }
}
