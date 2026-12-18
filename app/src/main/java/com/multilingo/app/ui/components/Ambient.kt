package com.multilingo.app.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.Motion
import kotlinx.coroutines.delay

/*
 * Motion for lists, waiting and things that keep running. Every movement eases in and out; each one is still with reduced motion.
 * Looping values are read while drawing (graphicsLayer, drawWithContent), so a loop redraws without recomposing.
 */

/** Which list items have already risen in on one screen, and the current run of items that arrived together. */
class ListReveal internal constructor() {
    internal val seen = HashSet<Any>()
    internal var last = 0L
    internal var run = 0
}

@Composable
fun rememberListReveal() = remember { ListReveal() }

/**
 * Rises a little and fades in the first time a list item is shown, never again when scrolled back to. Items that arrive together
 * (a screen opening) follow one another 45 ms apart, at most 6 steps; an item scrolled into view comes at once.
 */
@Composable
fun Modifier.riseIn(key: Any, reveal: ListReveal): Modifier {
    if (LocalReduceMotion.current) return this
    val order = remember(key) {
        if (!reveal.seen.add(key)) -1 else {
            val now = SystemClock.uptimeMillis()
            reveal.run = if (now - reveal.last < 150) reveal.run + 1 else 0
            reveal.last = now
            reveal.run.coerceAtMost(6)
        }
    }
    if (order < 0) return this
    val a = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { delay(45L * order); a.animateTo(1f, tween(Motion.EMPHASIS, easing = Motion.Enter)) }
    return graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 20.dp.toPx() }
}

/** A slow glow that swells and fades behind something running, such as a booster, while [on]. */
@Composable
fun Modifier.breathe(on: Boolean, color: Color): Modifier {
    if (!on || LocalReduceMotion.current) return this
    val t = rememberInfiniteTransition(label = "breathe").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t")
    return drawWithContent {
        val grow = 5.dp.toPx() * t.value
        drawRoundRect(color.copy(alpha = .12f + .22f * t.value), Offset(-grow, -grow), Size(size.width + 2 * grow, size.height + 2 * grow), CornerRadius(size.height / 2 + grow))
        drawContent()
    }.graphicsLayer { val k = 1f + .03f * t.value; scaleX = k; scaleY = k }
}

/** A flame icon that flickers gently from its base while [on]: a streak kept today. */
@Composable
fun Modifier.flicker(on: Boolean): Modifier {
    if (!on || LocalReduceMotion.current) return this
    val t = rememberInfiniteTransition(label = "flicker").animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "t")
    return graphicsLayer {
        transformOrigin = TransformOrigin(.5f, 1f)
        scaleY = .95f + .09f * t.value
        scaleX = 1.02f - .04f * t.value
        rotationZ = (t.value - .5f) * 6f
    }
}

/** Three dots rising and falling one after another: someone is writing. Still dots with reduced motion. */
@Composable
fun TypingDots(color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val loop = if (reduce) null else rememberInfiniteTransition(label = "typing")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val t = loop?.animateFloat(0f, 1f, infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(i * 130)), label = "dot$i")
            Box(Modifier.size(7.dp).graphicsLayer { val v = t?.value ?: 0f; translationY = -5.dp.toPx() * v; alpha = .45f + .55f * v }.clip(CircleShape).background(color))
        }
    }
}

/** A light band that sweeps across a placeholder while something loads. Nothing moves with reduced motion. */
@Composable
fun Modifier.shimmer(highlight: Color): Modifier {
    if (LocalReduceMotion.current) return this
    val t = rememberInfiniteTransition(label = "shimmer").animateFloat(0f, 1f, infiniteRepeatable(tween(1700, 200, FastOutSlowInEasing)), label = "t")
    return drawWithContent {
        drawContent()
        val w = size.width * .9f
        val x = -w + (size.width + 2 * w) * t.value
        drawRect(Brush.linearGradient(listOf(Color.Transparent, highlight, Color.Transparent), Offset(x - w / 2, 0f), Offset(x + w / 2, 0f)))
    }
}

/** Grey rows in the shape of a list that is still loading, with a shimmer; read out as [label]. */
@Composable
fun SkeletonRows(label: String, base: Color, highlight: Color, rows: Int = 5, height: Dp = 52.dp) =
    Column(Modifier.fillMaxWidth().semantics { contentDescription = label }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) { Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)).background(base).shimmer(highlight)) }
    }
