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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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

/** The boost's own colours: a hot core, the main colour, a deep edge. */
enum class BoostLook(val core: Color, val main: Color, val deep: Color) {
    AMBER(Color(0xFFFFF1A8), Color(0xFFFFB547), Color(0xFFC96A0A)),
    ELECTRIC(Color(0xFFE3FBFF), Color(0xFF38C6F4), Color(0xFF1560B0)),
    VIOLET(Color(0xFFFFE6FB), Color(0xFFC46CF7), Color(0xFF6526B0)),
}

/** shortcut: picked in the QA menu and not saved, to compare looks; once one is chosen, keep only its colours. */
var boostLook by mutableStateOf(BoostLook.AMBER)
val BoostCore: Color get() = boostLook.core
val BoostAmber: Color get() = boostLook.main
val BoostDeep: Color get() = boostLook.deep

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
 * The XP boost on the reveal stage: a charged bolt filling a hot disc, electric arcs running round its rim, and the multiplier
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
    val arcs = if (stillMotion()) null else rememberInfiniteTransition(label = "arcs").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "spin")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(BoostCore, BoostAmber, BoostDeep)))
            .border(3.dp, BoostDeep, CircleShape)
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .85f), Color.Transparent), center, this.size.minDimension * .36f), this.size.minDimension * .36f)
            }, contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .66f), tint = Color.White)
        }
        // Electric arcs crackling round the rim, outside the disc.
        Box(Modifier.size(size * 1.16f).drawBehind {
            val phase = arcs?.value ?: return@drawBehind
            val r = this.size.minDimension / 2
            for (i in 0 until 3) arc(phase * 2 * PI.toFloat() + i * 2 * PI.toFloat() / 3, r, floor(phase * 40).toInt() + i * 7)
        })
        Text(stringResource(R.string.boost_mult, shown), Modifier.align(Alignment.BottomEnd).offset(10.dp, 6.dp)
            .graphicsLayer { val k = multiplierPop(state.progress, mult); scaleX = k; scaleY = k }
            .background(Color.White, RoundedCornerShape(50)).border(3.dp, BoostDeep, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 2.dp),
            style = SoftType.learn.copy(fontSize = 32.sp, fontWeight = FontWeight.Black), color = BoostDeep)
    }
}

/** One short zig-zag of lightning along the circle of radius [r], starting at angle [from]; [seed] changes its jags a few times a second. */
private fun DrawScope.arc(from: Float, r: Float, seed: Int) {
    val path = Path()
    val bits = 7
    for (j in 0..bits) {
        val a = from + .55f * j / bits
        val jag = if (j == 0 || j == bits) 0f else (((seed * 31 + j * 17) % 7) / 6f - .5f) * r * .14f
        val p = center + Offset(cos(a), sin(a)) * (r * .93f + jag)
        if (j == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    drawPath(path, BoostAmber.copy(alpha = .45f), style = Stroke(6.dp.toPx()))
    drawPath(path, Color.White, style = Stroke(2.dp.toPx()))
}
