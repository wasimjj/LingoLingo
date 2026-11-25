package com.multilingo.app.ui.vocab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

private val POS_LABEL = mapOf(
    "noun" to "noun", "verb" to "verb", "adjective" to "adjective", "adverb" to "adverb", "pronoun" to "pronoun",
    "determiner" to "determiner", "preposition" to "preposition", "conjunction" to "conjunction",
    "interjection" to "interjection", "number" to "number", "phrase" to "phrase", "expression" to "expression",
)

/**
 * Everything about one word: meaning, pronunciation (IPA + a guide written for the learner's language),
 * syllables and stress, audio at normal and slow speed, forms, register, examples and related words.
 * Missing data is shown as "not available yet", never guessed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val a = vm.active ?: return
    val v = a.vocab[id] ?: run { ScreenScaffold("Word", onBack) { Text("This word isn't in the course.") }; return }
    val app = LocalAppColors.current
    val explainName = vm.registry[a.explain]?.displayName(vm.profile.languages.ui) ?: a.explain

    ScreenScaffold(v.text, onBack = onBack) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            v.emoji?.let { Text(it, style = MaterialTheme.typography.displaySmall) }
            Column(Modifier.weight(1f)) {
                Text(v.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(v.gloss.firstOrNull() ?: "", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            SpeakerButton({ vm.speak(v.text) }, label = "Play ${v.text}")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Tag(POS_LABEL[v.pos] ?: v.pos)
            if (v.register != "neutral") Tag(v.register, app.xp.copy(alpha = 0.25f), MaterialTheme.colorScheme.onSurface)
            if (v.review.startsWith("draft")) Tag("draft content")
        }
        if (v.gloss.size > 1) Text("Also: " + v.gloss.drop(1).joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard("Pronunciation") {
            Text("Guide for $explainName speakers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v.respelling ?: "Not available yet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("IPA: " + (v.ipa?.let { "/${it}/" } ?: "not available yet"), style = MaterialTheme.typography.titleMedium)
            if (v.syllables.isNotEmpty()) {
                Text("Syllables: " + v.syllables.mapIndexed { i, s -> if (i == v.stress) s.uppercase() else s }.joinToString(" · "))
                v.stress?.let { s -> v.syllables.getOrNull(s)?.let { Text("Stress: on \"$it\" (the CAPITALS).", color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            }
            v.stressNote?.let { Text("💡 $it") }
            (a.pronunciationNotes["stress"] as? String)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedButton(onClick = { vm.speak(v.text) }) { Text("▶ Normal") }
                OutlinedButton(onClick = { vm.speak(v.text, slow = true) }) { Text("🐢 Slow") }
            }
            Text("Audio uses your device's text-to-speech voice, not a recording.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (v.gender != null || v.plural != null || v.feminine != null) SectionCard("Forms") {
            v.gender?.let { Text("Gender: " + when (it) { "m" -> "masculine"; "f" -> "feminine"; else -> "masculine or feminine" }) }
            v.feminine?.let { f -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Feminine: $f" + (v.feminineIpa?.let { "  /$it/" } ?: ""), Modifier.weight(1f))
                SpeakerButton({ vm.speak(f) }, size = androidx.compose.ui.unit.Dp(40f), label = "Play $f")
            } }
            v.plural?.let { p -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Plural: $p", Modifier.weight(1f))
                SpeakerButton({ vm.speak(p) }, size = androidx.compose.ui.unit.Dp(40f), label = "Play $p")
            } }
        }

        if (v.note != null || v.usage != null) SectionCard("Usage") {
            v.usage?.let { Text(it) }
            v.note?.let { Text("💡 $it") }
            if (v.register == "formal") Text("Formal: use it with people you call \"vous\".", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (v.register == "informal") Text("Informal: friends, family, people your age.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        val examples = (v.examples + v.expressions).distinct().mapNotNull { a.sentences[it] }
        if (examples.isNotEmpty()) SectionCard("Examples") {
            examples.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.text, style = MaterialTheme.typography.titleMedium)
                        s.tr?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    SpeakerButton({ vm.speak(s.text) }, size = androidx.compose.ui.unit.Dp(40f), label = "Play example")
                }
            }
        }

        val related = v.related.mapNotNull { a.vocab[it] }
        if (related.isNotEmpty()) SectionCard("Related words") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                related.forEach { r -> AssistChip(onClick = { onVocab(r.id) }, label = { Text("${r.text} · ${r.gloss.firstOrNull() ?: ""}") }) }
            }
        }

        vm.srsCard(v.id)?.let { card ->
            SectionCard("Your memory") {
                Text(if (card.reps >= 2) "Learned ✓" else "Still learning", fontWeight = FontWeight.Bold)
                Text("Next review: ${card.due}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (card.lapses > 0) Text("Forgotten ${card.lapses} time${if (card.lapses > 1) "s" else ""}", textDecoration = TextDecoration.None)
            }
        }
    }
}
