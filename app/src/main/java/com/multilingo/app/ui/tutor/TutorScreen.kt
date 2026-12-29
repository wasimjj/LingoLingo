package com.multilingo.app.ui.tutor

import com.multilingo.app.ui.components.TypingDots
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.i18n.resolve
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ChatLine
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.scenario.Trouble
import com.multilingo.app.ui.soft.ChatInput
import com.multilingo.app.ui.soft.KeepNewestInView
import com.multilingo.app.ui.soft.HearButton
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftBubble
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftSegments
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.sunk
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** A mode of the tutor: its code (sent to the server), its name, who stands for it and what it does. */
internal class Mode(val id: String, val label: Int, val host: String?, val does: Int)

internal val MODES = listOf(
    Mode("learning", R.string.tutor_mode_learning, null, R.string.tutor_does_learning),
    Mode("immersion", R.string.tutor_mode_immersion, "tina", R.string.tutor_does_immersion),
    Mode("interview", R.string.tutor_mode_interview, "james", R.string.tutor_does_interview),
)

/**
 * AI tutor chat. Learning mode explains and corrects; immersion mode keeps the conversation flowing.
 * Corrections show whether they were verified against reviewed course content or are AI suggestions.
 */
@Composable
fun TutorScreen(vm: AppViewModel, onAccount: () -> Unit, onCall: () -> Unit) {
    val a = vm.active ?: return
    var input by rememberSaveable { mutableStateOf("") }
    val state = rememberLazyListState()
    val signedIn = vm.account.email != null
    val mode = MODES.firstOrNull { it.id == vm.tutorMode } ?: MODES.first()
    val persona = mode.host?.let(Cast::byId)?.name ?: stringResource(R.string.kami_name)
    androidx.compose.runtime.SideEffect { vm.tutorPersona = persona }
    val small = largeText() || LocalConfiguration.current.screenHeightDp < 640
    val writing = vm.aiBusy && vm.tutorLines.lastOrNull()?.fromLearner == true // not when the reply is for another mode
    val rows = vm.tutorLines.size + (if (small) 1 else 0) + (if (writing) 1 else 0)
    LaunchedEffect(mode, rows) { if (vm.tutorLines.isNotEmpty()) state.animateScrollToItem(rows - 1) }
    KeepNewestInView(state)

    ScreenScaffold(stringResource(R.string.tutor_title), onBack = null, scroll = false, actions = {
        if (signedIn) QuietButton(stringResource(R.string.call_open), onCall)
        if (vm.tutorLines.isNotEmpty()) QuietButton(stringResource(R.string.tutor_new_chat), { vm.clearTutor() })
    }) {
        val modes = @Composable { SoftSegments(MODES.map { stringResource(it.label) }, MODES.indexOf(mode), { vm.tutorMode = MODES[it].id }) }
        // Small screens: the modes scroll with the chat, or the open keyboard leaves almost no room for it.
        if (!small) { modes(); Host(mode) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (small) item { Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) { modes(); Host(mode) } }
            if (!signedIn) item {
                SoftCard {
                    SoftHeading(stringResource(R.string.tutor_sign_in_title))
                    Text(stringResource(R.string.tutor_sign_in_body), style = SoftType.body, color = LocalSoft.current.text)
                    SoftButton(stringResource(R.string.tutor_account_settings), onAccount, Modifier.fillMaxWidth())
                }
            } else if (vm.tutorLines.isEmpty()) item { Starters(vm) }
            items(vm.tutorLines) { l -> Line(vm, l, mode) }
            if (writing) item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        TypingDots(LocalSoft.current.muted)
                        Muted(stringResource(R.string.ai_writing), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
        }
        Box(Modifier.imePadding().padding(bottom = Spacing.s)) {
            ChatInput(input, { input = it }, stringResource(R.string.tutor_placeholder, vm.registry[a.target]?.displayName(vm.profile.languages.ui) ?: a.target), a.target, 1000,
                signedIn && !vm.aiBusy, { vm.sendTutor(input); input = "" }, writable = signedIn)
        }
    }
}

@Composable
private fun Face(mode: Mode, size: Int) {
    val c = LocalSoft.current
    val look = mode.host?.let(Cast::byId)
    if (look == null) Box(Modifier.size(size.dp).clip(CircleShape).background(c.guideSoft), contentAlignment = Alignment.Center) { Buddy(Modifier.size((size - 4).dp), BuddyMood.HAPPY) }
    else CharacterAvatar(look, size = size.dp, expression = Expression.HAPPY, ring = c.line, background = c.inset)
}

@Composable
private fun Host(mode: Mode) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
    SoftRow {
        Face(mode, 48)
        Column(Modifier.weight(1f)) {
            Text(mode.host?.let(Cast::byId)?.name ?: stringResource(R.string.kami_name), style = SoftType.strong, color = LocalSoft.current.text)
            Muted(stringResource(mode.does))
        }
        SoftTag(stringResource(R.string.tag_ai))
    }
    HorizontalDivider(color = LocalSoft.current.line)
}

@Composable
private fun Starters(vm: AppViewModel) = SoftCard(gap = Spacing.s) {
    SoftHeading(stringResource(R.string.tutor_ask_anything))
    Muted(stringResource(R.string.tutor_intro))
    listOf(R.string.tutor_starter_1, R.string.tutor_starter_2, R.string.tutor_starter_3).map { stringResource(it) }.forEach { q ->
        HorizontalDivider(color = LocalSoft.current.line)
        LinkRow(q, null, { vm.sendTutor(q) }, minHeight = 48.dp)
    }
}

@Composable
private fun Line(vm: AppViewModel, l: ChatLine, mode: Mode) {
    val c = LocalSoft.current
    val text = l.notice?.resolve() ?: l.text
    when {
        l.error -> Trouble(text)
        l.fromLearner -> SoftBubble(true) { Text(text, style = SoftType.body, color = c.onAccentSoft) }
        else -> SoftBubble(false, portrait = { Face(mode, 36) }) {
            Text(l.model?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.tutor_speaker_model, it) } ?: stringResource(R.string.tutor_speaker), style = SoftType.label, color = c.muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(text, Modifier.weight(1f, fill = false), style = SoftType.body, color = c.text)
                HearButton(stringResource(R.string.action_read_aloud), { vm.speakTutor(l.text) })
            }
            l.corrections.forEach { x ->
                Column(Modifier.fillMaxWidth().sunk().padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Muted(stringResource(R.string.tutor_you_wrote, x.said))
                    Text(stringResource(R.string.tutor_better, x.better), style = SoftType.strong, color = if (x.verified) c.done else c.text)
                    x.why?.let { why -> Muted(when (why) { "accents" -> stringResource(R.string.tutor_why_accents); "typo" -> stringResource(R.string.tutor_why_typo); else -> why }) }
                    Text(stringResource(if (x.verified) R.string.tutor_correction_verified else R.string.tutor_correction_ai), style = SoftType.label, color = if (x.verified) c.done else c.warm)
                }
            }
            l.newWords.forEach { (w, m) -> Text(stringResource(R.string.tutor_new_word, w, m), style = SoftType.small, color = c.text) }
        }
    }
}
