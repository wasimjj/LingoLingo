package com.multilingo.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import com.multilingo.app.R
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import com.multilingo.app.ui.theme.LocalHapticsEnabled
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val CONFETTI_MS = 2600

private class Piece(val angle: Float, val speed: Float, val spin: Float, val size: Float, val color: Int, val round: Boolean)

/**
 * A burst of confetti from the upper middle of the screen, once per [key]. Decoration only: it takes no touches, says nothing
 * to a screen reader, and is not drawn at all with reduced motion.
 */
@Composable
fun Confetti(amount: Int, key: Any, modifier: Modifier = Modifier) {
    if (amount <= 0 || LocalReduceMotion.current) return
    val c = LocalSoft.current
    val colors = listOf(c.warm, c.done, c.accent, c.guide)
    val pieces = remember(key, amount) {
        val r = Random(key.hashCode())
        List(amount) {
            Piece(angle = (-PI / 2 + (r.nextFloat() - .5f) * 2.4f).toFloat(), speed = .55f + r.nextFloat() * .75f, spin = (r.nextFloat() - .5f) * 720f,
                size = 5f + r.nextFloat() * 6f, color = r.nextInt(colors.size), round = r.nextFloat() < .35f)
        }
    }
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { t.animateTo(1f, tween(CONFETTI_MS, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val secs = p * CONFETTI_MS / 1000f
        val drag = 1.8f
        val flown = (1 - exp(-drag * secs)) / drag // air slows each piece down, then gravity takes over
        val fall = .28f * size.height * secs * secs
        val alpha = if (p > .7f) (1 - p) / .3f else 1f
        val origin = Offset(size.width / 2, size.height * .22f)
        val unit = density
        pieces.forEach { q ->
            val v = q.speed * size.height
            val at = Offset(origin.x + cos(q.angle) * v * flown, origin.y + sin(q.angle) * v * flown + fall)
            val s = q.size * unit
            val col = colors[q.color].copy(alpha = alpha)
            if (q.round) drawCircle(col, s / 2, at)
            else rotate(q.spin * secs, at) { drawRect(col, Offset(at.x - s / 2, at.y - s / 4), Size(s, s / 2)) }
        }
    }
}

/** The streak flame: it starts small and grows into place, then flickers gently. Still with reduced motion. [fill] paints the flame itself. */
@Composable
fun GrowingFlame(tint: Color, modifier: Modifier = Modifier, fill: Brush? = null) {
    val reduce = LocalReduceMotion.current
    val grow = remember { Animatable(if (reduce) 1f else .35f) }
    LaunchedEffect(Unit) { if (!reduce) { delay(300); grow.animateTo(1f, spring(dampingRatio = .45f, stiffness = 180f)) } }
    val flicker = if (reduce) .5f else rememberInfiniteTransition(label = "flame")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "flicker").value
    Box(modifier.drawBehind {
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = .28f * grow.value), Color.Transparent), center, size.minDimension * .75f), size.minDimension * .75f)
    }) {
        Icon(painterResource(R.drawable.ic_flame), null, Modifier.fillMaxSize().graphicsLayer {
            transformOrigin = TransformOrigin(.5f, 1f)
            scaleX = grow.value * (1.02f - .04f * flicker)
            scaleY = grow.value * (.97f + .06f * flicker)
            rotationZ = (flicker - .5f) * 4f
            if (fill != null) compositingStrategy = CompositingStrategy.Offscreen
        }.then(if (fill != null) Modifier.drawWithContent { drawContent(); drawRect(fill, blendMode = BlendMode.SrcAtop) } else Modifier), tint = tint)
    }
}

/**
 * One very light tick for a reward moment (Sparks landing, a lesson or the day's streak done), never for an ordinary tap or answer.
 * Off with the app's haptics setting; the phone's own touch-feedback setting applies too. A single tick, so it cannot overlap audio.
 */
@Composable
fun rewardHaptic(): () -> Unit {
    val view = LocalView.current
    val on = LocalHapticsEnabled.current
    return remember(view, on) {
        { if (on) view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK) }
    }
}
