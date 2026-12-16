package com.multilingo.app.ui.vocab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.VocabEntry
import com.multilingo.app.domain.SrsCard
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.lesson.Narrator
import com.multilingo.app.ui.lesson.TapWords
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.HearButton
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.sunk
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Part-of-speech codes from the content → interface labels. Unknown codes are shown as written. */
private val POS_LABEL = mapOf(
    "noun" to R.string.pos_noun, "verb" to R.string.pos_verb, "adjective" to R.string.pos_adjective, "adverb" to R.string.pos_adverb,
    "pronoun" to R.string.pos_pronoun, "determiner" to R.string.pos_determiner, "preposition" to R.string.pos_preposition,
    "conjunction" to R.string.pos_conjunction, "interjection" to R.string.pos_interjection, "number" to R.string.pos_number,
    "phrase" to R.string.pos_phrase, "expression" to R.string.pos_expression,
)
private val REGISTER_LABEL = mapOf("formal" to R.string.register_formal, "informal" to R.string.register_informal)

/** The memory label of a word, also for one that was never practised. */
@Composable
fun MemoryTag(card: SrsCard?) {
    val m = MemoryLabel.of(card)
    SoftTag(stringResource(m?.text ?: R.string.memory_new), when (m) { MemoryLabel.LEARNED -> Tone.DONE; MemoryLabel.LEARNING -> Tone.ACCENT; null -> Tone.NEUTRAL })
}

/**
 * Everything about one word: meaning, pronunciation (IPA + a guide written for the learner's language),
 * syllables and stress, audio at normal and slow speed, forms, register, examples and related words.
 * Missing data is shown as "not available yet", never guessed.
 */
@Composable
fun VocabScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit) {
    val a = vm.active ?: return
    val v = a.vocab[id]
    if (v == null) ScreenScaffold(stringResource(R.string.vocab_word), onBack) { Text(stringResource(R.string.vocab_missing), style = SoftType.body) }
    else ScreenScaffold(stringResource(R.string.vocab_word), onBack = onBack, actions = { Box(Modifier.padding(end = Spacing.s)) { MemoryTag(vm.srsCard(v.id)) } }) {
        val related = v.related.mapNotNull { a.vocab[it] }
        val unit = remember(a, id) { a.levels.flatMap { it.units }.firstOrNull { id in it.newVocab } }
        val more = unit?.newVocab.orEmpty().mapNotNull { a.vocab[it] }.filter { it.id != v.id && it !in related }.take(4)

        WordCard(vm, v)
        Memory(vm.srsCard(v.id))

        if (v.feminine != null || v.plural != null) {
            SoftHeading(stringResource(R.string.vocab_forms))
            Lines(vm, listOfNotNull(
                v.feminine?.let { it to stringResource(R.string.vocab_feminine_form) + (v.feminineIpa?.let { i -> " · /$i/" } ?: "") },
                v.plural?.let { it to stringResource(R.string.vocab_plural_form) },
            )) { vm.speak(it) }
        }
        val examples = (v.examples + v.expressions).distinct().mapNotNull { a.sentences[it] }
        if (examples.isNotEmpty()) {
            SoftHeading(stringResource(R.string.vocab_in_sentence))
            Lines(vm, examples.map { it.text to it.tr }) { vm.speak(it) }
        }
        val notes = listOfNotNull(v.usage, v.note, v.stressNote, when (v.register) {
            "formal" -> stringResource(R.string.vocab_formal)
            "informal" -> stringResource(R.string.vocab_informal)
            else -> null
        })
        if (notes.isNotEmpty()) GuideNote(notes.joinToString("\n"), title = stringResource(R.string.vocab_good_to_know)) { Buddy(Modifier.size(44.dp), BuddyMood.CURIOUS) }
        Words(vm, stringResource(R.string.vocab_related), related, onVocab)
        Words(vm, stringResource(R.string.vocab_more_unit), more, onVocab)
    }
}

@Composable
private fun WordCard(vm: AppViewModel, v: VocabEntry) {
    val c = LocalSoft.current
    val a = vm.active ?: return
    SoftCard(padding = Spacing.xl) {
        SoftRow {
            Column(Modifier.weight(1f)) {
                WholeWords(v.text, SoftType.learn)
                WholeWords(v.gloss.firstOrNull().orEmpty(), SoftType.heading, color = c.accent)
                Muted(listOfNotNull(
                    POS_LABEL[v.pos]?.let { stringResource(it) } ?: v.pos,
                    v.gender?.let { stringResource(when (it) { "m" -> R.string.gender_m; "f" -> R.string.gender_f; else -> R.string.gender_both }) },
                    if (v.register == "neutral") null else REGISTER_LABEL[v.register]?.let { stringResource(it) } ?: v.register,
                    if (v.review.startsWith("draft")) stringResource(R.string.vocab_draft) else null,
                ).filter { it.isNotBlank() }.joinToString(" · "))
            }
            v.emoji?.let { Text(it, Modifier.clearAndSetSemantics {}, style = SoftType.learn) }
        }
        if (v.gloss.size > 1) Muted(stringResource(R.string.vocab_also, v.gloss.drop(1).joinToString(stringResource(R.string.list_separator))))
        Column(Modifier.fillMaxWidth().sunk().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Said(stringResource(R.string.vocab_say_it), v.respelling ?: stringResource(R.string.vocab_not_available), true)
            Said(stringResource(R.string.vocab_ipa_label), v.ipa?.let { "/$it/" } ?: stringResource(R.string.vocab_not_available))
            if (v.syllables.isNotEmpty()) Said(stringResource(if (v.stress == null) R.string.vocab_syllables_label else R.string.vocab_stress_label),
                v.syllables.mapIndexed { i, s -> if (i == v.stress) s.uppercase() else s }.joinToString(" · "))
        }
        Muted(stringResource(R.string.vocab_guide_for, vm.registry[a.explain]?.displayName(vm.profile.languages.ui) ?: a.explain))
        (a.pronunciationNotes["stress"] as? String)?.let { Muted(it) }
        if (vm.canSay(v.text)) SoftRow {
            SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.action_play_item, v.text), { vm.speak(v.text) }, size = 56.dp, filled = true)
            QuietButton(stringResource(R.string.vocab_slower), { vm.speak(v.text, slow = true) }, Modifier.weight(1f))
            QuietButton(stringResource(R.string.vocab_normal_speed), { vm.speak(v.text, normal = true) }, Modifier.weight(1f))
            Narrator(vm, v.text, 40.dp)
        } else Text(stringResource(R.string.ex_no_audio), style = SoftType.small, color = c.danger)
        Muted(vm.voices.narrator(v.text)?.let { Cast.byId(it)?.name }?.let { stringResource(R.string.vocab_narrator, it) } ?: stringResource(R.string.vocab_tts_note))
    }
}

@Composable
private fun Said(label: String, value: String, strong: Boolean = false) {
    val style = if (strong) SoftType.heading else SoftType.body
    if (largeText()) Column { Muted(label); WholeWords(value, style) }
    else SoftRow { Muted(label, Modifier.width(72.dp)); WholeWords(value, style, Modifier.weight(1f)) }
}

/** Where the word is in the learner's memory, and when it comes back. Display only. */
@Composable
private fun Memory(card: SrsCard?) {
    val c = LocalSoft.current
    val now = when (MemoryLabel.of(card)) { null -> 0; MemoryLabel.LEARNING -> 1; MemoryLabel.LEARNED -> 2 }
    val steps = listOf(R.string.memory_new, R.string.memory_learning, R.string.memory_learned).map { stringResource(it) }
    SoftCard(gap = Spacing.s) {
        SoftHeading(stringResource(R.string.vocab_memory))
        Muted(if (card == null) stringResource(R.string.vocab_not_practised) else when (val days = ChronoUnit.DAYS.between(LocalDate.now(), card.due).toInt()) {
            in Int.MIN_VALUE..0 -> stringResource(R.string.vocab_review_today)
            1 -> stringResource(R.string.vocab_review_tomorrow)
            else -> plural(R.plurals.vocab_review_days, days, days)
        })
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = steps[now] }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, t ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(if (i <= now) c.accent else c.inset).border(1.dp, if (i <= now) c.accent else c.line, CircleShape))
                    if (!largeText() || i == now) Text(t, style = SoftType.label, color = if (i == now) c.text else c.muted, textAlign = TextAlign.Center)
                }
            }
        }
        if (card != null && card.lapses > 0) Muted(plural(R.plurals.vocab_lapses, card.lapses, card.lapses))
    }
}

/** French lines with a second line below and their sound. */
@Composable
private fun Lines(vm: AppViewModel, lines: List<Pair<String, String?>>, onHear: (String) -> Unit) = SoftCard(gap = 0.dp, padding = Spacing.m) {
    val c = LocalSoft.current
    lines.forEachIndexed { i, (text, below) ->
        if (i > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.s), color = c.line)
        SoftRow {
            Column(Modifier.weight(1f)) { TapWords(vm, text, SoftType.strong); below?.let { Muted(it) } }
            HearButton(stringResource(R.string.a11y_hear, text), { onHear(text) })
        }
    }
}

@Composable
private fun Words(vm: AppViewModel, title: String, words: List<VocabEntry>, onVocab: (String) -> Unit) {
    if (words.isNotEmpty()) {
        SoftHeading(title)
        SoftCard(gap = 0.dp, padding = Spacing.m) {
            words.forEachIndexed { i, w ->
                if (i > 0) HorizontalDivider(color = LocalSoft.current.line)
                LinkRow(w.text, w.gloss.firstOrNull(), { onVocab(w.id) },
                    start = { Box(Modifier.size(32.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Text(w.emoji.orEmpty(), style = SoftType.title) } },
                    end = if (largeText()) null else ({ MemoryTag(vm.srsCard(w.id)) }))
            }
        }
    }
}
