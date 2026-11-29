package com.multilingo.app.ui.lesson

import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import com.multilingo.app.ui.components.ChunkyButton
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.theme.LocalAppColors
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
            LaunchedEffect(turn) { if (vm.speaker.canSpeak) { delay(250); vm.speak(exercise.audioText) } }
            ListenPrompt(vm, exercise.audioText, revealed = grade != null)
            TileBuilder(exercise.bank, turn, grade, onAnswerChange, speakTiles = null)
        }
        is Exercise.TypeAnswer -> {
            LaunchedEffect(turn) { if (autoplay) vm.speak(exercise.prompt) }
            PromptCard(vm, exercise.prompt, speakable = true)
            var text by rememberSaveable(turn) { mutableStateOf("") }
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onAnswerChange(if (it.isBlank()) null else UserAnswer.Text(it))
                },
                enabled = grade == null,
                label = { Text(stringResource(R.string.ex_type_hint)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank() && grade == null) onSubmitNow(UserAnswer.Text(text)) }),
            )
        }
        is Exercise.FillBlank -> {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val blank = when {
                    grade != null -> exercise.options[exercise.correctIndex]
                    else -> "_____"
                }
                val blankA11y = stringResource(R.string.a11y_blank_sentence, exercise.before, exercise.after)
                Text(
                    listOf(exercise.before, blank, exercise.after).filter { it.isNotBlank() }.joinToString(" "),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { contentDescription = blankA11y },
                )
                Text(exercise.hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ChoiceList(exercise.options, exercise.correctIndex, turn, grade, onAnswerChange)
            LaunchedEffect(grade) { if (grade != null && autoplay) vm.speak(exercise.fullSentence) }
        }
    }
}

@Composable
private fun PromptCard(vm: AppViewModel, text: String, speakable: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (speakable) SpeakerButton({ vm.speak(text) }, label = stringResource(R.string.a11y_hear, text), enabled = vm.speaker.canSpeak)
        Box(
            Modifier.weight(1f)
                .border(2.dp, LocalAppColors.current.outlineStrong, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            Text(text, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun ListenPrompt(vm: AppViewModel, text: String, revealed: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (vm.speaker.canSpeak) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                SpeakerButton({ vm.speak(text) }, size = 96.dp, label = stringResource(R.string.a11y_play_sentence))
                SpeakerButton({ vm.speak(text, slow = true) }, size = 64.dp, label = stringResource(R.string.a11y_play_slowly))
            }
            Text(stringResource(R.string.ex_slow_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                stringResource(R.string.ex_no_audio),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error,
            )
        }
        if (revealed) Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ChoiceList(options: List<String>, correctIndex: Int, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit) {
    var selected by rememberSaveable(turn) { mutableIntStateOf(-1) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        options.forEachIndexed { i, opt ->
            val state = optionState(i, selected, correctIndex, grade)
            OptionCard(
                state = state,
                onClick = { if (grade == null) { selected = i; onAnswerChange(UserAnswer.Choice(i)) } },
                modifier = Modifier.fillMaxWidth().semantics { this.selected = selected == i },
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.border(2.dp, LocalAppColors.current.outlineStrong, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Text(opt, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
    }
}

private fun optionState(i: Int, selected: Int, correctIndex: Int, grade: Grade?): OptionState = when {
    grade == null -> if (i == selected) OptionState.SELECTED else OptionState.IDLE
    i == correctIndex -> OptionState.CORRECT
    i == selected -> OptionState.WRONG
    else -> OptionState.DISABLED
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PictureSelectView(vm: AppViewModel, ex: Exercise.PictureSelect, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit) {
    var selected by rememberSaveable(turn) { mutableIntStateOf(-1) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        maxItemsInEachRow = 2,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ex.options.forEachIndexed { i, opt ->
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(opt.emoji, style = MaterialTheme.typography.displayMedium, modifier = Modifier.semantics { contentDescription = "" })
                    Text(opt.target, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
        }
        if (ex.options.size % 2 == 1) Spacer(Modifier.weight(1f)) // a last card on its own keeps the column's width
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
    val app = LocalAppColors.current
    val answerA11y = stringResource(R.string.a11y_your_answer, chosen.joinToString(" ") { bank[it] })

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 112.dp)
                .border(2.dp, app.outlineStrong, RoundedCornerShape(14.dp))
                .padding(10.dp)
                .semantics { contentDescription = answerA11y },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chosen.toList().forEach { idx ->
                Tile(bank[idx], enabled = grade == null, label = stringResource(R.string.a11y_remove_word, bank[idx])) {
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
                Tile(word, enabled = grade == null && !used, ghost = used, label = stringResource(R.string.a11y_add_word, word)) {
                    chosen.add(i); publish()
                    speakTiles?.invoke(word)
                }
            }
        }
    }
}

@Composable
private fun Tile(text: String, enabled: Boolean, ghost: Boolean = false, label: String, onClick: () -> Unit) {
    OptionCard(
        state = if (ghost) OptionState.DISABLED else OptionState.IDLE,
        onClick = { if (enabled) onClick() },
        role = Role.Button,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Text(ex.pairs[i].first, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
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
                    Text(ex.pairs[j].second, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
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
    Text(exercise.translation, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
    if (available) {
        ChunkyButton(stringResource(if (heard == null) R.string.ex_tap_speak else R.string.ex_speak_again), { launcher.launch(intent) },
            Modifier.fillMaxWidth(), enabled = grade == null)
        heard?.let { Text(stringResource(R.string.ex_heard, it), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp)) }
    } else {
        Text(stringResource(R.string.ex_no_recognizer),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
