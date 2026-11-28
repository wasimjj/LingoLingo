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
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.i18n.resolve
import com.multilingo.app.ui.lesson.gradeNoteText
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
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

/** Scenario category codes from the content → interface labels (in display order). */
private val CATEGORY = linkedMapOf(
    "greetings" to R.string.cat_greetings, "cafe" to R.string.cat_cafe, "shopping" to R.string.cat_shopping,
    "transport" to R.string.cat_transport, "hotel" to R.string.cat_hotel, "everyday" to R.string.cat_everyday,
    "work" to R.string.cat_work, "problems" to R.string.cat_problems,
)

/** Practice tab: real-life scenarios by category, plus quick reviews. */
@Composable
fun ScenarioListScreen(vm: AppViewModel, onScenario: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val records = vm.scenarioRecords()
    val lists = androidx.compose.runtime.remember(a) {
        CATEGORY.mapValues { (cat, _) -> a.scenarios.values.filter { it.category == cat }.sortedBy { it.unlockLevel } }
    }
    LazyScreen(stringResource(R.string.practice_title), onBack = null) {
        item { Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            ChunkyButton(stringResource(R.string.home_daily_review), { vm.startDailyReview(startSession) }, Modifier.weight(1f), enabled = vm.dueCount() > 0, style = ButtonStyle.SECONDARY)
            ChunkyButton(stringResource(R.string.practice_mistakes), { vm.startMistakesReview(startSession) }, Modifier.weight(1f), enabled = vm.mistakes().isNotEmpty(), style = ButtonStyle.OUTLINE)
        } }
        item { Text(stringResource(R.string.level_conversations), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (a.scenarios.isEmpty()) item { Text(stringResource(R.string.practice_no_scenarios), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        CATEGORY.forEach { (cat, label) ->
            val list = lists.getValue(cat)
            if (list.isEmpty()) return@forEach
            item { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) }
            items(list, key = { it.id }) { sc ->
                val unlocked = vm.scenarioUnlocked(sc)
                val rec = records[sc.id]
                SectionCard(onClick = if (unlocked) ({ onScenario(sc.id) }) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sc.title, style = MaterialTheme.typography.titleMedium,
                                color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(if (unlocked) sc.description ?: "" else stringResource(R.string.scenario_unlocks_at, sc.unlockLevel),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Tag(sc.cefr)
                    }
                    if (rec != null) Text(stringResource(R.string.scenario_best, "★".repeat(rec.stars) + "☆".repeat(3 - rec.stars), rec.best), color = LocalAppColors.current.xp)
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
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) { Tag(sc.cefr); Tag(CATEGORY[sc.category]?.let { stringResource(it) } ?: sc.category) }
            SectionCard(stringResource(R.string.scenario_situation)) { Text(sc.context ?: sc.description ?: "") }
            SectionCard(stringResource(R.string.scenario_goals)) { sc.objectives.forEach { Text(stringResource(R.string.scenario_goal_item, it.text ?: it.id)) } }
            SectionCard(stringResource(R.string.scenario_useful_words)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    sc.vocab.mapNotNull { a.vocab[it] }.forEach { v -> AssistChip(onClick = { onVocab(v.id) }, label = { Text(stringResource(R.string.vocab_chip, v.text, v.gloss.firstOrNull() ?: "")) }) }
                }
            }
            SectionCard(stringResource(R.string.scenario_how_to_play)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    FilterChip(!aiMode, { aiMode = false }, label = { Text(stringResource(R.string.scenario_scripted)) })
                    FilterChip(aiMode, { aiMode = true }, label = { Text(stringResource(R.string.scenario_ai)) })
                }
                Text(stringResource(if (aiMode) R.string.scenario_ai_body else R.string.scenario_scripted_body),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ChunkyButton(stringResource(R.string.scenario_start), { vm.startScenario(id); started = true }, Modifier.fillMaxWidth())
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
        TextButton(onClick = { showTr = !showTr }) { Text(stringResource(if (showTr) R.string.scenario_hide_translation else R.string.scenario_translate)) }
    }) {
        Text(stringResource(R.string.scenario_goals_line, sc.objectives.joinToString("  ") { (if (it.id in met) "✅ " else "⬜ ") + (it.text ?: it.id) }),
            style = MaterialTheme.typography.bodySmall)
        if (aiMode) Tag(stringResource(R.string.scenario_ai_tag), app.xp.copy(alpha = 0.3f), MaterialTheme.colorScheme.onSurface)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(Space.s)) {
            if (!aiMode) items(s.lines) { line ->
                when (line) {
                    is ScenarioLine.Character -> Bubble(false, "${names[line.characterId]}", line.text, if (showTr) line.translation else null, onSpeak = { vm.speak(line.text) })
                    is ScenarioLine.Learner -> Bubble(true, null, line.text, when (line.quality) {
                        MatchQuality.EXACT -> null
                        MatchQuality.CLOSE -> stringResource(R.string.scenario_close, gradeNoteText(line.note, line.suggestion.orEmpty()).orEmpty())
                        MatchQuality.LOOSE -> stringResource(R.string.scenario_loose, line.suggestion.orEmpty())
                        MatchQuality.NONE -> stringResource(R.string.scenario_none)
                    })
                }
            } else {
                item { Bubble(false, names[sc.turns.getValue(sc.start).by], sc.turns.getValue(sc.start).say, if (showTr) sc.turns.getValue(sc.start).tr else null, onSpeak = { vm.speak(sc.turns.getValue(sc.start).say) }) }
                items(vm.aiScenarioLines) { l: ChatLine ->
                    val who = names[sc.characters.first().id].orEmpty()
                    Bubble(l.fromLearner, if (l.fromLearner) null else l.model?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.scenario_ai_speaker, who, it) } ?: who,
                        l.notice?.resolve() ?: l.text, null, error = l.error, onSpeak = if (!l.fromLearner && !l.error) ({ vm.speak(l.text) }) else null)
                }
            }
        }
        hint?.let { Text(stringResource(R.string.tip_line, it), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (finished) {
            val score = s.score()
            SectionCard(stringResource(R.string.scenario_complete), container = app.successContainer) {
                Text("★".repeat(score.stars) + "☆".repeat(3 - score.stars), style = MaterialTheme.typography.headlineSmall, color = app.xp)
                Text(stringResource(R.string.scenario_score, score.percent, score.objectivesMet, score.objectivesTotal, score.hintsUsed))
                sc.reviewNote?.let { Text(stringResource(R.string.tip_line, it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    ChunkyButton(stringResource(R.string.scenario_play_again), { vm.startScenario(id); hint = null }, Modifier.weight(1f), style = ButtonStyle.OUTLINE)
                    ChunkyButton(stringResource(R.string.action_done), onBack, Modifier.weight(1f))
                }
            }
        } else {
            if (!aiMode && (sc.cefr.startsWith("Pre") || sc.cefr.startsWith("A1"))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    s.suggestions().forEach { sug -> AssistChip(onClick = { input = sug }, label = { Text(sug) }) }
                }
            }
            Row(Modifier.imePadding().navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedTextField(input, { input = it.take(300) }, Modifier.weight(1f), singleLine = true, placeholder = { Text(stringResource(R.string.scenario_answer_in, vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (aiMode) vm.sendAiScenario(input) else vm.answerScenario(input); input = ""; hint = null
                    }))
                ChunkyButton(stringResource(R.string.action_send), { if (aiMode) vm.sendAiScenario(input) else vm.answerScenario(input); input = ""; hint = null },
                    enabled = input.isNotBlank() && !vm.aiBusy)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                if (!aiMode) TextButton(onClick = { hint = vm.scenarioHint() }) { Text(stringResource(if (s.shouldOfferHint) R.string.scenario_need_hint else R.string.scenario_hint)) }
                if (aiMode) TextButton(onClick = { vm.finishAiScenario(); onBack() }) { Text(stringResource(R.string.scenario_finish)) }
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
        onSpeak?.let { SpeakerButton(it, size = 40.dp, label = stringResource(R.string.action_play)) }
    }
}
