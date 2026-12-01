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
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.i18n.plural
import androidx.compose.ui.text.font.FontWeight
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors

/** Part-of-speech codes from the content → interface labels. Unknown codes are shown as written. */
private val POS_LABEL = mapOf(
    "noun" to R.string.pos_noun, "verb" to R.string.pos_verb, "adjective" to R.string.pos_adjective, "adverb" to R.string.pos_adverb,
    "pronoun" to R.string.pos_pronoun, "determiner" to R.string.pos_determiner, "preposition" to R.string.pos_preposition,
    "conjunction" to R.string.pos_conjunction, "interjection" to R.string.pos_interjection, "number" to R.string.pos_number,
    "phrase" to R.string.pos_phrase, "expression" to R.string.pos_expression,
)
private val REGISTER_LABEL = mapOf("formal" to R.string.register_formal, "informal" to R.string.register_informal)

/**
 * Everything about one word: meaning, pronunciation (IPA + a guide written for the learner's language),
 * syllables and stress, audio at normal and slow speed, forms, register, examples and related words.
 * Missing data is shown as "not available yet", never guessed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val a = vm.active ?: return
    val v = a.vocab[id] ?: run { ScreenScaffold(stringResource(R.string.vocab_word), onBack) { Text(stringResource(R.string.vocab_missing)) }; return }
    val app = LocalAppColors.current
    val explainName = vm.registry[a.explain]?.displayName(vm.profile.languages.ui) ?: a.explain

    ScreenScaffold(v.text, onBack = onBack) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            v.emoji?.let { Text(it, style = MaterialTheme.typography.displaySmall) }
            Column(Modifier.weight(1f)) {
                Text(v.text, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(v.gloss.firstOrNull() ?: "", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            }
            SpeakerButton({ vm.speak(v.text) }, label = stringResource(R.string.action_play_item, v.text))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Tag(POS_LABEL[v.pos]?.let { stringResource(it) } ?: v.pos)
            if (v.register != "neutral") Tag(REGISTER_LABEL[v.register]?.let { stringResource(it) } ?: v.register, app.xp.copy(alpha = 0.25f), MaterialTheme.colorScheme.onSurface)
            MemoryLabel.of(vm.srsCard(v.id))?.let { Tag(stringResource(it.text)) }
            if (v.review.startsWith("draft")) Tag(stringResource(R.string.vocab_draft))
        }
        if (v.gloss.size > 1) Text(stringResource(R.string.vocab_also, v.gloss.drop(1).joinToString(stringResource(R.string.list_separator))), color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard(stringResource(R.string.vocab_pronunciation)) {
            Text(stringResource(R.string.vocab_guide_for, explainName), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(v.respelling ?: stringResource(R.string.vocab_not_available), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(v.ipa?.let { stringResource(R.string.vocab_ipa, it) } ?: stringResource(R.string.vocab_ipa_missing), style = MaterialTheme.typography.titleMedium)
            if (v.syllables.isNotEmpty()) {
                Text(stringResource(R.string.vocab_syllables, v.syllables.mapIndexed { i, s -> if (i == v.stress) s.uppercase() else s }.joinToString(" · ")))
                v.stress?.let { s -> v.syllables.getOrNull(s)?.let { Text(stringResource(R.string.vocab_stress, it), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            }
            v.stressNote?.let { Text(stringResource(R.string.tip_line, it)) }
            (a.pronunciationNotes["stress"] as? String)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                OutlinedButton(onClick = { vm.speak(v.text) }) { Text(stringResource(R.string.vocab_normal)) }
                OutlinedButton(onClick = { vm.speak(v.text, slow = true) }) { Text(stringResource(R.string.vocab_slow)) }
            }
            val narrator = vm.voices.narrator(v.text)?.let { Cast.byId(it)?.name }
            Text(narrator?.let { stringResource(R.string.vocab_narrator, it) } ?: stringResource(R.string.vocab_tts_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (v.gender != null || v.plural != null || v.feminine != null) SectionCard(stringResource(R.string.vocab_forms)) {
            v.gender?.let { Text(stringResource(R.string.vocab_gender, stringResource(when (it) { "m" -> R.string.gender_m; "f" -> R.string.gender_f; else -> R.string.gender_both }))) }
            v.feminine?.let { f -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vocab_feminine, f) + (v.feminineIpa?.let { "  /$it/" } ?: ""), Modifier.weight(1f))
                SpeakerButton({ vm.speak(f) }, size = androidx.compose.ui.unit.Dp(40f), label = stringResource(R.string.action_play_item, f))
            } }
            v.plural?.let { p -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vocab_plural, p), Modifier.weight(1f))
                SpeakerButton({ vm.speak(p) }, size = androidx.compose.ui.unit.Dp(40f), label = stringResource(R.string.action_play_item, p))
            } }
        }

        if (v.note != null || v.usage != null) SectionCard(stringResource(R.string.vocab_usage)) {
            v.usage?.let { Text(it) }
            v.note?.let { Text(stringResource(R.string.tip_line, it)) }
            if (v.register == "formal") Text(stringResource(R.string.vocab_formal), color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (v.register == "informal") Text(stringResource(R.string.vocab_informal), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        val examples = (v.examples + v.expressions).distinct().mapNotNull { a.sentences[it] }
        if (examples.isNotEmpty()) SectionCard(stringResource(R.string.vocab_examples)) {
            examples.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.text, style = MaterialTheme.typography.titleMedium)
                        s.tr?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    SpeakerButton({ vm.speak(s.text) }, size = androidx.compose.ui.unit.Dp(40f), label = stringResource(R.string.action_play_example))
                }
            }
        }

        val related = v.related.mapNotNull { a.vocab[it] }
        if (related.isNotEmpty()) SectionCard(stringResource(R.string.vocab_related)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                related.forEach { r -> AssistChip(onClick = { onVocab(r.id) }, label = { Text(stringResource(R.string.vocab_chip, r.text, r.gloss.firstOrNull() ?: "")) }) }
            }
        }

        vm.srsCard(v.id)?.let { card ->
            SectionCard(stringResource(R.string.vocab_memory)) {
                MemoryLabel.of(card)?.let { Text(stringResource(it.text), fontWeight = FontWeight.Bold) }
                Text(stringResource(R.string.vocab_next_review, card.due.toString()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (card.lapses > 0) Text(plural(R.plurals.vocab_lapses, card.lapses, card.lapses))
            }
        }
    }
}
