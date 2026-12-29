package com.multilingo.app.ui.soft

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/** The sound of a line or word inside a card: no surface of its own, full touch size. */
@Composable
fun HearButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_speaker), null, Modifier.size(22.dp), tint = LocalSoft.current.accent)
    }

/** When the keyboard (or a longer answer) takes height from a chat, the messages move up with it, so the newest one is not cut off. */
@Composable
fun KeepNewestInView(list: LazyListState) = LaunchedEffect(list) {
    var before = 0
    snapshotFlow { list.layoutInfo.viewportSize.height }.collect { now ->
        // Raw, so it never cancels the glide to a new message.
        if (now < before) list.dispatchRawDelta((before - now).toFloat())
        before = now
    }
}

/** Where the learner writes, in [language] (a hint for the keyboard). With a [mic], Send appears once there is something to send. Nothing is sent, and nothing is lost, while [enabled] is false. */
@Composable
fun ChatInput(text: String, onText: (String) -> Unit, hint: String, language: String, max: Int, enabled: Boolean, onSend: () -> Unit, writable: Boolean = true, mic: (@Composable () -> Unit)? = null) {
    val c = LocalSoft.current
    val ready = enabled && text.isNotBlank()
    SoftRow(gap = Spacing.s) {
        Box(Modifier.weight(1f).sunk(26.dp).heightIn(min = 52.dp).padding(horizontal = Spacing.l, vertical = Spacing.m), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, style = SoftType.body, color = c.muted)
            BasicTextField(text, { onText(it.take(max)) }, Modifier.fillMaxWidth().semantics { contentDescription = hint }, writable, maxLines = 4,
                textStyle = SoftType.body.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, hintLocales = LocaleList(language)), keyboardActions = KeyboardActions(onSend = { if (ready) onSend() }))
        }
        mic?.invoke()
        if (mic == null || ready) SoftIconButton(rememberVectorPainter(Icons.AutoMirrored.Filled.Send), stringResource(R.string.action_send), onSend, size = 52.dp, filled = ready, enabled = ready)
    }
}

/** One of several choices, of which one is taken: a mark and a word for screen readers, not only a colour. */
@Composable
fun ChoiceRow(title: String, sub: String?, chosen: Boolean, onClick: () -> Unit) {
    val c = LocalSoft.current
    OptionCard(if (chosen) OptionState.SELECTED else OptionState.IDLE, onClick, Modifier.fillMaxWidth().semantics { selected = chosen }) {
        SoftRow {
            Column(Modifier.weight(1f)) {
                Text(title, style = SoftType.strong, color = if (chosen) c.onAccentSoft else c.text)
                sub?.let { Text(it, style = SoftType.small, color = if (chosen) c.onAccentSoft else c.muted) }
            }
            Box(Modifier.size(22.dp)) { if (chosen) Icon(painterResource(R.drawable.ic_check), null, tint = c.onAccentSoft) }
        }
    }
}

/** A row that opens something. */
@Composable
fun LinkRow(title: String, sub: String?, onClick: () -> Unit, start: (@Composable () -> Unit)? = null, minHeight: Dp = 60.dp, end: (@Composable () -> Unit)? = null) {
    val c = LocalSoft.current
    SoftRow(Modifier.heightIn(min = minHeight).clickable(role = Role.Button, onClick = onClick)) {
        start?.invoke()
        Column(Modifier.weight(1f).padding(vertical = Spacing.s)) {
            WholeWords(title, SoftType.strong)
            sub?.let { Muted(it) }
        }
        end?.invoke() ?: Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(22.dp), tint = c.muted)
    }
}
