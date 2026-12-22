package com.multilingo.app.ui.components

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.flow.first

/*
 * One engine for everything that unlocks. A closed object gathers itself, turns (or swells) open in its colours, throws a ring of
 * light and a few sparks, settles, and its text appears. It shows what is already saved: nothing is awarded or waited for here.
 */

/** How one kind of unlock moves: length, whether it turns over or swells, how far it grows, how firmly it settles, sparks, and its haptic. */
enum class Reveal(val ms: Int, private val turns: Boolean, private val peak: Float, private val damping: Float, val pieces: Int, val buzz: Buzz) {
    ACHIEVEMENT(1900, true, 1.16f, 4f, 14, Buzz.ACHIEVEMENT),
    ITEM(1600, true, 1.10f, 5f, 8, Buzz.ITEM),
    BOOST(1700, false, 1.24f, 4f, 12, Buzz.BOOST),
    /** The next level's lock. The finished level's own check mark has the strong haptic. */
    LEVEL(1100, true, 1.14f, 5f, 8, Buzz.ITEM);

    /** Where everything is at [t], 0 (closed) to 1 (settled). */
    fun at(t: Float): Pose {
        fun part(a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
        fun smooth(x: Float) = x * x * (3 - 2 * x)
        val turn = smooth(part(.40f, .58f))
        val rest = part(.58f, 1f)
        val scale = when {
            t < .40f -> (.7f + .3f * smooth(part(0f, .18f))) * (1 - .12f * smooth(part(.18f, .40f)))
            t < .58f -> .88f + (peak - .88f) * turn
            else -> 1 + (peak - 1) * exp(-damping * rest) * cos(rest * 3 * PI.toFloat()) * (1 - rest)
        }
        // What swells instead of turning squashes while it gathers (wide and low), stretches as it releases, then wobbles still.
        val squash = when {
            turns || t < .18f -> 0f
            t < .40f -> -.10f * smooth(part(.18f, .40f))
            t < .58f -> -.10f * (1 - turn) + .16f * sin(PI.toFloat() * turn)
            else -> -.07f * exp(-damping * rest) * sin(rest * 3 * PI.toFloat()) * (1 - rest)
        }
        return Pose(scale, if (!turns) 0f else if (turn < .5f) 180 * turn else 180 * turn - 180, turn >= .5f,
            burst = part(.50f, .85f), shine = part(.62f, .92f), text = smooth(part(.64f, .82f)), dim = smooth(part(0f, .2f)) * (1 - smooth(part(.55f, .8f))), squash = squash)
    }
}

/** [open]: the object shows its unlocked side. [burst], [shine]: 0..1 while the ring with its sparks, and the light band, pass. [dim]: how dark the surroundings are. */
class Pose(val scale: Float, val rotationY: Float, val open: Boolean, val burst: Float, val shine: Float, val text: Float, val dim: Float, val squash: Float = 0f)

@Stable
class RevealState internal constructor(val kind: Reveal, internal val t: Animatable<Float, *>, /** It plays now (not already seen, not still): only then sounds go with it. */ val fresh: Boolean = false) {
    /** 0..1 through the reveal; read it in snapshotFlow or while drawing. */
    val progress: Float get() = t.value
    /** Read it while drawing (graphicsLayer, drawBehind), so a frame of the animation recomposes nothing. */
    val pose: Pose get() = kind.at(t.value)
    val open by derivedStateOf { pose.open }
    suspend fun skip() { t.snapTo(1f) }
}

/** No movement: reduced motion, or a screen reader, which should read the result at once. */
@Composable
fun stillMotion(): Boolean {
    val context = LocalContext.current
    return LocalReduceMotion.current || remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
}

/** Plays once per [key] when [go] turns true; after turning the phone it is simply open. With [stillMotion] it is open from the start. */
@Composable
fun rememberReveal(kind: Reveal, key: Any?, go: Boolean = true): RevealState {
    val still = stillMotion()
    val haptics = rememberHaptics()
    var played by rememberSaveable(key) { mutableStateOf(false) }
    val fresh = remember(key) { !played }
    val state = remember(key) { RevealState(kind, Animatable(if (still || !fresh) 1f else 0f), fresh && !still) }
    LaunchedEffect(key, go) {
        if (!go || !fresh || played) return@LaunchedEffect
        played = true
        state.t.animateTo(1f, tween(kind.ms, easing = LinearEasing))
    }
    LaunchedEffect(key) { if (fresh) { snapshotFlow { played && state.open }.first { it }; haptics.play(kind.buzz) } }
    return state
}

/** The moving object: [content] draws it closed or open, [size] across, round. Decoration: the text next to it says it all. */
@Composable
fun RevealStage(state: RevealState, tint: Color, modifier: Modifier = Modifier, size: Dp = 132.dp, content: @Composable (open: Boolean) -> Unit) {
    Box(modifier.size(size * 1.7f).drawBehind {
        val p = state.pose
        if (!p.open) return@drawBehind
        val r = size.toPx() / 2
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .30f), Color.Transparent), center, r * 1.65f), r * 1.65f)
        if (p.burst in .001f..<1f) {
            val out = 1 - (1 - p.burst) * (1 - p.burst)
            drawCircle(tint.copy(alpha = .7f * (1 - p.burst)), r * (1 + .6f * out), style = Stroke((4.dp.toPx() * (1 - p.burst)).coerceAtLeast(.5f)))
            for (i in 0 until state.kind.pieces) {
                val a = 2 * PI.toFloat() * i / state.kind.pieces + (i % 3) * .12f
                val far = r * (1.05f + (.35f + .12f * (i % 3)) * out)
                spark(center + Offset(cos(a), sin(a)) * far, (5 + i % 3 * 2).dp.toPx() * (1 - p.burst * p.burst), tint.copy(alpha = 1 - p.burst))
            }
        }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).graphicsLayer {
            val p = state.pose
            scaleX = p.scale * (1 - p.squash); scaleY = p.scale * (1 + p.squash); rotationY = p.rotationY; cameraDistance = 14 * density
        }.drawWithContent {
            drawContent()
            val s = state.pose.shine
            if (s in .001f..<1f) { // a light band crossing it once
                val w = this.size.width
                val x = -w + s * 3 * w
                clipPath(Path().apply { addOval(Rect(Offset.Zero, this@drawWithContent.size)) }) {
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .5f), Color.Transparent), Offset(x, 0f), Offset(x + w * .6f, w)))
                }
            }
        }, contentAlignment = Alignment.Center) { content(state.open) }
    }
}

/** A round object for the stage: a lock while closed, then its icon in [colors] (light to deep), with a short [mark] such as "3×". */
@Composable
fun RevealTile(icon: Painter, colors: List<Color>, open: Boolean, size: Dp = 132.dp, mark: String? = null) {
    val c = LocalSoft.current
    Box(Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(if (open) colors else listOf(c.inset, c.inset)))
        .border(3.dp, if (open) colors.last() else c.line, CircleShape), contentAlignment = Alignment.Center) {
        if (!open) Icon(painterResource(R.drawable.ic_lock), null, Modifier.size(size * .34f), tint = c.muted)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(size * if (mark == null) .5f else .38f), tint = Color.White)
            mark?.let { Text(it, style = SoftType.title, color = Color.White) }
        }
    }
}

/** A four-pointed Spark. */
internal fun DrawScope.spark(at: Offset, r: Float, color: Color, blend: BlendMode = DrawScope.DefaultBlendMode) {
    val w = r * .32f
    val path = Path().apply {
        moveTo(at.x, at.y - r); lineTo(at.x + w, at.y - w); lineTo(at.x + r, at.y); lineTo(at.x + w, at.y + w)
        lineTo(at.x, at.y + r); lineTo(at.x - w, at.y + w); lineTo(at.x - r, at.y); lineTo(at.x - w, at.y - w); close()
    }
    drawPath(path, color, blendMode = blend)
}
