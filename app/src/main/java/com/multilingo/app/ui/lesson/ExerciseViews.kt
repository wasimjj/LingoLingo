package com.multilingo.app.ui.lesson

import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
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
import com.multilingo.app.ui.soft.FitWords
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.sunk
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay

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
            ChoiceList(exercise.options, exercise.correctIndex, turn, grade, onAnswerChange)
        }
        is Exercise.MatchPairs -> MatchView(vm, exercise, turn, grade, onSubmitNow)
        is Exercise.Speak -> SpeakView(vm, exercise, turn, grade, onSubmitNow)
        is Exercise.WordBank -> {
            if (!exercise.buildTarget) LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.prompt) }
            PromptCard(vm, exercise.prompt, speakable = !exercise.buildTarget)
            TileBuilder(exercise.bank, turn, grade, onAnswerChange, speakTiles = if (exercise.buildTarget) { t -> vm.speak(t) } else null)
        }
        is Exercise.ListenTap -> {
            LaunchedEffect(turn) { if (vm.canSay(exercise.audioText)) { delay(250); vm.speak(exercise.audioText) } }
            ListenPrompt(vm, exercise.audioText, revealed = grade != null)
            TileBuilder(exercise.bank, turn, grade, onAnswerChange, speakTiles = null)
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
            SoftCard(padding = Spacing.xl) {
                val blank = when {
                    grade != null -> exercise.options[exercise.correctIndex]
                    else -> "_____"
                }
                val blankA11y = stringResource(R.string.a11y_blank_sentence, exercise.before, exercise.after)
                WholeWords(
                    listOf(exercise.before, blank, exercise.after).filter { it.isNotBlank() }.joinToString(" ").replace(" .", ".").replace(" ,", ","),
                    SoftType.title, on = Modifier.semantics { contentDescription = blankA11y },
                )
                Muted(exercise.hint)
                // The sound gives the word away, so it comes with the answer. The place is kept.
                Box(Modifier.heightIn(min = 48.dp)) { if (grade != null) Sound(vm, exercise.fullSentence) }
            }
            ChoiceList(exercise.options, exercise.correctIndex, turn, grade, onAnswerChange)
            LaunchedEffect(grade) { if (grade != null && autoplay) vm.speak(exercise.fullSentence) }
        }
    }
}

/** What is asked, with its sound: who says it, again, and slower. Nothing here moves when an answer is given. */
@Composable
private fun PromptCard(vm: AppViewModel, text: String, speakable: Boolean) {
    SoftCard(padding = Spacing.xl) {
        WholeWords(text, SoftType.title)
        if (speakable) Sound(vm, text)
    }
}

@Composable
private fun Sound(vm: AppViewModel, text: String) {
    val can = vm.canSay(text)
    if (!can) Text(stringResource(R.string.ex_no_audio), style = SoftType.small, color = LocalSoft.current.danger)
    else SoftRow(gap = Spacing.s) {
        SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_hear, text), { vm.speak(text) })
        QuietButton(stringResource(R.string.lesson_slower), { vm.speak(text, slow = true) })
        Spacer(Modifier.weight(1f))
        Narrator(vm, text)
    }
}

/** The character whose voice this is, so a change of voice between words is never a riddle. */
@Composable
internal fun Narrator(vm: AppViewModel, text: String, size: Dp = 32.dp) {
    val c = LocalSoft.current
    vm.voices.narrator(text)?.let(Cast::byId)?.let { CharacterAvatar(it, size = size, expression = Expression.HAPPY, ring = c.line, background = c.inset) }
}

@Composable
private fun ListenPrompt(vm: AppViewModel, text: String, revealed: Boolean) {
    val c = LocalSoft.current
    SoftCard(padding = Spacing.xl) {
        if (!vm.canSay(text)) Text(stringResource(R.string.ex_no_audio), style = SoftType.body, color = c.danger)
        else SoftRow {
            SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_play_sentence), { vm.speak(text) }, size = 72.dp, filled = true)
            QuietButton(stringResource(R.string.lesson_slower), { vm.speak(text, slow = true) }, Modifier.weight(1f))
            Narrator(vm, text, 40.dp)
        }
        // Always there, so the tiles below stay where they are when the text appears.
        WholeWords(if (revealed) text else " ", SoftType.title)
    }
}

@Composable
private fun ChoiceList(options: List<String>, correctIndex: Int, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit) {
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
                    Text(opt, Modifier.weight(1f), style = fit, color = ink)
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
                    Text(opt.emoji, style = MaterialTheme.typography.displayMedium, modifier = Modifier.semantics { contentDescription = "" })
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
) {
    // Indices into the bank, in the chosen order.
    val chosen = rememberSaveable(turn, saver = listSaver<SnapshotStateList<Int>, Int>(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<Int>()
    }
    fun publish() = onAnswerChange(if (chosen.isEmpty()) null else UserAnswer.Tokens(chosen.map { bank[it] }))
    val answerA11y = stringResource(R.string.a11y_your_answer, chosen.joinToString(" ") { bank[it] })

    FitWords(bank, SoftType.strong, 50.dp) { fit, _ -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 124.dp).sunk().padding(10.dp)
                .semantics { contentDescription = answerA11y },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chosen.toList().forEach { idx ->
                Tile(bank[idx], fit, enabled = grade == null, label = stringResource(R.string.a11y_remove_word, bank[idx])) {
                    chosen.remove(idx); publish()
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bank.forEachIndexed { i, word ->
                val used = i in chosen
                Tile(word, fit, enabled = grade == null && !used, ghost = used, label = stringResource(R.string.a11y_add_word, word)) {
                    chosen.add(i); publish()
                    speakTiles?.invoke(word)
                }
            }
        }
    } }
}

@Composable
private fun Tile(text: String, style: TextStyle, enabled: Boolean, ghost: Boolean = false, label: String, onClick: () -> Unit) {
    OptionCard(
        state = if (ghost) OptionState.DISABLED else OptionState.IDLE,
        onClick = { if (enabled) onClick() },
        role = Role.Button,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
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
 * Speaking: the learner hears the sentence, then speaks it. The phone's speech recognizer (another app,
 * so no microphone permission here) returns text, which is graded leniently. If the device has no
 * recognizer, the learner can skip.
 */
@Composable
private fun SpeakView(vm: AppViewModel, exercise: Exercise.Speak, turn: Int, grade: Grade?, onSubmitNow: (UserAnswer) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val intent = remember(vm.activeLocale) {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, vm.activeLocale)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, exercise.text)
    }
    val available = remember(intent) { intent.resolveActivity(context.packageManager) != null }
    var heard by remember(turn) { mutableStateOf<String?>(null) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val text = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (text != null) {
            heard = text
            onSubmitNow(UserAnswer.Text(text))
        }
    }
    LaunchedEffect(turn) { if (vm.profile.settings.autoPlayAudio) vm.speak(exercise.text) }
    PromptCard(vm, exercise.text, speakable = true)
    Muted(exercise.translation)
    if (available) {
        SoftButton(stringResource(if (heard == null) R.string.ex_tap_speak else R.string.ex_speak_again), { launcher.launch(intent) },
            Modifier.fillMaxWidth(), enabled = grade == null)
        heard?.let { Text(stringResource(R.string.ex_heard, it), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
    } else {
        Text(stringResource(R.string.ex_no_recognizer),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
