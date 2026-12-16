package com.multilingo.app.ui.lesson

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.soft.FitWords
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/**
 * Learning-language text whose known words have a dotted line under them and open their meaning when tapped.
 * Only for text in the language being learned: interface and explanation-language text stays [WholeWords].
 */
@Composable
fun TapWords(vm: AppViewModel, text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = LocalSoft.current.text, on: Modifier = Modifier,
             fit: Boolean = true) {
    val dots = LocalSoft.current.muted
    val pressed = LocalSoft.current.inset
    val spans = remember(text, vm.words) { vm.words?.spans(text).orEmpty() }
    val lang = vm.active?.target
    val shown = remember(text, spans, pressed, lang) {
        val links = TextLinkStyles(pressedStyle = SpanStyle(background = pressed))
        buildAnnotatedString {
            append(text)
            // TalkBack reads the text in this language's voice, not the phone's (French read with English sounds otherwise).
            lang?.let { addStyle(SpanStyle(localeList = LocaleList(it)), 0, text.length) }
            spans.forEach { s -> addLink(LinkAnnotation.Clickable(text.substring(s.start, s.end), links) { vm.word = s.info }, s.start, s.end) }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val draw: @Composable (TextStyle) -> Unit = { s ->
        Text(shown, on.drawBehind {
            val l = layout ?: return@drawBehind
            val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
            for (sp in spans) for (line in l.getLineForOffset(sp.start)..l.getLineForOffset(sp.end - 1)) {
                val x0 = if (line == l.getLineForOffset(sp.start)) l.getHorizontalPosition(sp.start, true) else l.getLineLeft(line)
                val x1 = if (line == l.getLineForOffset(sp.end - 1)) l.getHorizontalPosition(sp.end, true) else l.getLineRight(line)
                val y = l.getLineBaseline(line) + 4.dp.toPx()
                drawLine(dots, Offset(x0, y), Offset(x1, y), 1.5.dp.toPx(), pathEffect = dash)
            }
        }, style = s, color = color, onTextLayout = { layout = it })
    }
    // fit = false: as wide as the text (a speech bubble), and long words may break.
    if (fit) FitWords(listOf(text), style, 0.dp, modifier) { s, _ -> draw(s) } else Box(modifier) { draw(style) }
}

/** The meaning of the tapped word: what it means, how it sounds, and its IPA. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(vm: AppViewModel) {
    val w = vm.word ?: return
    val c = LocalSoft.current
    // "c'" alone cannot be said: the full word it stands for is.
    val say = if (w.text.endsWith("'") && w.of != null) w.of.substringBefore(',') else w.text
    LaunchedEffect(w) { if (vm.profile.settings.autoPlayAudio && vm.canSay(say)) vm.speak(say) }
    ModalBottomSheet(onDismissRequest = { vm.word = null }, containerColor = c.surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            WholeWords(w.text, SoftType.learn)
            w.of?.let { Muted(stringResource(R.string.word_form_of, it)) }
            WholeWords(w.gloss.firstOrNull() ?: stringResource(R.string.vocab_not_available), SoftType.heading, color = c.accent)
            if (w.gloss.size > 1) Muted(stringResource(R.string.vocab_also, w.gloss.drop(1).joinToString(stringResource(R.string.list_separator))))
            w.note?.let { WholeWords(it, SoftType.body) }
            SoftRow {
                Muted(stringResource(R.string.vocab_ipa_label), Modifier.width(48.dp))
                WholeWords(w.ipa?.let { "/$it/" } ?: stringResource(R.string.vocab_not_available), SoftType.body, Modifier.weight(1f))
            }
            if (vm.canSay(say)) SoftRow {
                SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.action_play_item, say), { vm.speak(say) }, size = 56.dp, filled = true)
                QuietButton(stringResource(R.string.vocab_slower), { vm.speak(say, slow = true) }, Modifier.weight(1f))
                QuietButton(stringResource(R.string.vocab_normal_speed), { vm.speak(say, normal = true) }, Modifier.weight(1f))
                Narrator(vm, say, 40.dp)
            } else Text(stringResource(R.string.ex_no_audio), style = SoftType.small, color = c.danger)
            if (w.draft) Muted(stringResource(R.string.word_draft))
        }
    }
}
