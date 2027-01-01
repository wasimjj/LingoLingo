package com.multilingo.app.ui.scenario

import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.arrives
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.travels
import com.multilingo.app.ui.components.velocityTilt
import com.multilingo.app.ui.components.TypingDots
import com.multilingo.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.ScenarioPack
import com.multilingo.app.data.records.ScenarioRecord
import com.multilingo.app.domain.MatchQuality
import com.multilingo.app.domain.ScenarioLine
import com.multilingo.app.domain.ScenarioScore
import com.multilingo.app.domain.goalsInOrder
import com.multilingo.app.domain.warmUp
import com.multilingo.app.i18n.plural
import com.multilingo.app.i18n.resolve
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ChatLine
import com.multilingo.app.ui.characters.AnimatedStickman
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Look
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.characters.Stickman
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.ScrollScreen
import com.multilingo.app.ui.home.openingMotion
import com.multilingo.app.ui.lesson.TapWords
import com.multilingo.app.ui.lesson.gradeNoteText
import com.multilingo.app.ui.soft.ChatInput
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.HearButton
import com.multilingo.app.ui.soft.KeepNewestInView
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftBubble
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftSegments
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** Scenario category codes from the content → interface labels (in display order). */
private val CATEGORY = linkedMapOf(
    "greetings" to R.string.cat_greetings, "cafe" to R.string.cat_cafe, "shopping" to R.string.cat_shopping,
    "transport" to R.string.cat_transport, "hotel" to R.string.cat_hotel, "everyday" to R.string.cat_everyday,
    "work" to R.string.cat_work, "problems" to R.string.cat_problems,
)

@Composable
private fun cramped() = largeText() || LocalConfiguration.current.screenHeightDp < 640

@Composable
private fun Face(look: Look, size: Int = 36) = LocalSoft.current.let { CharacterAvatar(look, size = size.dp, expression = Expression.HAPPY, ring = it.line, background = it.inset) }

/** Practice tab: real-life scenarios by category, plus quick reviews. */
@Composable
fun ScenarioListScreen(vm: AppViewModel, onScenario: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val records = vm.scenarioRecords()
    val lists = remember(a) { CATEGORY.mapValues { (cat, _) -> a.scenarios.values.filter { it.category == cat }.sortedBy { it.unlockLevel } } }
    LazyScreen(stringResource(R.string.practice_title), onBack = null) {
        item {
            val due = vm.dueCount()
            SoftCard {
                SoftHeading(stringResource(R.string.practice_review))
                Muted(if (due > 0) plural(R.plurals.practice_due, due, due) else stringResource(R.string.practice_none_due))
                SoftButton(stringResource(R.string.home_daily_review), { vm.startDailyReview(startSession) }, Modifier.fillMaxWidth(), enabled = due > 0)
                if (vm.mistakes().isNotEmpty()) QuietButton(stringResource(R.string.practice_mistakes), { vm.startMistakesReview(startSession) }, Modifier.fillMaxWidth())
            }
        }
        item { com.multilingo.app.ui.home.BonusCard(vm, startSession) }
        item { SoftHeading(stringResource(R.string.level_conversations)) }
        if (a.scenarios.isEmpty()) item { Muted(stringResource(R.string.practice_no_scenarios)) }
        CATEGORY.forEach { (cat, label) ->
            val list = lists.getValue(cat)
            if (list.isEmpty()) return@forEach
            item { Text(stringResource(label), style = SoftType.label, color = LocalSoft.current.muted) }
            items(list, key = { it.id }) { Talk(vm, it, records[it.id], onScenario) }
        }
    }
}

@Composable
private fun Talk(vm: AppViewModel, sc: ScenarioPack, best: ScenarioRecord?, onScenario: (String) -> Unit) {
    val c = LocalSoft.current
    val open = vm.scenarioUnlocked(sc)
    val person: @Composable () -> Unit = {
        Box(Modifier.travels("talk-${sc.id}").size(44.dp), contentAlignment = Alignment.Center) {
            val look = sc.characters.firstNotNullOfOrNull { vm.roles.castFor(sc.id, it.id) }?.let(Cast::byId)
            if (!open) Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(20.dp), tint = c.muted) else if (look != null) Face(look, 44)
        }
    }
    SoftCard(if (open) Modifier.velocityTilt(4f) else Modifier, padding = Spacing.m, gap = 0.dp, depth = if (open) 4.dp else 0.dp) {
        val sub = if (open) sc.description.orEmpty() else stringResource(R.string.scenario_unlocks_at, sc.unlockLevel)
        val tag: (@Composable () -> Unit)? = if (largeText()) null else ({ SoftTag(sc.cefr) })
        if (open) LinkRow(sc.title, sub, { onScenario(sc.id) }, person, end = tag)
        else SoftRow { person(); Column(Modifier.weight(1f)) { WholeWords(sc.title, SoftType.strong, color = c.muted); Muted(sub) }; tag?.invoke() }
        if (best != null) Stars(best.stars, stringResource(R.string.scenario_best_score, best.best))
    }
}

@Composable
private fun Stars(n: Int, text: String) {
    val c = LocalSoft.current
    val label = plural(R.plurals.a11y_stars, n, n, 3)
    SoftRow(Modifier.semantics(mergeDescendants = true) { contentDescription = label }, gap = 2.dp) {
        repeat(3) { i -> Icon(painterResource(R.drawable.ic_star), null, Modifier.size(18.dp), tint = if (i < n) c.warm else c.line) }
        if (text.isNotEmpty()) Muted(text, Modifier.padding(start = Spacing.s))
    }
}

@Composable
fun ScenarioScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val a = vm.active ?: return
    val sc = a.scenarios[id] ?: return
    LaunchedEffect(id) { if (vm.scenario?.scenario?.id != id) vm.startScenario(id) }
    var started by rememberSaveable(id) { mutableStateOf(false) }
    var aiMode by rememberSaveable(id) { mutableStateOf(false) }
    when {
        !vm.scenarioUnlocked(sc) -> ScreenScaffold(sc.title, onBack = onBack) { Text(stringResource(R.string.scenario_unlocks_at, sc.unlockLevel), style = SoftType.body) }
        vm.scenario?.scenario?.id != id -> {}
        !started -> Before(vm, sc, aiMode, { aiMode = it }, { vm.startScenario(id); started = true }, onBack, onVocab)
        else -> Dialogue(vm, sc, aiMode, onBack)
    }
}

/** Before a conversation: whom you meet, what you want to get done, the words that help. */
@Composable
private fun Before(vm: AppViewModel, sc: ScenarioPack, ai: Boolean, onMode: (Boolean) -> Unit, onStart: () -> Unit, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val c = LocalSoft.current
    val a = vm.active ?: return
    ScrollScreen(sc.title, onBack, bottom = { SoftButton(stringResource(R.string.scenario_start), onStart, Modifier.fillMaxWidth()) }) {
        SoftCard {
            SoftRow {
                sc.characters.firstNotNullOfOrNull { vm.roles.castFor(sc.id, it.id) }?.let(Cast::byId)?.let { Box(Modifier.arrives("talk-${sc.id}").velocityTilt(14f)) { Figure(it) } }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    SoftHeading(stringResource(R.string.scenario_situation))
                    Text(sc.context ?: sc.description.orEmpty(), style = SoftType.body, color = c.text)
                    Muted(sc.cefr + (CATEGORY[sc.category]?.let { " · " + stringResource(it) } ?: ""))
                }
            }
        }
        if (!sc.story) SoftCard(gap = Spacing.s) {
            SoftHeading(stringResource(R.string.scenario_goals))
            sc.goalsInOrder().forEachIndexed { i, g -> SoftRow(gap = Spacing.s) {
                Text("${i + 1}", style = SoftType.label, color = c.accent); Text(g.text ?: g.id, Modifier.weight(1f), style = SoftType.body, color = c.text)
            } }
        }
        SoftCard(gap = Spacing.s) {
            SoftHeading(stringResource(R.string.scenario_how_to_play))
            if (vm.account.ownServer && !sc.story) SoftSegments(listOf(stringResource(R.string.scenario_scripted), stringResource(R.string.scenario_ai)), if (ai) 1 else 0, { onMode(it == 1) })
            Muted(stringResource(if (ai) R.string.scenario_ai_body else R.string.scenario_scripted_body))
        }
        if (!sc.story) WarmUp(vm, sc)
        val words = sc.vocab.mapNotNull { a.vocab[it] }
        if (words.isNotEmpty()) {
            SoftHeading(stringResource(R.string.scenario_useful_words))
            SoftCard(gap = 0.dp, padding = Spacing.m) {
                words.forEachIndexed { i, v ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    LinkRow(v.text, v.gloss.firstOrNull(), { onVocab(v.id) }, end = { HearButton(stringResource(R.string.a11y_hear, v.text), { vm.speak(v.text) }) })
                }
            }
        }
    }
}

/** Optional: hear the conversation's lines slowly before playing it, and say your answers aloud. Closed until asked for. */
@Composable
private fun WarmUp(vm: AppViewModel, sc: ScenarioPack) {
    val c = LocalSoft.current
    var open by rememberSaveable(sc.id) { mutableStateOf(false) }
    val lines = remember(sc) { sc.warmUp() }
    if (lines.isEmpty()) return
    SoftCard(gap = Spacing.s) {
        SoftHeading(stringResource(R.string.scenario_warmup))
        Muted(stringResource(R.string.scenario_warmup_body))
        if (!open) QuietButton(stringResource(R.string.scenario_warmup_open), { open = true }, Modifier.fillMaxWidth())
        else lines.forEach { l ->
            val who = l.by?.let { id -> sc.characters.firstOrNull { it.id == id }?.name ?: id } ?: stringResource(R.string.scenario_warmup_you)
            SoftRow(gap = Spacing.s) {
                Column(Modifier.weight(1f)) {
                    Text(who, style = SoftType.label, color = if (l.by == null) c.accent else c.muted)
                    Text(l.text, style = SoftType.strong, color = c.text)
                    l.translation?.let { Muted(it) }
                }
                // Slowly, in the voice of whoever says it; the learner's own lines in the lesson narrator's voice.
                HearButton(stringResource(R.string.a11y_hear, l.text), {
                    if (l.by != null) vm.say(vm.roles.castFor(sc.id, l.by), l.text, slow = true) else vm.speak(l.text)
                })
            }
        }
    }
}

/**
 * The person you meet. Waves hello when the page opens, cheers for a moment once the conversation is [finished], wonders with a
 * hand at the chin while [puzzled] (the hint is offered), and otherwise rests. Only the face changes with reduced motion.
 */
@Composable
private fun Figure(look: Look, finished: Boolean = false, puzzled: Boolean = false, greet: Boolean = openingMotion()) = Box(Modifier.size(72.dp, 104.dp).clip(RoundedCornerShape(SoftShape.control)).background(LocalSoft.current.inset), contentAlignment = Alignment.BottomCenter) {
    val reduce = LocalReduceMotion.current
    var cheer by remember { mutableStateOf(false) }
    LaunchedEffect(finished) { if (finished && !reduce) { cheer = true; delay(2800); cheer = false } }
    val m = 62f // room for raised arms
    when {
        cheer -> AnimatedStickman(look, Motion.CHEER, Modifier.size(72.dp, 100.dp), Expression.HAPPY, widthUnits = m)
        puzzled && !reduce -> AnimatedStickman(look, Motion.THINK, Modifier.size(72.dp, 100.dp), Expression.THINKING, widthUnits = m)
        puzzled -> Stickman(look, Modifier.size(72.dp, 100.dp), Expression.THINKING, widthUnits = m)
        greet -> AnimatedStickman(look, Motion.WAVE, Modifier.size(72.dp, 100.dp), Expression.HAPPY, widthUnits = m)
        else -> Stickman(look, Modifier.size(72.dp, 100.dp), Expression.HAPPY, widthUnits = m)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dialogue(vm: AppViewModel, sc: ScenarioPack, ai: Boolean, onBack: () -> Unit) {
    val a = vm.active ?: return
    val s = vm.scenario ?: return
    val c = LocalSoft.current
    // The session changes in place, so everything shown is copied from it after every answer.
    val tick = vm.scenarioTick
    val lines = remember(s, tick) { s.lines.toList() }
    val reached = remember(s, tick) { s.objectivesMet.toSet() }
    var input by rememberSaveable(sc.id) { mutableStateOf("") }
    var showTr by rememberSaveable { mutableStateOf(true) }
    var hint by rememberSaveable(sc.id) { mutableStateOf<String?>(null) }
    val castOf: (String) -> Look? = { vm.roles.castFor(sc.id, it)?.let(Cast::byId) }
    val names = sc.characters.associate { it.id to (it.name ?: it.id) }
    val goals = sc.objectives.associate { it.id to it.text }
    val met = if (ai) vm.aiScenarioMet else reached
    val finished = !ai && s.isFinished
    val puzzled = remember(s, tick) { !ai && s.shouldOfferHint } // two replies in a row not understood: the person wonders
    val small = cramped() // the dialogue needs the room: the scene scrolls with it
    val state = rememberLazyListState()
    val rows = (if (ai) vm.aiScenarioLines.size + 1 + (if (vm.aiBusy) 1 else 0) else lines.size) + (if (small) 1 else 0) + (if (finished) 1 else 0)
    LaunchedEffect(rows) { if (rows > 0) state.animateScrollToItem(rows - 1) }
    KeepNewestInView(state)
    LaunchedEffect(s, lines.size) {
        if (!ai && vm.profile.settings.autoPlayAudio) (lines.lastOrNull() as? ScenarioLine.Character)?.let { vm.speakLine(sc.id, it.characterId, it.text) }
    }
    // Felt once per reply, like a lesson's answers; not again after turning the phone.
    val haptics = rememberHaptics()
    var felt by rememberSaveable(sc.id) { mutableStateOf(lines.size) }
    LaunchedEffect(s, lines.size) {
        val said = lines.drop(felt).filterIsInstance<ScenarioLine.Learner>().lastOrNull()
        felt = lines.size
        if (said != null) haptics.play(if (finished) Buzz.MILESTONE else if (said.quality == MatchQuality.NONE) Buzz.WRONG else Buzz.RIGHT)
    }
    val send = { if (ai) vm.sendAiScenario(input) else vm.answerScenario(input); input = ""; hint = null }

    ScreenScaffold(sc.title, onBack = onBack, scroll = false, actions = {
        QuietButton(stringResource(if (showTr) R.string.scenario_hide_translation else R.string.scenario_translate), { showTr = !showTr })
    }) {
        if (!small) Scene(vm, sc, met, finished, ai, puzzled, typing = WindowInsets.isImeVisible)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (small) item { Scene(vm, sc, met, finished, ai, puzzled) }
            if (!ai) items(lines) { line ->
                when (line) {
                    is ScenarioLine.Character -> Said(castOf(line.characterId), names[line.characterId], line.text, if (showTr) line.translation else null, vm) { vm.speakLine(sc.id, line.characterId, line.text) }
                    is ScenarioLine.Learner -> Mine(line.text, when (line.quality) {
                        // Isolated: French inside an Urdu, Arabic or Persian sentence keeps its own direction, "!" included.
                        MatchQuality.EXACT -> null
                        MatchQuality.CLOSE -> gradeNoteText(line.note, "\u2068${line.suggestion.orEmpty()}\u2069")
                        MatchQuality.LOOSE -> stringResource(R.string.scenario_loose, "\u2068${line.suggestion.orEmpty()}\u2069")
                        MatchQuality.NONE -> stringResource(R.string.scenario_none)
                    }, line.quality != MatchQuality.NONE, line.goal?.let(goals::get))
                }
            } else {
                val first = sc.turns.getValue(sc.start)
                item { Said(castOf(first.by), names[first.by], first.say, if (showTr) first.tr else null, vm) { vm.speakTutor(first.say) } }
                items(vm.aiScenarioLines) { l: ChatLine -> AiLine(vm, l, names[sc.characters.first().id].orEmpty(), castOf(sc.characters.first().id)) }
                if (vm.aiBusy) item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        TypingDots(LocalSoft.current.muted)
                        Muted(stringResource(R.string.ai_writing), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            }
            if (finished) item { Finished(vm, s.score(), s.toPractise, sc.reviewNote, sc.story) }
        }
        Column(Modifier.imePadding().padding(bottom = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (finished) {
                // Small and above, so the thumb rests on the main button.
                QuietButton(stringResource(R.string.scenario_play_again), { vm.startScenario(sc.id); hint = null }, Modifier.align(Alignment.CenterHorizontally))
                SoftButton(stringResource(R.string.action_done), onBack, Modifier.fillMaxWidth())
            } else {
                (hint ?: if (!ai && s.shouldOfferHint) stringResource(R.string.scenario_offer_hint) else null)?.let { GuideNote(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, stringResource(R.string.scenario_hint)) { Buddy(Modifier.size(40.dp), BuddyMood.CURIOUS) } }
                if (!ai) FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    if (sc.cefr.startsWith("Pre") || sc.cefr.startsWith("A1")) s.suggestions().forEach { sug -> AssistChip(onClick = { input = sug }, label = { Text(sug, style = SoftType.small, color = c.text) }) }
                    QuietButton(stringResource(R.string.scenario_hint), { hint = vm.scenarioHint() })
                }
                SpokenAnswer(vm, { input = it.take(300) }, enabled = !vm.aiBusy) { mic, listening ->
                    ChatInput(input, { input = it }, listening ?: stringResource(R.string.scenario_answer_in, vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target), a.target, 300,
                        !vm.aiBusy && listening == null, send, writable = listening == null, mic = mic)
                }
                if (ai) QuietButton(stringResource(R.string.scenario_finish), { vm.finishAiScenario(); onBack() }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** Who you are talking to (the scenario's name; its cast member only lends the picture) and how far you are. While [typing], only the goal: the messages need the room. */
@Composable
private fun Scene(vm: AppViewModel, sc: ScenarioPack, met: Set<String>, finished: Boolean, ai: Boolean, puzzled: Boolean, typing: Boolean = false) {
    val c = LocalSoft.current
    val greet = openingMotion() // kept here: the figure leaves while typing and must not wave again each time it returns
    SoftCard(padding = Spacing.m) {
        SoftRow {
            val person = sc.characters.first()
            if (!typing) vm.roles.castFor(sc.id, person.id)?.let(Cast::byId)?.let { if (LocalConfiguration.current.screenHeightDp < 720 || largeText()) Face(it, 48) else Figure(it, finished, puzzled, greet) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (!typing) Text(person.name ?: person.id, style = SoftType.strong, color = c.text)
                SoftProgress(if (sc.objectives.isEmpty()) 0f else met.size.toFloat() / sc.objectives.size, height = 8.dp, color = c.done)
                if (!typing) Muted(stringResource(R.string.conversation_goals, met.size, sc.objectives.size))
                if (!finished && !sc.story) remember(sc) { sc.goalsInOrder() }.firstOrNull { it.id !in met }?.text?.let { Text(stringResource(R.string.conversation_now, it), style = SoftType.label, color = c.accent) }
            }
        }
        if (ai) SoftTag(stringResource(R.string.scenario_ai_tag), Tone.WARM)
    }
}

@Composable
private fun Said(look: Look?, who: String?, text: String, translation: String?, tap: AppViewModel? = null, onHear: () -> Unit) = SoftBubble(false, portrait = look?.let { { Face(it) } }) {
    val c = LocalSoft.current
    who?.let { Text(it, style = SoftType.label, color = c.muted) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Column(Modifier.weight(1f, fill = false)) {
            // Scripted lines are French; AI replies may mix in English, so they stay plain text.
            if (tap != null) TapWords(tap, text, SoftType.body, fit = false) else Text(text, style = SoftType.body, color = c.text)
            translation?.let { Muted(it) }
        }
        HearButton(stringResource(R.string.a11y_hear, text), onHear)
    }
}

@Composable
private fun Mine(text: String, note: String?, understood: Boolean, goal: String?) = SoftBubble(true) {
    val c = LocalSoft.current
    Text(text, style = SoftType.body, color = c.onAccentSoft)
    note?.let { Text(it, style = SoftType.small, color = if (understood) c.onAccentSoft else c.danger) }
    goal?.let { g -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = c.done)
        Text(g, Modifier.weight(1f, fill = false), style = SoftType.label, color = c.done)
    } }
}

@Composable
private fun AiLine(vm: AppViewModel, l: ChatLine, who: String, look: Look?) {
    val text = l.notice?.resolve() ?: l.text
    when {
        l.fromLearner -> Mine(text, null, true, null)
        l.error -> Trouble(text)
        else -> Said(look, l.model?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.scenario_ai_speaker, who, it) } ?: who, text, null) { vm.speakTutor(l.text) }
    }
}

/** Something that did not work, with a word and a colour. */
@Composable
internal fun Trouble(text: String) = Text(text, Modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.card)).background(LocalAppColors.current.dangerContainer).padding(Spacing.m)
    .semantics { liveRegion = LiveRegionMode.Polite }, style = SoftType.small, color = LocalSoft.current.danger)

@Composable
private fun Finished(vm: AppViewModel, score: ScenarioScore, practise: List<String>, note: String?, story: Boolean) {
    val c = LocalSoft.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.card)).background(c.doneSoft).padding(Spacing.l).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(R.string.scenario_complete), style = SoftType.heading, color = c.onDoneSoft)
        Stars(score.stars, "")
        Text(stringResource(R.string.scenario_score, score.percent, score.objectivesMet, score.objectivesTotal, score.hintsUsed), style = SoftType.body, color = c.onDoneSoft)
        if (score.turns > 0) Text(stringResource(R.string.scenario_first_try, score.firstTryTurns, score.turns), style = SoftType.body, color = c.onDoneSoft)
        if (practise.isNotEmpty()) {
            Text(stringResource(R.string.scenario_to_practise), style = SoftType.strong, color = c.onDoneSoft)
            practise.forEach { p -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(p, Modifier.weight(1f), style = SoftType.body, color = c.onDoneSoft)
                HearButton(stringResource(R.string.a11y_hear, p), { vm.speak(p) })
            } }
        }
        // What to do next, from how it went. A story ends on its own last words.
        if (!story) Text(stringResource(when {
            practise.isNotEmpty() -> R.string.scenario_next_practise
            score.hintsUsed > 0 -> R.string.scenario_next_no_hints
            else -> R.string.scenario_next_well_done
        }), style = SoftType.small, color = c.onDoneSoft)
        note?.let { Text(it, style = if (story) SoftType.body else SoftType.small, color = c.onDoneSoft) }
    }
}
