package com.multilingo.app.ui.home

import androidx.compose.animation.AnimatedVisibility
import kotlin.math.sin
import kotlin.math.PI
import com.multilingo.app.ui.components.spark
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilingo.app.R
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.BoostAmber
import com.multilingo.app.ui.components.BoostCore
import com.multilingo.app.ui.components.BoostDeep
import androidx.compose.foundation.border
import com.multilingo.app.ui.components.breathe
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.theme.SoftType

/**
 * The running boost, wherever the learner earns XP: a charged bolt and its multiplier, glowing softly and flashing now and then.
 * It springs in when a boost starts, pops with a rising sound when the multiplier grows, and shrinks away with a falling one when it runs out.
 */
@Composable
fun BoostBadge(vm: AppViewModel, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val now = ticking(vm)
    val running = vm.boostState(now).active
    val mult = running?.boost?.mult ?: 0
    var shownMult by remember { mutableIntStateOf(mult) } // stays while it shrinks away
    if (mult > 0) shownMult = mult
    BoostSounds(vm, mult)
    AnimatedVisibility(running != null, modifier,
        enter = scaleIn(spring(dampingRatio = .45f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(Motion.QUICK)),
        exit = scaleOut(tween(Motion.LONG, easing = Motion.Exit), targetScale = .3f) + fadeOut(tween(Motion.LONG, easing = Motion.Exit))) {
        val label = running?.let { stringResource(R.string.boost_a11y, it.boost.mult, timeOfDay(it.endsAt)) } ?: ""
        val flash = if (LocalReduceMotion.current) null else rememberInfiniteTransition(label = "flash").animateFloat(1f, 1f,
            infiniteRepeatable(keyframes { durationMillis = 2600; 1f at 2000; 1.28f at 2120 using FastOutSlowInEasing; .92f at 2260; 1.04f at 2380; 1f at 2600 }, RepeatMode.Restart), label = "k")
        Box(Modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = label }, contentAlignment = Alignment.Center) {
            // The padding leaves room for the glow, so it stays inside the badge's own space.
            Row(Modifier.padding(5.dp).breathe(true, BoostAmber).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(BoostAmber, BoostDeep))).border(1.5.dp, BoostCore, RoundedCornerShape(50)).padding(start = 5.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(16.dp).graphicsLayer { val k = flash?.value ?: 1f; scaleX = k; scaleY = k; rotationZ = (k - 1) * 40 }, tint = Color.White)
                Text(stringResource(R.string.boost_mult, shownMult), style = SoftType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Black), color = Color.White)
            }
        }
    }
}

/** The rising sound when a running boost's multiplier grows, the falling one when it runs out (while this screen shows). */
@Composable
private fun BoostSounds(vm: AppViewModel, mult: Int) {
    var last by remember { mutableIntStateOf(mult) }
    LaunchedEffect(mult) {
        when {
            mult == 0 && last > 0 -> vm.cue(Cue.BOOST_END)
            mult > last && last > 0 -> vm.cue(Cue.BOOST_UP)
        }
        last = mult
    }
}

/**
 * The lesson's progress bar while a boost runs, instead of a badge: it fills in the boost's orange, a band of light runs along it,
 * sparks twinkle across it and a soft glow pulses round it. It all fades back when the boost ends, with the falling sound.
 */
@Composable
fun BoostTint(vm: AppViewModel, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val running = vm.boostState(ticking(vm)).active
    BoostSounds(vm, running?.boost?.mult ?: 0)
    val on by animateFloatAsState(if (running != null) 1f else 0f, tween(Motion.LONG), label = "boost")
    val c = LocalSoft.current
    val label = running?.let { stringResource(R.string.boost_a11y, it.boost.mult, timeOfDay(it.endsAt)) }
    val t = if (LocalReduceMotion.current || running == null) null
        else rememberInfiniteTransition(label = "bar").animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "t")
    // The empty part turns light amber too, so the bar changes from the first question.
    CompositionLocalProvider(LocalSoft provides if (running != null) c.copy(accent = BoostAmber, inset = Color(0xFFFFE7BF), line = BoostAmber.copy(alpha = .6f)) else c) {
        Box(modifier
            .semantics { if (label != null) stateDescription = label }
            .drawBehind { // the glow, pulsing round the bar
                if (on <= 0f) return@drawBehind
                val pulse = t?.let { .5f + .5f * sin(it.value * 4 * PI.toFloat()) } ?: .5f
                val g = (2 + 3 * pulse).dp.toPx()
                drawRoundRect(BoostAmber.copy(alpha = on * (.15f + .2f * pulse)), Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(size.height / 2 + g))
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val p = t?.value ?: return@drawWithContent
                val w = size.width
                val x = -w * .3f + p * w * 1.6f // a band of light running along, only where the bar is drawn
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .6f * on), Color.Transparent), x, x + w * .22f), blendMode = BlendMode.SrcAtop)
                for (i in 0 until 5) { // sparks twinkling across
                    val u = (p * (1 + i * .15f) + i / 5f) % 1f
                    spark(Offset(u * w, size.height / 2), size.height * .55f * sin(u * PI.toFloat()), (if (i % 2 == 0) Color.White else BoostDeep).copy(alpha = on), blend = BlendMode.SrcAtop)
                }
            }) { content() }
    }
}
