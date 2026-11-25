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

private val MODES = listOf("learning" to "Learning", "immersion" to "Immersion", "interview" to "Interview")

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

    ScreenScaffold("AI tutor", onBack = null, scroll = false, actions = {
        if (vm.tutorLines.isNotEmpty()) TextButton(onClick = { vm.clearTutor() }) { Text("New chat") }
    }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            MODES.forEach { (id, label) -> FilterChip(vm.tutorMode == id, { vm.tutorMode = id }, label = { Text(label) }) }
        }
        if (!signedIn) {
            SectionCard("Sign in to chat with the tutor") {
                Text("The tutor runs on the MultiLingo server, so it needs a free account. Your lessons work without one.")
                ChunkyButton("Account settings", onAccount, Modifier.fillMaxWidth())
            }
        } else if (vm.tutorLines.isEmpty()) {
            SectionCard("Ask anything") {
                Text("The tutor is an AI. It knows your current lesson and the words you often get wrong.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                listOf("When do I use tu or vous?", "Bonjour ! Je voudrais pratiquer.", "What's the difference between le and la?").forEach { q ->
                    AssistChip(onClick = { vm.sendTutor(q) }, label = { Text(q) })
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(Space.s)) {
            items(vm.tutorLines) { l -> Line(vm, l) }
        }
        Row(Modifier.imePadding(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            OutlinedTextField(input, { input = it.take(1000) }, Modifier.weight(1f), enabled = signedIn, singleLine = true,
                placeholder = { Text("Write in $target or ask a question") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { vm.sendTutor(input); input = "" }))
            ChunkyButton(if (vm.aiBusy) "…" else "Send", { vm.sendTutor(input); input = "" }, enabled = signedIn && input.isNotBlank() && !vm.aiBusy)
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
            if (!l.fromLearner && !l.error) Text("AI tutor" + (l.model?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            Text(l.text, style = MaterialTheme.typography.bodyLarge)
            l.corrections.forEach { c ->
                Column(Modifier.clip(RoundedCornerShape(8.dp)).background(if (c.verified) app.successContainer else scheme.surface).padding(Space.s)) {
                    Text(if (c.verified) "✓ Correction (checked against the course)" else "AI suggestion · may be wrong",
                        style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("${c.said} → ${c.better}")
                    c.why?.let { why -> Text(when (why) { "accents" -> "Watch the accents."; "typo" -> "Small spelling mistake."; else -> why },
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                }
            }
            l.newWords.forEach { (w, m) -> Text("🆕 $w = $m", style = MaterialTheme.typography.bodyMedium) }
            if (!l.fromLearner && !l.error) SpeakerButton({ vm.speak(l.text) }, size = 36.dp, label = "Read aloud")
        }
    }
}
