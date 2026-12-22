package com.multilingo.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.theme.LocalSoft
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.flow.first

/** The boost's colours: a hot core, gold-orange, a deep edge. */
val BoostCore = Color(0xFFFFF1A8)
val BoostAmber = Color(0xFFFFB547)
val BoostDeep = Color(0xFFC96A0A)

/** When the multiplier starts counting up, and how long each step takes, as shares of the reveal. */
private const val COUNT_FROM = .60f
private const val COUNT_STEP = .08f

/** The multiplier shown at reveal progress [t]: 1× once open, then one step up at a time to [mult]. */
internal fun shownMultiplier(t: Float, mult: Int): Int =
    if (t < COUNT_FROM) 1 else minOf(mult, 1 + floor((t - COUNT_FROM) / COUNT_STEP).toInt()).coerceAtLeast(1)

/** How big the multiplier is at [t]: a pop with overshoot on each step up, settling with a small bounce. */
internal fun multiplierPop(t: Float, mult: Int): Float {
    if (t < COUNT_FROM || mult <= 1) return 1f
    val steps = (t - COUNT_FROM) / COUNT_STEP
    val step = floor(steps).toInt()
    if (step < 1 || step > mult - 1) return 1f
    return settle(steps - step)
}

private fun settle(u: Float): Float = if (u >= 1f) 1f else 1 + .42f * (1 - u) * (1 - u) * cos(u * 1.6f * PI.toFloat())

/**
 * The XP boost on the reveal stage: a white bolt in a hot disc with circling sparks, and the multiplier
 * counting up to [mult] with a pop on each step. Its sounds follow the reveal: the charge rises as the disc gathers and strikes
 * as it opens ([waits]: a softer "saved for later"); the last step up rings.
 */
@Composable
fun BoostTile(state: RevealState, mult: Int, waits: Boolean, size: Dp = 132.dp, onCue: (Cue) -> Unit = {}) {
    val c = LocalSoft.current
    val shown by remember(state, mult) { derivedStateOf { shownMultiplier(state.progress, mult) } }
    LaunchedEffect(state) {
        if (!state.fresh) return@LaunchedEffect
        // The "on" sound's rise lasts .42 s before its strike: start it so the strike lands as the disc opens.
        val strike = if (waits) .49f else .49f - 420f / state.kind.ms
        snapshotFlow { state.progress }.first { it >= strike }
        onCue(if (waits) Cue.BOOST_SAVED else Cue.BOOST_ON)
        if (mult > 1) { snapshotFlow { shown }.first { it >= mult }; onCue(Cue.BOOST_UP) }
    }
    if (!state.open) {
        Box(Modifier.size(size).clip(CircleShape).background(c.inset).border(3.dp, c.line, CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(size * .34f), tint = c.muted)
        }
        return
    }
    val spin = if (stillMotion()) null else rememberInfiniteTransition(label = "spin").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "spin")
    // The multiplier is shown, not written: one glowing ring per step, the colour hotter and the sparks more and faster at each.
    val (hot, mid, edge) = heat(shown)
    val core by animateColorAsState(hot, tween(250), label = "core")
    val main by animateColorAsState(mid, tween(250), label = "main")
    val deep by animateColorAsState(edge, tween(250), label = "deep")
    Box(Modifier.size(size).graphicsLayer { val k = multiplierPop(state.progress, mult); scaleX = k; scaleY = k }.drawBehind {
        val r = this.size.minDimension / 2
        for (i in 0 until shown) { // the rings, one per step
            val ring = r + (7 + 9 * i).dp.toPx()
            drawCircle(main.copy(alpha = .18f), ring, style = Stroke(9.dp.toPx()))
            drawCircle(main.copy(alpha = .95f - .2f * i), ring, style = Stroke(3.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(core, main, deep), center, r), r)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f), Color.Transparent), center, r * .5f), r * .5f)
        drawCircle(deep, r - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
        drawCircle(core, r - 2.dp.toPx(), style = Stroke(1.dp.toPx()))
        val phase = spin?.value ?: return@drawBehind
        val count = 4 + 4 * shown
        for (i in 0 until count) { // sparks circling, more and faster at each step
            val a = phase * 2 * PI.toFloat() * (1 + .5f * shown) + i * 2 * PI.toFloat() / count
            val far = r * (1.18f + .12f * (i % 3))
            spark(center + Offset(cos(a), sin(a)) * far, (4 + 2 * (i % 2)).dp.toPx(), if (i % 2 == 0) core else main)
        }
    }, contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .64f), tint = Color.White)
    }
}

/** The boost's colours at each multiplier step (core, main, edge): gold at 1×, orange at 2×, flame red from 3×. */
internal fun heat(step: Int): Triple<Color, Color, Color> = when {
    step <= 1 -> Triple(BoostCore, BoostAmber, BoostDeep)
    step == 2 -> Triple(Color(0xFFFFE08A), Color(0xFFFF8A1F), Color(0xFFB94A05))
    else -> Triple(Color(0xFFFFE7A0), Color(0xFFFF5A2A), Color(0xFFA81E0A))
}
