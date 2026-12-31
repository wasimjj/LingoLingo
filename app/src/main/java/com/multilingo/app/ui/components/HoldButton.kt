package com.multilingo.app.ui.components

import kotlinx.coroutines.Job
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import kotlinx.coroutines.launch

private const val HOLD_MS = 1200f

/**
 * For what cannot be undone: it fills while held and acts when full; letting go earlier empties it. A screen reader, a switch or the
 * Enter key acts at once, because holding is not possible there and the dialog around it has already asked.
 */
@Composable
fun HoldButton(text: String, onConfirm: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalSoft.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val confirm by rememberUpdatedState(onConfirm)
    val fill = remember { mutableFloatStateOf(0f) }
    val running = remember { arrayOfNulls<Job>(1) }
    Column(
        modifier.heightIn(min = 52.dp).raised(14.dp, 0.dp, LocalAppColors.current.dangerContainer, c.danger)
            .drawBehind {
                val w = size.width * fill.floatValue
                drawRect(c.danger.copy(alpha = .28f), Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height))
            }
            .clearAndSetSemantics { contentDescription = text; role = Role.Button; onClick { confirm(); true } }
            .onKeyEvent { e -> (e.key == Key.Enter && e.type == KeyEventType.KeyUp).also { if (it) confirm() } }
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    running[0]?.cancel()
                    running[0] = scope.launch {
                        haptics.play(Buzz.TICK)
                        // Counted in frames, not as an animation: with the phone's animations off that would be full at once.
                        val start = withFrameMillis { it }
                        while (fill.floatValue < 1f) withFrameMillis { fill.floatValue = ((it - start) / HOLD_MS).coerceAtMost(1f) }
                        haptics.play(Buzz.HELD)
                        confirm()
                    }
                    tryAwaitRelease()
                    running[0]?.cancel()
                    running[0] = scope.launch { while (fill.floatValue > 0f) withFrameMillis { fill.floatValue = (fill.floatValue - .07f).coerceAtLeast(0f) } }
                })
            }
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = SoftType.strong, color = c.danger)
        Text(stringResource(R.string.hold_hint), style = SoftType.label, color = c.danger)
    }
}
