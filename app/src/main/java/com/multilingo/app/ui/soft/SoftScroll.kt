package com.multilingo.app.ui.soft

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import kotlinx.coroutines.launch

/** True when text is so large (Android's font size times the app's own) that things side by side should go below each other. */
@Composable
fun largeText(): Boolean = LocalDensity.current.fontScale >= 1.3f

/** A size that holds text, so it grows with it (up to 1.7 times). */
@Composable
fun Dp.withText(): Dp = this * LocalDensity.current.fontScale.coerceIn(1f, 1.7f)

/** Shows that a scrolling area goes on below: a small arrow scrolls on. It has its own place under the area (kept at the end, so nothing moves), never over it. */
@Composable
fun MoreBelow(state: ScrollableState, modifier: Modifier = Modifier) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val more by remember(state) { derivedStateOf { state.canScrollForward } }
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 280.dp.toPx() }
    val scrolls by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    if (scrolls) Box(modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) { AnimatedVisibility(more, enter = if (reduce) EnterTransition.None else fadeIn(), exit = if (reduce) ExitTransition.None else fadeOut()) {
            val label = stringResource(R.string.action_show_more)
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { scope.launch { if (reduce) state.scrollBy(step) else state.animateScrollBy(step) } },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(c.surface).border(1.dp, c.line, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.KeyboardArrowDown, label, Modifier.size(22.dp), tint = c.accent)
                }
            }
    } }
}

/**
 * No word is ever broken inside itself: if the longest word of [texts] does not fit its place, the style of all of them shrinks
 * just enough. Also tells how tall the tallest text becomes, so cards side by side can be equally high. [inset]: what a card
 * takes from the width of its column.
 */
@Composable
fun FitWords(texts: List<String>, style: TextStyle, inset: Dp, modifier: Modifier = Modifier, columns: Int = 1, gap: Dp = 12.dp,
             content: @Composable (TextStyle, Dp) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth().then(modifier)) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = with(density) { ((maxWidth - gap * (columns - 1)) / columns - inset).roundToPx() - 2 }.coerceAtLeast(1)
    val (fit, height) = remember(texts, style, width, density.density, density.fontScale) {
        val widest = texts.flatMap { it.split(' ', '\n') }.maxOfOrNull { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width } ?: 0
        val by = if (widest > width) (width.toFloat() / widest * .98f).coerceAtLeast(.3f) else 1f
        // In pixels: Android enlarges small text more than large text, so an sp size cannot simply be multiplied.
        val s = if (by < 1f) with(density) { style.copy(fontSize = (style.fontSize.toPx() * by).toSp(), lineHeight = (style.lineHeight.toPx() * by).toSp()) } else style
        s to with(density) { (texts.maxOfOrNull { measurer.measure(it, s, constraints = Constraints(maxWidth = width)).size.height } ?: 0).toDp() }
    }
    content(fit, height)
}

/** One text whose words are never broken. */
@Composable
fun WholeWords(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = LocalSoft.current.text, on: Modifier = Modifier) =
    FitWords(listOf(text), style, 0.dp, modifier) { s, _ -> Text(text, on, style = s, color = color) }
