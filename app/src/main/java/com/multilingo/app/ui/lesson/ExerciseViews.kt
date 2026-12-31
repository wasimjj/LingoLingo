package com.multilingo.app.ui.lesson

import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.popIn
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.multilingo.app.audio.SpeechInput
import com.multilingo.app.audio.SpeechProblem
import com.multilingo.app.audio.SpeechSupport
import com.multilingo.app.data.ItemRef
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Joints
import com.multilingo.app.ui.soft.FitWords
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.sunk
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Renders one exercise. Local input state is keyed by [turn], so a repeated exercise starts fresh.
 * [onAnswerChange] enables the Check button; [onSubmitNow] is for exercises that grade themselves (match pairs).
 */
@Composable
fun ExerciseContent(
    vm: AppViewModel,
    exercise: Exercise,
    turn: Int,
    grade: Grade?,
    onAnswerChange: (UserAnswer?) -> Unit,
    onSubmitNow: (UserAnswer) -> Unit,
) {
    val autoplay = vm.profile.settings.autoPlayAudio
    when (exercise) {
        is Exercise.PictureSelect -> PictureSelectView(vm, exercise, turn, grade, onAnswerChange)
        is Exercise.SelectTranslation -> {
            if (exercise.fromTarget) LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.prompt) }
            PromptCard(vm, exercise.prompt, speakable = exercise.fromTarget)
            ChoiceList(exercise.options, exercise.correctIndex, turn, grade, onAnswerChange, lang = if (exercise.fromTarget) null else vm.active?.target)
        }
        is Exercise.MatchPairs -> MatchView(vm, exercise, turn, grade, onSubmitNow)
        is Exercise.Crossword -> CrosswordView(vm, exercise, turn, grade, onAnswerChange)
        is Exercise.Speak -> SpeakView(vm, exercise, turn, grade, onAnswerChange, onSubmitNow)
        is Exercise.WordBank -> {
            if (exercise.targetPrompt) LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.prompt) }
            PromptCard(vm, exercise.prompt, speakable = exercise.targetPrompt)
            TileBuilder(exercise.bank, turn, grade, onAnswerChange, speakTiles = if (exercise.buildTarget) { t -> vm.speak(t) } else null,
                vm = if (exercise.buildTarget) vm else null, rtl = vm.isRtl(if (exercise.buildTarget) vm.active?.target else vm.active?.explain))
        }
        is Exercise.ListenTap -> {
            LaunchedEffect(turn) { if (vm.canSay(exercise.audioText)) { delay(250); vm.speak(exercise.audioText) } }
            ListenPrompt(vm, exercise.audioText, revealed = grade != null)
            TileBuilder(exercise.bank, turn, grade, onAnswerChange, speakTiles = null, vm = vm, rtl = vm.isRtl(vm.active?.target))
        }
        is Exercise.TypeAnswer -> {
            LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.prompt) }
            PromptCard(vm, exercise.prompt, speakable = true)
            var text by rememberSaveable(turn) { mutableStateOf("") }
            val hint = stringResource(R.string.ex_type_hint)
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onAnswerChange(if (it.isBlank()) null else UserAnswer.Text(it))
                },
                enabled = grade == null,
                placeholder = { Text(hint, style = SoftType.body, color = LocalSoft.current.muted) },
                modifier = Modifier.semantics { contentDescription = hint }.fillMaxWidth().heightIn(min = 120.dp).sunk(),
                shape = RoundedCornerShape(SoftShape.control),
                textStyle = SoftType.body,
                colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Color.Transparent, disabledBorderColor = Color.Transparent, focusedBorderColor = LocalSoft.current.accent,
                    disabledTextColor = LocalSoft.current.text),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank() && grade == null) onSubmitNow(UserAnswer.Text(text)) }),
            )
        }
        is Exercise.FillBlank -> {
            SoftCard(gap = Spacing.s) {
                val blank = when {
                    grade != null -> exercise.options[exercise.correctIndex]
                    else -> "_____"
                }
                val blankA11y = stringResource(R.string.a11y_blank_sentence, exercise.before, exercise.after)
                TapWords(vm,
                    // An elided word ("n'") stays joined to the blank: "Il n'_____ pas".
                    (exercise.before + (if (exercise.before.endsWith("'") || exercise.before.endsWith("’")) "" else " ") + blank + " " + exercise.after).trim()
                        .replace(" .", ".").replace(" ,", ","),
                    SoftType.title, on = Modifier.semantics { contentDescription = blankA11y },
                )
                Muted(exercise.hint)
                // The sound gives the word away, so it comes with the answer.
                if (grade != null) Sound(vm, exercise.fullSentence)
            }
            ChoiceList(exercise.options, exercise.correctIndex, turn, grade, onAnswerChange, lang = vm.active?.target)
            LaunchedEffect(grade) { if (grade != null && autoplay) vm.speak(exercise.fullSentence) }
        }
        is Exercise.TrueFalse -> {
            LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.statement) }
            SoftCard(gap = Spacing.s) {
                TapWords(vm, exercise.statement, SoftType.title)
                Sound(vm, exercise.statement)
                // The meaning would give the answer away, so it comes with it.
                if (grade != null) exercise.tr?.let { Muted(it) }
            }
            ChoiceList(listOf(stringResource(R.string.ex_true), stringResource(R.string.ex_false)), exercise.correctIndex, turn, grade, onAnswerChange)
        }
    }
}

/** What is asked, with its sound: who says it, again, and slower. Nothing here moves when an answer is given. */
@Composable
private fun PromptCard(vm: AppViewModel, text: String, speakable: Boolean) {
    // A short word shares one row with its sound, so the card is only as big as what is in it.
    if (speakable && text.length <= SHORT_PROMPT && vm.canSay(text) && !largeText()) SoftCard {
        SoftRow(gap = Spacing.s) {
            SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_hear, text), { vm.speak(text) })
            TapWords(vm, text, SoftType.title, Modifier.weight(1f))
            QuietButton(stringResource(R.string.vocab_slower), { vm.speak(text, slow = true) })
            Narrator(vm, text)
        }
    } else SoftCard(gap = Spacing.s) {
        if (speakable) TapWords(vm, text, SoftType.title) else WholeWords(text, SoftType.title)
        if (speakable) Sound(vm, text)
    }
}

/** Letters of a prompt that fits between its two sound buttons. */
private const val SHORT_PROMPT = 10

@Composable
private fun Sound(vm: AppViewModel, text: String) {
    val can = vm.canSay(text)
    if (!can) Text(stringResource(R.string.ex_no_audio), style = SoftType.small, color = LocalSoft.current.danger)
    else SoftRow(gap = Spacing.s) {
        SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_hear, text), { vm.speak(text) })
        QuietButton(stringResource(R.string.vocab_slower), { vm.speak(text, slow = true) })
        Spacer(Modifier.weight(1f))
        Narrator(vm, text)
    }
}

/** The character whose voice this is, so a change of voice between words is never a riddle. */
@Composable
internal fun Narrator(vm: AppViewModel, text: String, size: Dp = 32.dp) {
    val c = LocalSoft.current
    @Suppress("UNUSED_VARIABLE") val tick = vm.sessionTick // reacts to the answer just checked
    // The speaker reacts to the answer: a little hop when it is right (dip, jump, springy landing), a kind head tilt and an
    // encouraging face when it is not. Never a sad face. Blinks now and then. Still, apart from the face, with reduced motion.
    val right = vm.session?.lastGrade?.correct
    val reduce = LocalReduceMotion.current
    val hop = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    var blink by remember { mutableStateOf(false) }
    LaunchedEffect(right, reduce) {
        if (reduce) { hop.snapTo(0f); tilt.snapTo(0f); return@LaunchedEffect }
        when (right) {
            true -> { tilt.animateTo(0f, tween(Motion.QUICK)); hop.animateTo(-1f, tween(90)); hop.animateTo(4f, tween(150, easing = Motion.Enter)); hop.animateTo(0f, spring(.4f, Spring.StiffnessMedium)) }
            false -> tilt.animateTo(6f, spring(.55f, Spring.StiffnessLow))
            null -> tilt.animateTo(0f, tween(Motion.STANDARD))
        }
    }
    LaunchedEffect(reduce) { while (!reduce) { delay(2200L + Random.nextLong(2600)); blink = true; delay(130); blink = false } }
    vm.voices.narrator(text)?.let(Cast::byId)?.let {
        CharacterAvatar(it, Modifier.popIn(), size = size, expression = if (right == false) Expression.ENCOURAGING else Expression.HAPPY,
            ring = c.line, background = c.inset, joints = { Joints(bob = hop.value, neck = tilt.value) }, blink = { blink })
    }
}

@Composable
private fun ListenPrompt(vm: AppViewModel, text: String, revealed: Boolean) {
    val c = LocalSoft.current
    SoftCard(gap = Spacing.s) {
        if (!vm.canSay(text)) Text(stringResource(R.string.ex_no_audio), style = SoftType.body, color = c.danger)
        else SoftRow {
            SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_play_sentence), { vm.speak(text) }, size = 56.dp, filled = true)
            QuietButton(stringResource(R.string.vocab_slower), { vm.speak(text, slow = true) }, Modifier.weight(1f))
            Narrator(vm, text, 40.dp)
        }
        // Takes no place before the answer: the tiles need it. They are done with when the text appears.
        if (revealed) TapWords(vm, text, SoftType.title)
    }
}

@Composable
private fun ChoiceList(options: List<String>, correctIndex: Int, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit,
                       /** The options' language when they are in the learning language, so TalkBack reads them in its voice. */
                       lang: String? = null) {
    val c = LocalSoft.current
    var selected by rememberSaveable(turn) { mutableIntStateOf(-1) }
    // A card's padding, its number, its mark and the gaps between them.
    FitWords(options, SoftType.body, 76.dp + 16.dp * LocalDensity.current.fontScale) { fit, _ -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        options.forEachIndexed { i, opt ->
            val state = optionState(i, selected, correctIndex, grade)
            val ink = when (state) { OptionState.SELECTED -> c.onAccentSoft; OptionState.CORRECT -> c.onDoneSoft; OptionState.WRONG -> c.danger; OptionState.DISABLED -> c.muted; OptionState.IDLE -> c.text }
            OptionCard(
                state = state,
                onClick = { if (grade == null) { selected = i; onAnswerChange(UserAnswer.Choice(i)) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics { this.selected = selected == i },
            ) {
                SoftRow {
                    Text("${i + 1}", style = SoftType.label, color = if (state == OptionState.IDLE) c.muted else ink)
                    Text(lang?.let { AnnotatedString(opt, SpanStyle(localeList = LocaleList(it))) } ?: AnnotatedString(opt), Modifier.weight(1f), style = fit, color = ink)
                    OptionMark(state)
                }
            }
        }
    } }
}

/** Colour is never the only sign. The place is kept when there is no mark, so a text never wraps differently after a tap. */
@Composable
private fun OptionMark(state: OptionState) {
    val c = LocalSoft.current
    Box(Modifier.size(20.dp)) {
        when (state) {
            OptionState.SELECTED -> Icon(painterResource(R.drawable.ic_check), stringResource(R.string.a11y_selected), tint = c.onAccentSoft)
            OptionState.CORRECT -> Icon(painterResource(R.drawable.ic_check), stringResource(R.string.a11y_right), tint = c.onDoneSoft)
            OptionState.WRONG -> Icon(Icons.Filled.Close, stringResource(R.string.a11y_wrong), tint = c.danger)
            else -> {}
        }
    }
}

private fun optionState(i: Int, selected: Int, correctIndex: Int, grade: Grade?): OptionState = when {
    grade == null -> if (i == selected) OptionState.SELECTED else OptionState.IDLE
    i == correctIndex -> OptionState.CORRECT
    i == selected -> OptionState.WRONG
    else -> OptionState.DISABLED
}

@Composable
private fun PictureSelectView(vm: AppViewModel, ex: Exercise.PictureSelect, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit) {
    var selected by rememberSaveable(turn) { mutableIntStateOf(-1) }
    // All cards are equally high and wide, and their pictures stand on one line, however long the words are.
    FitWords(ex.options.map { it.target }, SoftType.strong, 16.dp, columns = 2) { fit, height ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { ex.options.withIndex().chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          row.forEach { (i, opt) ->
            OptionCard(
                state = optionState(i, selected, ex.correctIndex, grade),
                onClick = {
                    if (grade == null) {
                        selected = i
                        onAnswerChange(UserAnswer.Choice(i))
                        vm.speak(opt.target)
                    }
                },
                modifier = Modifier.weight(1f).semantics { this.selected = selected == i },
                contentPadding = PaddingValues(vertical = 20.dp, horizontal = 8.dp),
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(opt.emoji, style = MaterialTheme.typography.displayMedium, modifier = Modifier.clearAndSetSemantics {})
                    Box(Modifier.height(height), contentAlignment = Alignment.Center) { Text(opt.target, style = fit, textAlign = TextAlign.Center) }
                }
            }
        }
          if (row.size == 1) Spacer(Modifier.weight(1f)) // a last card on its own keeps the column's width
        } } }
    }
}

/** Tile sentence builder for word bank and listening exercises. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileBuilder(
    bank: List<String>,
    turn: Int,
    grade: Grade?,
    onAnswerChange: (UserAnswer?) -> Unit,
    speakTiles: ((String) -> Unit)?,
    /** Set when the tiles are in the learning language: a long press shows a tile's meaning. */
    vm: AppViewModel? = null,
    /** The tiles' language is written right to left. The sentence follows its language, not the interface. */
    rtl: Boolean = false,
) {
    // Indices into the bank, in the chosen order.
    val chosen = rememberSaveable(turn, saver = listSaver<SnapshotStateList<Int>, Int>(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<Int>()
    }
    fun publish() = onAnswerChange(if (chosen.isEmpty()) null else UserAnswer.Tokens(chosen.map { bank[it] }))
    val answerA11y = stringResource(R.string.a11y_your_answer, chosen.joinToString(" ") { bank[it] })

    if (vm != null && !vm.holdTipSeen && grade == null) HoldTip(vm)
    val hold = stringResource(R.string.a11y_word_meaning)
    // A long sentence: narrower tiles, so that every tile is in sight without scrolling.
    val many = bank.size > 10
    val gap = if (many) 6.dp else 8.dp
    val side = if (many) 10.dp else 14.dp
    WordsInDirection(rtl) { FitWords(bank, SoftType.strong, 50.dp) { fit, _ -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 124.dp).sunk().padding(10.dp)
                .semantics { contentDescription = answerA11y },
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            chosen.toList().forEach { idx ->
                Tile(bank[idx], fit, side, enabled = grade == null, label = stringResource(R.string.a11y_remove_word, bank[idx]), onHold = vm?.let { v -> { v.showWord(bank[idx]) } }, holdLabel = hold) {
                    chosen.remove(idx); publish()
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            bank.forEachIndexed { i, word ->
                val used = i in chosen
                Tile(word, fit, side, enabled = grade == null && !used, ghost = used, label = stringResource(R.string.a11y_add_word, word), onHold = vm?.let { v -> { v.showWord(word) } }, holdLabel = hold) {
                    chosen.add(i); publish()
                    speakTiles?.invoke(word)
                }
            }
        }
    } } }
}

/** Lays out a row of words in their language's direction (French left to right even in an Urdu interface). */
@Composable
internal fun WordsInDirection(rtl: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, content = content)

internal fun AppViewModel.isRtl(lang: String?): Boolean = lang?.let { registry[it]?.rtl } ?: false

/** Shown once, the first time French tiles appear: a tap picks a tile, a long press explains it. */
@Composable
private fun HoldTip(vm: AppViewModel) {
    val c = LocalSoft.current
    SoftCard(color = c.accentSoft, padding = Spacing.l, gap = Spacing.s) {
        SoftRow(gap = Spacing.m) {
            Text("👆", Modifier.clearAndSetSemantics {}, style = SoftType.title)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tip_hold_title), style = SoftType.strong, color = c.onAccentSoft)
                Text(stringResource(R.string.tip_hold_body), style = SoftType.small, color = c.onAccentSoft)
            }
        }
        QuietButton(stringResource(R.string.action_got_it), { vm.dismissHoldTip() })
    }
}

@Composable
private fun Tile(text: String, style: TextStyle, side: Dp, enabled: Boolean, ghost: Boolean = false, label: String, onHold: (() -> Unit)? = null, holdLabel: String? = null, onClick: () -> Unit) {
    OptionCard(
        state = if (ghost) OptionState.DISABLED else OptionState.IDLE,
        onClick = { if (enabled) onClick() },
        onLongClick = onHold,
        onLongClickLabel = holdLabel,
        role = Role.Button,
        contentPadding = PaddingValues(horizontal = side, vertical = 10.dp),
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        Text(
            text,
            style = style,
            color = if (ghost) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun MatchView(vm: AppViewModel, ex: Exercise.MatchPairs, turn: Int, grade: Grade?, onSubmitNow: (UserAnswer) -> Unit) {
    var leftSel by rememberSaveable(turn) { mutableIntStateOf(-1) }
    var rightSel by rememberSaveable(turn) { mutableIntStateOf(-1) }
    val matched = remember(turn) { mutableStateListOf<Int>() }
    val mismatched = remember(turn) { mutableStateListOf<ItemRef>() }
    val haptics = rememberHaptics()
    var wrongFlash by remember(turn) { mutableStateOf<Pair<Int, Int>?>(null) }

    fun tryMatch() {
        if (leftSel < 0 || rightSel < 0) return
        if (leftSel == rightSel) {
            matched += leftSel
            if (matched.size == ex.pairs.size) onSubmitNow(UserAnswer.MatchResult(mismatched.toSet()))
        } else {
            val ref = ex.refs[leftSel]
            if (ref !in mismatched) mismatched += ref
            wrongFlash = leftSel to rightSel
            haptics.play(Buzz.WRONG)
        }
        leftSel = -1; rightSel = -1
    }
    LaunchedEffect(wrongFlash) { if (wrongFlash != null) { delay(600); wrongFlash = null } }

    // Row by row, so both sides stay level when a text needs two lines.
    FitWords(ex.pairs.flatMap { listOf(it.first, it.second) }, SoftType.strong, 32.dp, columns = 2) { fit, _ -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ex.leftOrder.indices.forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val i = ex.leftOrder[row]
                val state = when {
                    i in matched -> OptionState.DISABLED
                    wrongFlash?.first == i -> OptionState.WRONG
                    leftSel == i -> OptionState.SELECTED
                    else -> OptionState.IDLE
                }
                OptionCard(state, onClick = {
                    if (grade == null && i !in matched) { leftSel = i; vm.speak(ex.pairs[i].first); tryMatch() }
                }, modifier = Modifier.weight(1f).fillMaxHeight().semantics { selected = leftSel == i }) {
                    Text(ex.pairs[i].first, style = fit, textAlign = TextAlign.Center)
                }
                val j = ex.rightOrder[row]
                val right = when {
                    j in matched -> OptionState.DISABLED
                    wrongFlash?.second == j -> OptionState.WRONG
                    rightSel == j -> OptionState.SELECTED
                    else -> OptionState.IDLE
                }
                OptionCard(right, onClick = {
                    if (grade == null && j !in matched) { rightSel = j; tryMatch() }
                }, modifier = Modifier.weight(1f).fillMaxHeight().semantics { selected = rightSel == j }) {
                    Text(ex.pairs[j].second, style = fit, textAlign = TextAlign.Center)
                }
            }
        }
    } }
}


/**
 * Speaking: the learner hears the sentence, then says it. On Android 13+ the app records the microphone itself and the
 * phone's offline recognizer turns it into text (nothing is uploaded), so the learner can also hear their attempt.
 * Elsewhere the phone's own speech dialog is used. A microphone or recognizer problem is never an answer: it says what
 * happened and offers another try; "Can't speak now" skips without a mistake.
 */
@Composable
private fun SpeakView(vm: AppViewModel, exercise: Exercise.Speak, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit, onSubmitNow: (UserAnswer) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val locale = vm.activeLocale
    val language = vm.active?.let { a -> vm.registry[a.target]?.displayName(vm.profile.languages.ui) } ?: locale
    val input = remember(turn) { SpeechInput(context) }
    val self = remember(turn) { com.multilingo.app.audio.SelfRecorder(context) }
    var selfStep by remember(turn) { mutableIntStateOf(0) } // 0 idle, 1 recording, 2 playing it back
    var selfFailed by remember(turn) { mutableStateOf(false) }
    var support by remember(locale) { mutableStateOf<SpeechSupport?>(null) }
    var checks by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf(false) }
    var heard by remember(turn) { mutableStateOf<String?>(null) }
    var listening by remember(turn) { mutableStateOf(false) }
    var soFar by remember(turn) { mutableStateOf("") } // what the recognizer has written down so far, while listening
    // Tries at this sentence. The first is graded; if it is not right, the sentence still counts as right once every word has been
    // heard over the tries, or, after the last try, if at least one word was (the owner's rule, 2026-12-16).
    var tries by remember(turn) { mutableStateOf(emptyList<String>()) }
    var revealed by remember(turn) { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Words of this try heard before the recognizer stopped at a pause; it is listening on for the rest (same try).
    var carried by remember(turn) { mutableStateOf("") }
    var resumes by remember(turn) { mutableIntStateOf(0) }
    val slots = com.multilingo.app.domain.SpeechFeedback.live(exercise.text, tries, "$carried $soFar".trim().takeIf { listening && it.isNotBlank() })
    fun finish(pass: Boolean = false) {
        val first = tries.first(); heard = first
        vm.speakSaidOnTry = if (tries.size > 1 && com.multilingo.app.domain.SpeechFeedback.merged(exercise.text, tries).all { it.heard }) tries.size else 0
        onSubmitNow(UserAnswer.Text(if (pass) exercise.text else first))
    }
    fun tried(text: String) {
        tries = tries + text; soFar = ""
        // "Can't speak now" from here on hands in the first try, so it is graded exactly as if it had been handed in at once.
        if (tries.size == 1) onAnswerChange(UserAnswer.Text(text))
        val now = com.multilingo.app.domain.SpeechFeedback.merged(exercise.text, tries)
        when {
            tries.size == 1 && com.multilingo.app.domain.Grader.grade(exercise, UserAnswer.Text(text)).correct -> finish()
            now.all { it.heard } -> finish(pass = true)
            tries.size >= MAX_SPEAK_TRIES -> {
                // Not stuck: show the missing words, say each slowly, then go on.
                revealed = true
                val pass = com.multilingo.app.domain.SpeechFeedback.anyHeard(exercise.text, tries)
                // Going on before the words have been said must not hand in the first try as a mistake.
                if (pass) onAnswerChange(UserAnswer.Text(exercise.text))
                scope.launch {
                    for (w in now.filter { !it.heard }) { vm.speak(w.text); kotlinx.coroutines.delay(1800) }
                    finish(pass)
                }
            }
        }
    }
    var problem by remember(turn) { mutableStateOf<SpeechProblem?>(null) }
    var ready by remember(turn) { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn = com.multilingo.app.ui.theme.LocalHapticsEnabled.current
    var thinking by remember(turn) { mutableStateOf(false) }
    var level by remember(turn) { mutableStateOf(0f) }
    var granted by remember { mutableStateOf(micGranted(context)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner, input) {
        // Back from Settings or from the download: look again. Leaving the screen: stop listening.
        val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { granted = micGranted(context); checks++ }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { input.stop(); self.release(); selfStep = 0 }
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); input.release(); self.release() }
    }
    LaunchedEffect(locale, checks) { input.check(locale) { support = if (it == SpeechSupport.DOWNLOAD && downloading) SpeechSupport.DOWNLOADING else it } }
    LaunchedEffect(turn) { vm.speakSaidOnTry = 0; if (vm.profile.settings.autoPlayAudio) vm.speak(exercise.text) }

    fun listen(resume: Boolean = false) {
        vm.stopAudio() // the model voice and the microphone never overlap
        if (!resume) { carried = ""; resumes = 0 }
        problem = null; soFar = ""; listening = true; ready = false
        input.listen(locale, { level = it }, partialText = { soFar = it }, giveUpMs = if (resume) RESUME_QUIET_MS else 0L, ready = {
            ready = true // only now does the microphone hear: a small buzz says "go"
            if (hapticsOn) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        }) { text, p ->
            val said = "$carried ${text.orEmpty()}".trim()
            val byLearner = thinking // Stop was tapped: the learner has finished
            listening = false; thinking = false
            // The recognizer stopped by itself with words still missing, most likely at a pause: listen on, as the same try.
            if (text != null && !byLearner && resumes < MAX_RESUMES &&
                com.multilingo.app.domain.SpeechFeedback.merged(exercise.text, tries + said).any { !it.heard }) {
                carried = said; resumes++; listen(resume = true); return@listen
            }
            carried = ""
            when {
                said.isNotBlank() -> tried(said)
                // Once a word has been heard, a try with nothing in it counts too, so the last try always comes and the sentence passes.
                (p == SpeechProblem.NOTHING_HEARD || p == SpeechProblem.NOT_UNDERSTOOD) &&
                    com.multilingo.app.domain.SpeechFeedback.anyHeard(exercise.text, tries) -> tried("")
                else -> { soFar = ""; problem = p; if (p == SpeechProblem.NO_LANGUAGE) checks++ }
            }
        }
    }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        // Android no longer shows its question after a second refusal: then only Settings can change it.
        refused = !ok && (context as? android.app.Activity)?.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO) == false
        if (ok) listen()
    }
    var dialogFailed by remember(turn) { mutableStateOf(false) }
    val dialog = remember(locale) {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, locale)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, exercise.text)
    }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) { dialogFailed = false; tried(text) } else dialogFailed = true
    }

    PromptCard(vm, exercise.text, speakable = true)
    Muted(exercise.translation)
    val open = grade == null
    // One slot per word of the sentence, filled as the phone writes words down; after grading, the word-by-word result below.
    if (open && (support == SpeechSupport.READY && granted || support == SpeechSupport.DIALOG && tries.isNotEmpty())) {
        WordsInDirection(vm.isRtl(vm.active?.target)) { WordSlots(slots, tried = tries.isNotEmpty(), revealed = revealed) }
        if (revealed) Revealed(vm, slots.filter { !it.heard })
        else if (tries.isNotEmpty() && !listening && !thinking) Text(stringResource(R.string.speak_try_missing, tries.size + 1, MAX_SPEAK_TRIES),
            style = SoftType.strong, color = LocalSoft.current.warm, modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
    }
    // After the answer, the word-by-word result goes where the slots were, above the fold and the feedback panel.
    if (grade != null) heard?.let { WordFeedback(vm, if (tries.isEmpty()) com.multilingo.app.domain.SpeechFeedback.words(exercise.text, it) else slots) }
    when (support) {
        null -> Muted(stringResource(R.string.speak_checking))
        SpeechSupport.DOWNLOAD, SpeechSupport.DOWNLOADING -> SpeakNote(
            stringResource(R.string.speak_model_title, language),
            stringResource(if (support == SpeechSupport.DOWNLOADING) R.string.speak_model_pending else R.string.speak_model_body, language),
        ) {
            if (support == SpeechSupport.DOWNLOAD) SoftButton(stringResource(R.string.speak_model_download, language), {
                // Android lists the model as pending only a moment after its dialog, so until the download answers we say it's coming.
                downloading = true; support = SpeechSupport.DOWNLOADING; input.download(locale) { downloading = false; checks++ }
            }, Modifier.fillMaxWidth())
            QuietButton(stringResource(R.string.speak_try_again), { checks++ }, Modifier.fillMaxWidth())
        }
        SpeechSupport.DIALOG -> if (dialog.resolveActivity(context.packageManager) == null) Muted(stringResource(R.string.ex_no_recognizer)) else {
            if (dialogFailed) SpeakNote(stringResource(R.string.speak_dialog_failed_title), stringResource(R.string.speak_dialog_failed_body, language)) {}
            SoftButton(stringResource(if (tries.isEmpty() && !dialogFailed) R.string.ex_tap_speak else R.string.ex_speak_again), { vm.stopAudio(); launcher.launch(dialog) }, Modifier.fillMaxWidth(), enabled = open && !revealed)
        }
        SpeechSupport.READY -> when {
            !granted && refused -> SpeakNote(stringResource(R.string.speak_mic_off_title), stringResource(R.string.speak_mic_off_body)) {
                SoftButton(stringResource(R.string.speak_open_settings), {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null)))
                }, Modifier.fillMaxWidth())
            }
            !granted -> SpeakNote(stringResource(R.string.speak_mic_title), stringResource(R.string.speak_mic_body)) {
                SoftButton(stringResource(R.string.speak_mic_allow), { askMic.launch(android.Manifest.permission.RECORD_AUDIO) }, Modifier.fillMaxWidth(), enabled = open)
            }
            listening -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(stringResource(if (!ready) R.string.speak_get_ready else if (resumes > 0) R.string.speak_keep_going else R.string.speak_listening), style = SoftType.strong,
                    color = if (ready) LocalSoft.current.accent else LocalSoft.current.muted,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                com.multilingo.app.ui.soft.SoftProgress(level)
                SoftButton(stringResource(R.string.speak_stop), { thinking = true; input.stop() }, Modifier.fillMaxWidth())
            }
            thinking -> Muted(stringResource(R.string.speak_thinking))
            selfStep == 1 -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(stringResource(R.string.speak_self_recording), style = SoftType.strong, color = LocalSoft.current.accent,
                    modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
                com.multilingo.app.ui.soft.SoftProgress(level)
                SoftButton(stringResource(R.string.speak_stop), { self.stop() }, Modifier.fillMaxWidth())
            }
            selfStep == 2 -> Muted(stringResource(R.string.speak_self_playing), Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
            else -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                problem?.let { SpeakNote(stringResource(R.string.speak_problem_title), stringResource(problemText(it), language)) {} }
                if (open && !revealed) SoftButton(stringResource(if (tries.isEmpty() && problem == null) R.string.ex_tap_speak else R.string.ex_speak_again), {
                    if (micGranted(context)) listen() else { granted = false }
                }, Modifier.fillMaxWidth())
                // Separate from recognition: record a few seconds, hear them back, and the file is deleted.
                QuietButton(stringResource(R.string.speak_self), {
                    vm.stopAudio(); selfFailed = false; selfStep = 1
                    self.recordThenPlay({ level = it }, { selfStep = 2 }) { ok -> selfStep = 0; selfFailed = !ok }
                }, Modifier.fillMaxWidth())
                Muted(stringResource(if (selfFailed) R.string.speak_self_failed else R.string.speak_self_private))
            }
        }
    }
    // While trying: the last try. Once graded: the first try, which is the one graded.
    (if (grade != null) heard else tries.lastOrNull { it.isNotBlank() } ?: heard)?.let { Text(stringResource(R.string.ex_heard, it), style = SoftType.body, color = LocalSoft.current.muted) }
}

/** Tries at one sentence before the missing words are shown and said, so nobody gets stuck on one sound. */
private const val MAX_SPEAK_TRIES = 3
/** Times one try listens on after the recognizer stops at a pause, and how long it waits for more speech each time. */
private const val MAX_RESUMES = 2
private const val RESUME_QUIET_MS = 2500L

/**
 * Before and while speaking: an empty slot for each word, filled with the word once the recognizer has written it down in
 * order. A word filled on one try stays filled. After a try, the slots still empty get a warm edge; [revealed] writes them in.
 * Text only, like [WordFeedback]: a filled slot means "written down", not "well pronounced".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordSlots(words: List<com.multilingo.app.domain.SpeechFeedback.Word>, tried: Boolean, revealed: Boolean) {
    val c = LocalSoft.current
    val label = stringResource(R.string.speak_slots_a11y, words.count { it.heard }, words.size)
    FlowRow(Modifier.clearAndSetSemantics { contentDescription = label; liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        words.forEach { w ->
            val show = w.heard || revealed
            Box(Modifier.clip(RoundedCornerShape(SoftShape.small)).background(if (w.heard) c.doneSoft else if (revealed) c.warmSoft else c.inset)
                .border(if (!w.heard && tried) 2.dp else 1.dp, if (w.heard) c.done else if (tried) c.warm else c.line, RoundedCornerShape(SoftShape.small))
                .heightIn(min = 44.dp).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                // The empty slot keeps the word's width, so filling it does not move the other words.
                Text(w.text, style = SoftType.strong, color = if (!show) Color.Transparent else if (w.heard) c.onDoneSoft else c.onWarmSoft)
            }
        }
    }
}

/** The words not caught after the last try: each with its IPA, said slowly, and tappable to hear again. */
@Composable
private fun Revealed(vm: AppViewModel, missing: List<com.multilingo.app.domain.SpeechFeedback.Word>) {
    val c = LocalSoft.current
    Column(Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(stringResource(R.string.speak_revealed), style = SoftType.strong, color = c.text)
        missing.forEach { w ->
            val ipa = vm.words?.spans(w.text)?.firstOrNull()?.info?.ipa
            Text(if (ipa != null) "${w.text}  /$ipa/" else w.text, Modifier.clip(RoundedCornerShape(SoftShape.small)).clickable(role = Role.Button) { vm.speak(w.text) }
                .heightIn(min = 48.dp).padding(vertical = 12.dp), style = SoftType.body, color = c.accent)
        }
    }
}

/**
 * The sentence word by word: what the phone wrote down as said, and the words it heard differently, to tap and hear slowly.
 * It compares text, so it never claims to judge a sound.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordFeedback(vm: AppViewModel, words: List<com.multilingo.app.domain.SpeechFeedback.Word>) {
    val missed = words.count { !it.heard }
    if (words.size < 2 && missed == 0) return // one word, heard: nothing to add
    val c = LocalSoft.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(stringResource(if (missed == 0) R.string.speak_words_all else R.string.speak_words_title), style = SoftType.strong, color = if (missed == 0) c.done else c.text)
        WordsInDirection(vm.isRtl(vm.active?.target)) { FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            words.forEach { w ->
                val st = w.state
                val label = stringResource(when (st) { com.multilingo.app.domain.SpeechFeedback.State.HEARD -> R.string.a11y_word_heard
                    com.multilingo.app.domain.SpeechFeedback.State.DIFFERENT -> R.string.a11y_word_practise; else -> R.string.a11y_word_missing }, w.text)
                val shape = RoundedCornerShape(SoftShape.small)
                // Heard: green. Heard as something else: warm and underlined. Not heard at all: warm outline only.
                Text(w.text, Modifier.clip(shape).background(when (st) { com.multilingo.app.domain.SpeechFeedback.State.HEARD -> c.doneSoft
                        com.multilingo.app.domain.SpeechFeedback.State.DIFFERENT -> c.warmSoft; else -> Color.Transparent })
                    .then(if (st == com.multilingo.app.domain.SpeechFeedback.State.MISSING) Modifier.border(2.dp, c.warm, shape) else Modifier)
                    .clickable(role = Role.Button) { vm.speak(w.text) }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 12.dp)
                    .semantics { contentDescription = label },
                    style = SoftType.strong, color = when (st) { com.multilingo.app.domain.SpeechFeedback.State.HEARD -> c.onDoneSoft
                        com.multilingo.app.domain.SpeechFeedback.State.DIFFERENT -> c.onWarmSoft; else -> c.text },
                    textDecoration = if (st == com.multilingo.app.domain.SpeechFeedback.State.DIFFERENT) androidx.compose.ui.text.style.TextDecoration.Underline else null)
            }
        } }
        if (missed > 0) Muted(stringResource(R.string.speak_words_body))
    }
}

private fun micGranted(context: android.content.Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED

internal fun problemText(p: SpeechProblem) = when (p) {
    SpeechProblem.NOTHING_HEARD -> R.string.speak_nothing_heard
    SpeechProblem.NOT_UNDERSTOOD -> R.string.speak_not_understood
    SpeechProblem.NO_LANGUAGE -> R.string.speak_no_language
    SpeechProblem.MIC_BUSY -> R.string.speak_mic_busy
    SpeechProblem.DICTATION_OFF -> R.string.speak_dictation_off
    SpeechProblem.FAILED -> R.string.speak_failed
}

/** Why speaking can't happen yet, and what to do: a title, one or two sentences, then the actions. */
@Composable
internal fun SpeakNote(title: String, body: String, actions: @Composable () -> Unit) = SoftCard(gap = Spacing.s) {
    Text(title, style = SoftType.strong, color = LocalSoft.current.text)
    Text(body, style = SoftType.body, color = LocalSoft.current.text)
    actions()
}
