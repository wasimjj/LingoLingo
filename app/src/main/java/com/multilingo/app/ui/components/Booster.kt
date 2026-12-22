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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.shape.GenericShape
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

/**
 * Three styles for the boost, each with its own shape, colours and motion: a hot core, the main colour, a deep edge.
 * ORB: an amber energy ball with lightning crackling round it. SHIELD: a blue hexagon in front of turning rays of light.
 * NEON: a dark disc with a glowing violet ring, a neon bolt and sparks circling it.
 */
enum class BoostLook(val label: String, val core: Color, val main: Color, val deep: Color) {
    ORB("A: amber orb", Color(0xFFFFF1A8), Color(0xFFFFB547), Color(0xFFC96A0A)),
    SHIELD("B: blue shield", Color(0xFFE3FBFF), Color(0xFF38C6F4), Color(0xFF1560B0)),
    NEON("C: neon violet", Color(0xFFFBE3FF), Color(0xFFC46CF7), Color(0xFF6526B0)),
}

/** The dark of the neon style. */
val BoostNight = Color(0xFF1A1033)

private val Hexagon = GenericShape { s, _ ->
    moveTo(s.width * .5f, 0f); lineTo(s.width, s.height * .25f); lineTo(s.width, s.height * .75f)
    lineTo(s.width * .5f, s.height); lineTo(0f, s.height * .75f); lineTo(0f, s.height * .25f); close()
}

/** shortcut: picked in the QA menu and not saved, to compare styles; once one is chosen, keep only that style. */
var boostLook by mutableStateOf(BoostLook.ORB)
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
    val spin = if (stillMotion()) null else rememberInfiniteTransition(label = "spin").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "spin")
    val look = boostLook
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        when (look) {
            BoostLook.ORB -> {
                Box(Modifier.size(size).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(look.core, look.main, look.deep)))
                    .border(3.dp, look.deep, CircleShape)
                    .drawBehind { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .85f), Color.Transparent), center, this.size.minDimension * .36f), this.size.minDimension * .36f) },
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .66f), tint = Color.White)
                }
                // Electric arcs crackling round the rim, outside the disc.
                Box(Modifier.size(size * 1.16f).drawBehind {
                    val phase = spin?.value ?: return@drawBehind
                    val r = this.size.minDimension / 2
                    for (i in 0 until 3) arc(phase * 2 * PI.toFloat() + i * 2 * PI.toFloat() / 3, r, floor(phase * 40).toInt() + i * 7)
                })
            }
            BoostLook.SHIELD -> {
                // Rays of light turning slowly behind the shield.
                Box(Modifier.size(size * 1.55f).drawBehind {
                    val turn = (spin?.value ?: 0f) * 30f
                    val r = this.size.minDimension / 2
                    rotate(turn) {
                        for (i in 0 until 12) {
                            val a = 2 * PI.toFloat() * i / 12
                            val ray = Path().apply {
                                moveTo(center.x, center.y)
                                lineTo(center.x + cos(a - .13f) * r, center.y + sin(a - .13f) * r)
                                lineTo(center.x + cos(a + .13f) * r, center.y + sin(a + .13f) * r); close()
                            }
                            drawPath(ray, Brush.radialGradient(listOf(look.main.copy(alpha = .75f), Color.Transparent), center, r))
                        }
                    }
                })
                Box(Modifier.size(size * .98f, size * 1.08f).clip(Hexagon)
                    .background(Brush.linearGradient(listOf(look.core, look.main, look.deep)))
                    .border(4.dp, Color.White, Hexagon)
                    .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .45f), Color.Transparent), 0f, this.size.height * .45f)) },
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .6f), tint = Color.White)
                }
            }
            BoostLook.NEON -> {
                Box(Modifier.size(size).drawBehind {
                    val r = this.size.minDimension / 2
                    for (i in 3 downTo 1) drawCircle(look.main.copy(alpha = .14f), r + i * 4.dp.toPx(), style = Stroke(5.dp.toPx())) // the ring's glow
                    drawCircle(Brush.radialGradient(listOf(Color(0xFF2E1A5C), BoostNight), center, r), r)
                    drawCircle(Brush.radialGradient(listOf(look.main.copy(alpha = .55f), Color.Transparent), center, r * .55f), r * .55f)
                    drawCircle(look.main, r - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
                    drawCircle(look.core, r - 2.dp.toPx(), style = Stroke(1.dp.toPx()))
                    val phase = spin?.value ?: return@drawBehind
                    for (i in 0 until 8) { // sparks circling
                        val a = phase * 2 * PI.toFloat() + i * PI.toFloat() / 4
                        drawCircle(if (i % 2 == 0) look.core else look.main, (2 + i % 3).dp.toPx(), center + Offset(cos(a), sin(a)) * (r * 1.12f))
                    }
                }, contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(size * .62f), tint = look.core)
                }
            }
        }
        val pill = if (look == BoostLook.SHIELD) RoundedCornerShape(12.dp) else RoundedCornerShape(50)
        Text(stringResource(R.string.boost_mult, shown), Modifier.align(Alignment.BottomEnd).offset(10.dp, 6.dp)
            .graphicsLayer { val k = multiplierPop(state.progress, mult); scaleX = k; scaleY = k }
            .background(when (look) { BoostLook.ORB -> Color.White; BoostLook.SHIELD -> look.deep; BoostLook.NEON -> BoostNight }, pill)
            .border(3.dp, when (look) { BoostLook.ORB -> look.deep; BoostLook.SHIELD -> Color.White; BoostLook.NEON -> look.main }, pill)
            .padding(horizontal = 12.dp, vertical = 2.dp),
            style = SoftType.learn.copy(fontSize = 32.sp, fontWeight = FontWeight.Black), color = when (look) { BoostLook.ORB -> look.deep; BoostLook.SHIELD -> Color.White; BoostLook.NEON -> look.core })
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
