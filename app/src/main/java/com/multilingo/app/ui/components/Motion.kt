package com.multilingo.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.Motion
import kotlinx.coroutines.launch

/*
 * The shared motion pieces of docs/UI_MOTION_PROPOSAL.md. Each one is instant with reduced motion: the state still changes,
 * nothing moves.
 */

/**
 * The last exercise slides a little and fades away, then the next one slides in from the end side. [key] says when it is a
 * new exercise; a change of [state] under the same key (an answer checked) updates in place. [content] gets `live = false` while
 * its exercise is leaving: it must then take no answers, so a late tap on the old exercise cannot answer the new one.
 */
@Composable
fun <S> ExerciseSwap(state: S, key: (S) -> Any?, modifier: Modifier = Modifier, content: @Composable AnimatedContentScope.(S, live: Boolean) -> Unit) {
    val reduce = LocalReduceMotion.current
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(state, modifier, contentKey = key, transitionSpec = {
        if (reduce) EnterTransition.None togetherWith ExitTransition.None
        // The old one is gone before the new one arrives: overlapping, the two read as doubled text.
        else (slideInHorizontally(tween(Motion.STANDARD, Motion.QUICK, Motion.Enter)) { sign * it / 4 } + fadeIn(tween(Motion.STANDARD, Motion.QUICK))) togetherWith
            (slideOutHorizontally(tween(Motion.QUICK, easing = Motion.Exit)) { -sign * it / 6 } + fadeOut(tween(Motion.QUICK))) using
            SizeTransform(clip = false)
    }) { s -> content(s, key(s) == key(state)) }
}

/**
 * What sits under an exercise: the Check button, then the feedback. Feedback rises from the bottom; going back to buttons for the
 * next exercise is a quick fade. [content] gets `live = false` while leaving, as in [ExerciseSwap].
 */
@Composable
fun <S> PanelReveal(state: S, key: (S) -> Any?, rising: (S) -> Boolean, content: @Composable AnimatedContentScope.(S, live: Boolean) -> Unit) {
    val reduce = LocalReduceMotion.current
    AnimatedContent(state, contentKey = key, transitionSpec = {
        when {
            reduce -> EnterTransition.None togetherWith ExitTransition.None
            rising(targetState) -> (slideInVertically(tween(Motion.STANDARD, easing = Motion.Enter)) { it / 2 } + fadeIn(tween(Motion.STANDARD))) togetherWith
                fadeOut(tween(Motion.QUICK))
            else -> fadeIn(tween(Motion.STANDARD, Motion.QUICK)) togetherWith fadeOut(tween(Motion.QUICK))
        } using SizeTransform(clip = false)
    }) { s -> content(s, key(s) == key(state)) }
}

/** A number counting from [from] to [to] once [go] is true; at once with reduced motion. */
@Composable
fun countUp(to: Int, from: Int = 0, go: Boolean = true, ms: Int = Motion.REWARD, delayMs: Int = 0): State<Int> =
    animateIntAsState(if (go) to else from, if (LocalReduceMotion.current) snap() else tween(ms, delayMs, Motion.Enter), label = "count")

/** Pops in with a small spring the first time it is shown, and again each time [key] changes. Nothing with reduced motion. */
@Composable
fun Modifier.popIn(key: Any? = Unit): Modifier {
    if (LocalReduceMotion.current) return this
    val s = remember { Animatable(.6f) }
    LaunchedEffect(key) {
        if (s.value >= 1f) s.snapTo(.85f) // a later change: a smaller pop than the first one
        s.animateTo(1f, spring(dampingRatio = .45f, stiffness = Spring.StiffnessMedium))
    }
    return graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** A small spring bounce each time [on] turns true, not when first shown: a tab icon as it is picked. Nothing with reduced motion. */
@Composable
fun Modifier.bounceWhen(on: Boolean): Modifier {
    if (LocalReduceMotion.current) return this
    val s = remember { Animatable(1f) }
    val was = remember { booleanArrayOf(on) }
    LaunchedEffect(on) {
        if (on && !was[0]) { s.snapTo(.78f); s.animateTo(1f, spring(dampingRatio = .4f, stiffness = Spring.StiffnessMedium)) }
        was[0] = on
    }
    return graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** Gives a little under the finger and springs back. */
@Composable
fun Modifier.pressScale(source: InteractionSource, to: Float = .97f): Modifier {
    if (LocalReduceMotion.current) return this
    val pressed by source.collectIsPressedAsState()
    val s = animateFloatAsState(if (pressed) to else 1f, spring(dampingRatio = .55f, stiffness = Spring.StiffnessMedium), label = "press")
    return graphicsLayer { scaleX = s.value; scaleY = s.value }
}

/** [value], but first what this place showed the last time: what changed during a lesson is then seen changing on the way back. */
@Composable
fun <T : Any> fromLast(value: T): T {
    val last = rememberSaveable { mutableStateOf(value) }
    var now by remember { mutableStateOf(last.value) }
    LaunchedEffect(value) { now = value; last.value = value }
    return if (LocalReduceMotion.current) value else now
}

/** A whole number that counts to its new value (see [fromLast]). A composable of its own, so the counting redraws only the figure. */
@Composable
fun RollingNumber(n: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier, text: @Composable (Int) -> String = { it.toString() }) {
    val shown by countUp(fromLast(n))
    Text(text(shown), modifier, style = style, color = color)
}

/**
 * Leans the way it is swiped, by how fast, at most [max] degrees, and springs back when let go. It only watches the finger: taps and
 * scrolling underneath work as before. Nothing with reduced motion.
 */
@Composable
fun Modifier.velocityTilt(max: Float = 10f): Modifier {
    if (LocalReduceMotion.current) return this
    val lean = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { place[0] = it }.pointerInput(max) {
        val full = 1500.dp.toPx() // a fast swipe, per second
        awaitEachGesture {
            val finger = awaitFirstDown(requireUnconsumed = false).id
            val speed = VelocityTracker()
            try {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == finger }?.takeIf { it.pressed } ?: break
                    // On the screen, not in the card: a card scrolling along with the finger stays under it.
                    speed.addPosition(c.uptimeMillis, place[0]?.takeIf { it.isAttached }?.localToRoot(c.position) ?: c.position)
                    val v = speed.calculateVelocity()
                    val to = Offset((v.x / full).coerceIn(-1f, 1f) * max, (v.y / full).coerceIn(-1f, 1f) * max)
                    scope.launch { lean.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow)) }
                }
            } finally { scope.launch { lean.animateTo(Offset.Zero, spring(dampingRatio = .5f, stiffness = Spring.StiffnessLow)) } }
        }
    }.graphicsLayer { rotationY = lean.value.x; rotationX = -lean.value.y; cameraDistance = 14 * density }
}
