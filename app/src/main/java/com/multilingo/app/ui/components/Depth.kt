package com.multilingo.app.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.theme.LocalReduceMotion

/* How screens and windows relate in depth: what opens travels from where it was tapped, and what is behind steps back. */

/** The screen something is drawn on: its [route] and the route it was opened [from]. */
@OptIn(ExperimentalSharedTransitionApi::class)
class ScreenPlace(val shared: SharedTransitionScope, val visible: AnimatedVisibilityScope, val route: String, val from: String?)

/** Null outside the navigation (dialogs, previews): then nothing travels. */
val LocalPlace = compositionLocalOf<ScreenPlace?> { null }

/** Leaves from here: the screen it opens shows the same thing with [arrives] and the same [key]. */
@Composable
fun Modifier.travels(key: String): Modifier = LocalPlace.current?.let { shared(it, "${it.route}/$key") } ?: this

/** Arrives here from the screen before, and goes back there. The route is in the key, so two tabs showing the same thing exchange nothing. */
@Composable
fun Modifier.arrives(key: String): Modifier = LocalPlace.current?.let { p -> p.from?.let { shared(p, "$it/$key") } } ?: this

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.shared(p: ScreenPlace, key: String): Modifier {
    if (LocalReduceMotion.current) return this
    // One is gone before the other shows: the two differ in size, and together they read as doubled text.
    return with(p.shared) { this@shared.sharedBounds(rememberSharedContentState(key), p.visible, fadeIn(tween(120, 80)), fadeOut(tween(80)), boundsTransform = { _, _ -> spring(.85f, 380f) }) }
}

/** How many sheets and dialogs are open over the app. */
val LocalInFront = staticCompositionLocalOf<MutableIntState> { mutableIntStateOf(0) }

/** Placed inside a sheet or dialog: the app behind it steps back until it closes. */
@Composable
fun InFront() {
    val open = LocalInFront.current
    DisposableEffect(open) { open.intValue++; onDispose { open.intValue-- } }
}

/** The app itself: slightly smaller with round corners while something is [InFront]. */
@Composable
fun Modifier.stepsBack(): Modifier {
    if (LocalReduceMotion.current) return this
    val back = animateFloatAsState(if (LocalInFront.current.intValue > 0) 1f else 0f, spring(stiffness = 380f), label = "back")
    return graphicsLayer {
        val b = back.value
        scaleX = 1 - .05f * b; scaleY = scaleX
        clip = b > 0f
        if (clip) shape = RoundedCornerShape(28.dp * b)
    }
}
