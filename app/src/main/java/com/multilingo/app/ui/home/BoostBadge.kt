package com.multilingo.app.ui.home

import androidx.compose.animation.AnimatedVisibility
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
import com.multilingo.app.ui.components.BoostLook
import com.multilingo.app.ui.components.BoostNight
import com.multilingo.app.ui.components.boostLook
import androidx.compose.foundation.border
import com.multilingo.app.ui.components.breathe
import com.multilingo.app.ui.theme.LocalReduceMotion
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
    var last by remember { mutableIntStateOf(mult) }
    var shownMult by remember { mutableIntStateOf(mult) } // stays while it shrinks away
    LaunchedEffect(mult) {
        when {
            mult == 0 && last > 0 -> vm.cue(Cue.BOOST_END)
            mult > last && last > 0 -> vm.cue(Cue.BOOST_UP)
        }
        if (mult > 0) shownMult = mult
        last = mult
    }
    AnimatedVisibility(running != null, modifier,
        enter = scaleIn(spring(dampingRatio = .45f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(Motion.QUICK)),
        exit = scaleOut(tween(Motion.LONG, easing = Motion.Exit), targetScale = .3f) + fadeOut(tween(Motion.LONG, easing = Motion.Exit))) {
        val label = running?.let { stringResource(R.string.boost_a11y, it.boost.mult, timeOfDay(it.endsAt)) } ?: ""
        val flash = if (LocalReduceMotion.current) null else rememberInfiniteTransition(label = "flash").animateFloat(1f, 1f,
            infiniteRepeatable(keyframes { durationMillis = 2600; 1f at 2000; 1.28f at 2120 using FastOutSlowInEasing; .92f at 2260; 1.04f at 2380; 1f at 2600 }, RepeatMode.Restart), label = "k")
        Box(Modifier.then(if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = label }, contentAlignment = Alignment.Center) {
            // The padding leaves room for the glow, so it stays inside the badge's own space.
            val look = boostLook
            val shape = if (look == BoostLook.SHIELD) RoundedCornerShape(8.dp) else RoundedCornerShape(50)
            Row(Modifier.padding(5.dp).breathe(true, look.main).clip(shape)
                .then(when (look) {
                    BoostLook.ORB -> Modifier.background(Brush.horizontalGradient(listOf(look.main, look.deep)))
                    BoostLook.SHIELD -> Modifier.background(Brush.verticalGradient(listOf(look.main, look.deep))).border(1.5.dp, Color.White.copy(alpha = .8f), shape)
                    BoostLook.NEON -> Modifier.background(BoostNight).border(1.5.dp, look.main, shape)
                }).padding(start = 5.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(16.dp).graphicsLayer { val k = flash?.value ?: 1f; scaleX = k; scaleY = k; rotationZ = (k - 1) * 40 }, tint = if (look == BoostLook.NEON) look.core else Color.White)
                Text(stringResource(R.string.boost_mult, shownMult), style = SoftType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Black), color = if (look == BoostLook.NEON) look.core else Color.White)
            }
        }
    }
}
