package com.multilingo.app.ui.soft

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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

/** Shows that a scrolling area goes on below: its edge fades and a small arrow scrolls on. Gone at the end. Place it over the area. */
@Composable
fun MoreBelow(state: ScrollableState, modifier: Modifier = Modifier) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val more by remember(state) { derivedStateOf { state.canScrollForward } }
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { 280.dp.toPx() }
    AnimatedVisibility(more, modifier.fillMaxWidth(), enter = if (reduce) EnterTransition.None else fadeIn(), exit = if (reduce) ExitTransition.None else fadeOut()) {
        Box(Modifier.fillMaxWidth().height(52.dp).background(Brush.verticalGradient(listOf(c.ground.copy(alpha = 0f), c.ground.copy(alpha = .92f)))),
            contentAlignment = Alignment.BottomCenter) {
            val label = stringResource(R.string.action_show_more)
            // A drag that starts on the arrow scrolls too, as if the arrow were not there.
            Box(Modifier.size(48.dp).clip(CircleShape).scrollable(state, Orientation.Vertical, reverseDirection = true).clickable(role = Role.Button) { scope.launch { if (reduce) state.scrollBy(step) else state.animateScrollBy(step) } },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(32.dp).clip(CircleShape).background(c.surface).border(1.dp, c.line, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.KeyboardArrowDown, label, Modifier.size(22.dp), tint = c.accent)
                }
            }
        }
    }
}
