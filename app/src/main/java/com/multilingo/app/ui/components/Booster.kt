package com.multilingo.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilingo.app.R
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlinx.coroutines.flow.first

/** The boost's neon colours: a light core, glowing orange, a deep edge, on a warm dark. */
val BoostCore = Color(0xFFFFE8C2)
val BoostAmber = Color(0xFFFF9F2E)
val BoostDeep = Color(0xFFB85A00)
val BoostNight = Color(0xFF22140A)
private val BoostDusk = Color(0xFF3D2410)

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
 * The XP boost on the reveal stage: a neon bolt in a dark disc with a glowing ring and circling sparks, and the multiplier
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
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // A dark disc with a glowing orange ring, a neon bolt and sparks circling it.
        Box(Modifier.size(size).drawBehind {
            val r = this.size.minDimension / 2
            for (i in 3 downTo 1) drawCircle(BoostAmber.copy(alpha = .16f), r + i * 4.dp.toPx(), style = Stroke(5.dp.toPx())) // the ring's glow
            drawCircle(Brush.radialGradient(listOf(BoostDusk, BoostNight), center, r), r)
            drawCircle(Brush.radialGradient(listOf(BoostAmber.copy(alpha = .55f), Color.Transparent), center, r * .55f), r * .55f)
            drawCircle(BoostAmber, r - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
            drawCircle(BoostCore, r - 2.dp.toPx(), style = Stroke(1.dp.toPx()))
            val phase = spin?.value ?: return@drawBehind
            for (i in 0 until 8) { // sparks circling
                val a = phase * 2 * PI.toFloat() + i * PI.toFloat() / 4
                drawCircle(if (i % 2 == 0) BoostCore else BoostAmber, (2 + i % 3).dp.toPx(), center + Offset(cos(a), sin(a)) * (r * 1.12f))
            }
        }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .62f), tint = BoostCore)
        }
        Text(stringResource(R.string.boost_mult, shown), Modifier.align(Alignment.BottomEnd).offset(10.dp, 6.dp)
            .graphicsLayer { val k = multiplierPop(state.progress, mult); scaleX = k; scaleY = k }
            .background(BoostNight, RoundedCornerShape(50)).border(3.dp, BoostAmber, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 2.dp),
            style = SoftType.learn.copy(fontSize = 32.sp, fontWeight = FontWeight.Black), color = BoostCore)
    }
}
