package com.multilingo.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.components.rewardHaptic
import com.multilingo.app.ui.components.countUp
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The Sparks balance as the top bar shows it, on Home and on the Sparks reward page. [pop] scales it as Sparks land. */
@Composable
fun SparksChip(balance: Int, modifier: Modifier = Modifier, pop: () -> Float = { 1f }, onClick: (() -> Unit)? = null) {
    val count by animateIntAsState(balance, if (LocalReduceMotion.current) snap() else tween(450, easing = FastOutSlowInEasing), label = "balance")
    val label = stringResource(R.string.sparks_a11y, balance)
    Column(modifier.graphicsLayer { val k = pop(); scaleX = k; scaleY = k }.clip(RoundedCornerShape(50))
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 48.dp)
        .semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.Center) {
        SoftTag(stringResource(R.string.sparks_amount, count), Tone.GUIDE)
    }
}

private const val SHOW_MS = 1400L // the amount on its own, before the Sparks leave (a tap shortens it)
private const val FLY_MS = 1100
private const val LAND = .8f // share of FLY_MS when the first Sparks reach the balance
private const val PIECES = 10

/**
 * The Sparks reward page, drawn over the whole result screen. The amount earned, large, with Sparks circling it; then the Sparks fly
 * up into the balance in the top-right corner, which takes them with a pop and a light tick and counts up to the new total.
 * [balance] already includes [amount]: the Sparks were saved with the result, so this only decides when the figure catches up. A tap
 * (sent through [taps]) skips to the next step; [landed] remembers the end across rotation, so it never plays twice. Reduced motion:
 * nothing moves, the new total shows at once.
 */
@Composable
fun SparksCollect(amount: Int, balance: Int, taps: Channel<Unit>, landed: MutableState<Boolean>) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val haptic = rewardHaptic()
    val done = landed.value || reduce
    val appear = remember { Animatable(if (done) 1f else 0f) }
    val t = remember { Animatable(if (done) 1f else 0f) }
    val pop = remember { Animatable(1f) }
    var arrived by remember { mutableStateOf(done) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var from by remember { mutableStateOf<Offset?>(null) }
    var to by remember { mutableStateOf<Offset?>(null) }
    val spin = if (done) 0f else rememberInfiniteTransition(label = "ring")
        .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin").value
    LaunchedEffect(Unit) {
        if (done) { if (!landed.value) { landed.value = true; haptic() }; return@LaunchedEffect }
        launch { appear.animateTo(1f, spring(dampingRatio = .55f, stiffness = 300f)) }
        withTimeoutOrNull(SHOW_MS) { taps.receive() }
        val fly = launch { t.animateTo(1f, tween(FLY_MS, easing = LinearEasing)) }
        withTimeoutOrNull((FLY_MS * LAND).toLong()) { taps.receive(); fly.cancel(); t.snapTo(1f) }
        arrived = true
        landed.value = true
        haptic()
        pop.animateTo(1.25f, tween(90))
        pop.animateTo(1f, spring(dampingRatio = .45f, stiffness = 600f))
    }
    val spoken = stringResource(R.string.result_sparks, amount) + ". " + stringResource(R.string.reward_sparks_balance, balance)
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        // The balance, where Home's top bar has it.
        SparksChip(if (arrived) balance else balance - amount, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 4.dp, end = 16.dp)
            .onGloballyPositioned { to = it.boundsInRoot().center }, pop = { pop.value })
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val f = (from ?: return@Canvas) - origin
            val end = (to ?: Offset(size.width - 40.dp.toPx(), 40.dp.toPx())) - origin
            val p = t.value
            val a0 = appear.value.coerceIn(0f, 1f)
            val glow = a0 * (1 - (p / .4f).coerceIn(0f, 1f))
            if (glow > 0f) drawCircle(Brush.radialGradient(listOf(c.guide.copy(alpha = .30f * glow), Color.Transparent), f, 130.dp.toPx()), 130.dp.toPx(), f)
            for (i in 0 until PIECES) {
                val a = (2 * PI * i / PIECES).toFloat() + spin
                val start = f + Offset(cos(a), sin(a) * .75f) * (110.dp.toPx() * a0)
                val leave = i * .025f // they leave one after another
                val q = ((p - leave) / (LAND - leave)).coerceIn(0f, 1f)
                if (q >= 1f) continue
                val e = q * q * (3 - 2 * q)
                // A curve that rises first, so each Spark arcs into the balance instead of sliding.
                val ctrl = Offset((start.x + end.x) / 2 + (if (i % 2 == 0) 1 else -1) * 30.dp.toPx(), minOf(start.y, end.y) - 40.dp.toPx())
                val at = start * ((1 - e) * (1 - e)) + ctrl * (2 * (1 - e) * e) + end * (e * e)
                val r = a0 * (9.dp.toPx() - 5.dp.toPx() * e) * (if (p == 0f) .85f + .15f * sin(spin * 3 + i) else 1f)
                star(at, r, c.guide.copy(alpha = 1f - .4f * e))
            }
        }
        Column(Modifier.align(Alignment.Center).semantics(mergeDescendants = true) { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.reward_sparks_title), Modifier.semantics { heading() }.padding(bottom = 20.dp), style = SoftType.title, color = c.text, textAlign = TextAlign.Center)
            // The amount on a card of its own: what was earned, not the balance.
            Column(Modifier.onGloballyPositioned { from = it.boundsInRoot().center }
                .graphicsLayer { val k = .6f + .4f * appear.value; scaleX = k; scaleY = k; alpha = appear.value.coerceIn(0f, 1f) }
                .shadow(6.dp, RoundedCornerShape(50)).background(c.surface, RoundedCornerShape(50)).padding(horizontal = 30.dp, vertical = 14.dp)) {
                Text(stringResource(R.string.result_sparks, amount), style = SoftType.learn, color = c.accent)
            }
            // Counts with the chip, so the two numbers never disagree while the Sparks land.
            val total by countUp(balance, from = balance - amount, go = arrived, ms = 450)
            Text(stringResource(R.string.reward_sparks_balance, total), Modifier.padding(top = 20.dp).graphicsLayer { alpha = if (arrived) 1f else 0f },
                style = SoftType.body, color = c.muted)
        }
    }
}

/** A four-pointed Spark. */
private fun DrawScope.star(at: Offset, r: Float, color: Color) {
    val w = r * .32f
    val path = Path().apply {
        moveTo(at.x, at.y - r); lineTo(at.x + w, at.y - w); lineTo(at.x + r, at.y); lineTo(at.x + w, at.y + w)
        lineTo(at.x, at.y + r); lineTo(at.x - w, at.y + w); lineTo(at.x - r, at.y); lineTo(at.x - w, at.y - w); close()
    }
    drawPath(path, color)
}
