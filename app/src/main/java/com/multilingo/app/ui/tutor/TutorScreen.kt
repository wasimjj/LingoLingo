package com.multilingo.app.ui.tutor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.i18n.resolve
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ChatLine
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.theme.LocalAppColors

private val MODES = listOf("learning" to R.string.tutor_mode_learning, "immersion" to R.string.tutor_mode_immersion, "interview" to R.string.tutor_mode_interview)

/**
 * AI tutor chat. Learning mode explains and corrects; immersion mode keeps the conversation flowing.
 * Corrections show whether they were verified against reviewed course content or are AI suggestions.
 */
@Composable
fun TutorScreen(vm: AppViewModel, onAccount: () -> Unit) {
    val a = vm.active ?: return
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val signedIn = vm.account.email != null
    LaunchedEffect(vm.tutorLines.size) { if (vm.tutorLines.isNotEmpty()) listState.animateScrollToItem(vm.tutorLines.size - 1) }
    val target = vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target

    ScreenScaffold(stringResource(R.string.tutor_title), onBack = null, scroll = false, actions = {
        if (vm.tutorLines.isNotEmpty()) TextButton(onClick = { vm.clearTutor() }) { Text(stringResource(R.string.tutor_new_chat)) }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            MODES.forEach { (id, label) -> FilterChip(vm.tutorMode == id, { vm.tutorMode = id }, label = { Text(stringResource(label)) }) }
        }
        if (!signedIn) {
            SectionCard(stringResource(R.string.tutor_sign_in_title)) {
                Text(stringResource(R.string.tutor_sign_in_body))
                ChunkyButton(stringResource(R.string.tutor_account_settings), onAccount, Modifier.fillMaxWidth())
            }
        } else if (vm.tutorLines.isEmpty()) {
            SectionCard(stringResource(R.string.tutor_ask_anything)) {
                Text(stringResource(R.string.tutor_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf(R.string.tutor_starter_1, R.string.tutor_starter_2, R.string.tutor_starter_3).map { stringResource(it) }.forEach { q ->
                    AssistChip(onClick = { vm.sendTutor(q) }, label = { Text(q) })
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(Space.s)) {
            items(vm.tutorLines) { l -> Line(vm, l) }
        }
        Row(Modifier.imePadding(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedTextField(input, { input = it.take(1000) }, Modifier.weight(1f), enabled = signedIn, singleLine = true,
                placeholder = { Text(stringResource(R.string.tutor_placeholder, target)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { vm.sendTutor(input); input = "" }))
            ChunkyButton(if (vm.aiBusy) "…" else stringResource(R.string.action_send), { vm.sendTutor(input); input = "" }, enabled = signedIn && input.isNotBlank() && !vm.aiBusy)
        }
    }
}

@Composable
private fun Line(vm: AppViewModel, l: ChatLine) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (l.fromLearner) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 340.dp).clip(RoundedCornerShape(16.dp))
                .background(when { l.error -> scheme.errorContainer; l.fromLearner -> scheme.primaryContainer; else -> scheme.surfaceVariant })
                .padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            if (!l.fromLearner && !l.error) Text(l.model?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.tutor_speaker_model, it) } ?: stringResource(R.string.tutor_speaker),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(l.notice?.resolve() ?: l.text, style = MaterialTheme.typography.bodyLarge)
            l.corrections.forEach { c ->
                Column(Modifier.clip(RoundedCornerShape(8.dp)).background(if (c.verified) app.successContainer else scheme.surface).padding(Space.s)) {
                    Text(stringResource(if (c.verified) R.string.tutor_correction_verified else R.string.tutor_correction_ai),
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.tutor_correction_line, c.said, c.better))
                    c.why?.let { why -> Text(when (why) { "accents" -> stringResource(R.string.tutor_why_accents); "typo" -> stringResource(R.string.tutor_why_typo); else -> why },
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                }
            }
            l.newWords.forEach { (w, m) -> Text(stringResource(R.string.tutor_new_word, w, m), style = MaterialTheme.typography.bodyMedium) }
            if (!l.fromLearner && !l.error) SpeakerButton({ vm.speakTutor(l.text) }, size = 36.dp, label = stringResource(R.string.action_read_aloud))
        }
    }
}
