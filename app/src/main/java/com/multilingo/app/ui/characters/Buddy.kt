package com.multilingo.app.ui.characters

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.multilingo.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Kami, the approved Concept B (big-eyed buddy): the drawing, moods and motions of debug/KamiConcepts.kt,
 * except that a raised arm is longer and drawn in front of the head, so a wave is visible (owner approval, 2026-11-29).
 * The older Kami in Stickman.kt stays until the screens that use it are redesigned.
 */

enum class BuddyMood { HAPPY, ENCOURAGING, CURIOUS, CONFUSED }

/** Kami's pose: whole-body bob and squash, head tilt, gaze, eyelids, two arms and a tail wag. */
data class BuddyPose(
    val bob: Float = 0f,
    /** > 0 squashes (wider, shorter), < 0 stretches. */
    val squash: Float = 0f,
    val headTilt: Float = 0f,
    /** Pupil direction, -1..1. */
    val lookX: Float = 0f, val lookY: Float = 0f,
    /** Eyelid closure, 0 open … 1 closed. */
    val lid: Float = 0f,
    /** Arm angle from straight down, outward positive. */
    val armL: Float = 28f, val armR: Float = 28f,
    val tail: Float = 0f,
)

enum class BuddyAnim(val period: Float) {
    IDLE(3.6f), WAVE(1.2f), CHEER(1.2f), DANCE(1.6f), THINK(3.2f);

    fun at(t: Float): BuddyPose {
        val x = ((t % period) + period) % period / period   // 0..1 within the loop
        val p = 2 * PI.toFloat() * x
        return when (this) {
            // Breathing, a slow look around, an easy head sway, a tail that trails the body, and blinks.
            IDLE -> {
                val breath = (1 - cos(p)) / 2
                BuddyPose(
                    bob = 0.6f * breath, squash = 0.025f * (0.5f - breath),
                    headTilt = 4f * sin(p + 0.6f),
                    lookX = 0.75f * sin(p), lookY = 0.25f * sin(2 * p),
                    lid = blinks(x * period, listOf(1.0f, 2.85f, 3.1f)),
                    armL = 26f + 4f * breath, armR = 26f + 4f * breath,
                    tail = 8f * sin(p - 0.9f),
                )
            }
            // Big, friendly wave: the arm sways twice per loop, the body bounces with it, head and tail follow late.
            WAVE -> BuddyPose(
                bob = 0.8f * (1 - cos(2 * p)) / 2,
                headTilt = -7f + 3f * sin(2 * p - 0.9f),
                lookX = 0.35f, lid = blinks(x * period, listOf(0.9f)),
                armL = 125f + 22f * sin(2 * p), armR = 24f, // the side without the tail
                tail = 12f * sin(2 * p - 1.2f),
            )
            // Cheer: crouch (anticipation), jump with arms up and a stretch, squash on landing, settle.
            CHEER -> {
                val crouch = bump(x, 0f, 0.16f)
                val air = if (x in 0.14f..0.62f) sin(PI.toFloat() * (x - 0.14f) / 0.48f) else 0f
                val land = bump(x, 0.6f, 0.82f)
                BuddyPose(
                    bob = 7f * air,
                    squash = 0.12f * crouch - 0.08f * air + 0.1f * land,
                    headTilt = 3f * sin(p),
                    lookY = 0.5f * air,
                    armL = 112f + 26f * air + 8f * sin(2 * p), armR = 112f + 26f * air + 8f * sin(2 * p + 0.5f),
                    tail = 18f * air - 8f * land,
                )
            }
            // A little dance for the biggest moments: two bounces a loop (squash on each beat, stretch in between), the arms take
            // turns going up, the head and eyes sway from side to side and the tail swings a beat behind.
            DANCE -> {
                val hop = kotlin.math.abs(sin(2 * p))
                BuddyPose(
                    bob = 2.6f * hop, squash = 0.07f * (1 - hop) - 0.03f,
                    headTilt = 10f * sin(p), lookX = 0.6f * sin(p), lookY = 0.2f,
                    lid = blinks(x * period, listOf(0.7f)),
                    armL = 60f + 70f * maxOf(0f, sin(p)), armR = 60f + 70f * maxOf(0f, -sin(p)),
                    tail = 20f * sin(p - 0.8f),
                )
            }
            // Thinking: the head tilted, eyes up and to the side, lids a little lowered, one arm up near the chin, tapping slowly.
            THINK -> {
                val breath = (1 - cos(p)) / 2
                BuddyPose(
                    bob = 0.4f * breath, headTilt = 10f + 2f * sin(p),
                    lookX = 0.55f + 0.15f * sin(p), lookY = 0.6f,
                    lid = maxOf(0.2f, blinks(x * period, listOf(1.6f))),
                    armL = 26f + 3f * breath, armR = 72f + 6f * sin(2 * p),
                    tail = 6f * sin(p - 0.9f),
                )
            }
        }
    }

    val still: BuddyPose get() = when (this) {
        IDLE -> BuddyPose()
        WAVE -> BuddyPose(headTilt = -7f, armL = 128f, lookX = 0.35f)
        CHEER -> BuddyPose(armL = 136f, armR = 136f, bob = 3f)
        DANCE -> BuddyPose(armL = 130f, armR = 60f, headTilt = 8f, lookX = 0.5f)
        THINK -> BuddyPose(headTilt = 10f, lookX = 0.55f, lookY = 0.6f, lid = 0.2f, armR = 72f)
    }
}

/** Smooth 0→1→0 bump between [a] and [b]. */
private fun bump(x: Float, a: Float, b: Float): Float = if (x <= a || x >= b) 0f else sin(PI.toFloat() * (x - a) / (b - a)).let { it * it }

/** Eyelid closure from blinks starting at the given times (seconds), each 0.16 s, closing and opening smoothly. */
private fun blinks(t: Float, at: List<Float>): Float = at.maxOf { s -> bump(t, s, s + 0.16f) }

private val Ink = Color(0xFF2B2F36)
private val Blush = Color(0x59FF7A8A)

private fun moodColor(m: BuddyMood) = when (m) {
    BuddyMood.HAPPY -> Color(0xFF7A5BE0)
    BuddyMood.ENCOURAGING -> Color(0xFF2FA7A0)
    BuddyMood.CURIOUS -> Color(0xFF4F7BEA)
    BuddyMood.CONFUSED -> Color(0xFF9C86D9)
}

/** Rig units, y up from the ground. */
private class BuddyRig(val u: Float, val g: Offset) {
    fun p(x: Float, y: Float) = Offset(g.x + x * u, g.y - y * u)
}

private fun spiral(k: BuddyRig, root: Offset, centre: Offset, r0: Float, turns: Double): Path = Path().apply {
    moveTo(root.x, root.y)
    var a = 0.0
    while (a <= turns * 2 * PI) {
        val r = (r0 * (1 - 0.78 * a / (turns * 2 * PI))).toFloat() * k.u
        lineTo(centre.x + (cos(a + PI) * r).toFloat(), centre.y - (sin(a + PI) * r).toFloat())
        a += 0.15
    }
}

private fun DrawScope.limb(from: Offset, angle: Float, len: Float, side: Float, k: BuddyRig, w: Float, color: Color, outline: Boolean) {
    val a = Math.toRadians(angle.toDouble())
    val to = from + Offset((side * sin(a)).toFloat() * len * k.u, cos(a).toFloat() * len * k.u)
    if (outline) { drawLine(Ink, from, to, w * k.u + 2.8f * k.u, StrokeCap.Round) }
    drawLine(color, from, to, w * k.u, StrokeCap.Round)
}

/** An eye: optional ring, white, pupil that follows the gaze, and a lid that closes from the top. */
private fun DrawScope.eye(c: Offset, ring: Float, white: Float, pupil: Float, ringColor: Color?, pose: BuddyPose, lidColor: Color,
                          k: BuddyRig, mood: BuddyMood, wink: Boolean = false, outline: Boolean = true) {
    val u = k.u
    if (ringColor != null) {
        if (outline) drawCircle(Ink, (ring + 0.7f) * u, c)
        drawCircle(ringColor, ring * u, c)
    }
    if (wink) {   // happy closed eye: an upward arc
        drawCircle(lidColor, white * u, c)
        drawArc(Ink, 200f, 140f, false, Offset(c.x - white * 0.7f * u, c.y - white * 0.25f * u), Size(white * 1.4f * u, white * 1.1f * u),
            style = Stroke(1.3f * u, cap = StrokeCap.Round))
        return
    }
    drawCircle(Color.White, white * u, c)
    val look = when (mood) { BuddyMood.CURIOUS -> Offset(0.5f, 0.6f); BuddyMood.CONFUSED -> Offset(-0.6f, 0.3f); else -> Offset(pose.lookX, pose.lookY) }
    val pr = pupil * (if (mood == BuddyMood.CURIOUS) 1.15f else 1f)
    val pc = c + Offset(look.x * (white - pr) * 0.75f * u, -look.y * (white - pr) * 0.75f * u)
    drawCircle(Ink, pr * u, pc)
    drawCircle(Color.White, pr * 0.35f * u, pc + Offset(-pr * 0.35f * u, -pr * 0.35f * u))
    if (pose.lid > 0.01f) clipPath(Path().apply { addOval(Rect(c, white * u)) }) {
        val h = 2 * white * u * pose.lid
        drawRect(lidColor, Offset(c.x - white * u, c.y - white * u), Size(2 * white * u, h))
        drawLine(Ink, Offset(c.x - white * u, c.y - white * u + h), Offset(c.x + white * u, c.y - white * u + h), 1.1f * u)
    }
}

private fun DrawScope.mouth(c: Offset, w: Float, mood: BuddyMood, k: BuddyRig) {
    val u = k.u
    val path = Path()
    when (mood) {
        BuddyMood.HAPPY -> {
            path.moveTo(c.x - w * u, c.y - 0.5f * u); path.lineTo(c.x + w * u, c.y - 0.5f * u)
            path.quadraticTo(c.x, c.y + w * 1.3f * u, c.x - w * u, c.y - 0.5f * u); path.close()
            drawPath(path, Ink)
            drawOval(Color(0xFFE86A7A), Offset(c.x - w * 0.45f * u, c.y + w * 0.35f * u), Size(w * 0.9f * u, w * 0.4f * u))
        }
        BuddyMood.ENCOURAGING -> {
            path.moveTo(c.x - w * u, c.y); path.quadraticTo(c.x, c.y + w * 0.9f * u, c.x + w * u, c.y)
            drawPath(path, Ink, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        }
        BuddyMood.CURIOUS -> drawOval(Ink, Offset(c.x - w * 0.3f * u, c.y - w * 0.15f * u), Size(w * 0.6f * u, w * 0.7f * u))
        BuddyMood.CONFUSED -> {
            path.moveTo(c.x - w * u, c.y + 0.3f * u)
            path.cubicTo(c.x - w * 0.4f * u, c.y - w * 0.5f * u, c.x + w * 0.4f * u, c.y + w * 0.6f * u, c.x + w * u, c.y - 0.3f * u)
            drawPath(path, Ink, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        }
    }
}

/** Brows (or none) for a mood above an eye at [c]; [side] -1 left, 1 right. */
private fun DrawScope.brow(c: Offset, r: Float, side: Float, mood: BuddyMood, k: BuddyRig) {
    val u = k.u
    val (inner, outer) = when (mood) {
        BuddyMood.HAPPY -> return
        BuddyMood.ENCOURAGING -> -0.6f to -0.6f
        BuddyMood.CURIOUS -> if (side > 0) -1.8f to -2.4f else 0f to 0f
        BuddyMood.CONFUSED -> if (side > 0) -2f to 0.2f else 0.6f to -1.2f
    }
    val y = c.y - (r + 1.8f) * u
    drawLine(Ink, Offset(c.x - side * r * 0.6f * u, y + inner * u), Offset(c.x + side * r * 0.7f * u, y + outer * u), 1.3f * u, StrokeCap.Round)
}

private fun DrawScope.bigEyes(pose: BuddyPose, mood: BuddyMood, k: BuddyRig) {
    val u = k.u
    fun b(x: Float, y: Float) = k.p(x, y + pose.bob)
    val ow = 1.4f * u
    val body = moodColor(mood)
    val light = lerp(body, Color.White, 0.55f)
    val tailRoot = b(7f, 6f)
    val tail = spiral(k, tailRoot, b(16f, 12f), 7.5f, 1.05)
    rotate(pose.tail, tailRoot) {
        drawPath(tail, Ink, style = Stroke(3.6f * u + 2 * ow, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(tail, body, style = Stroke(3.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    listOf(-5f, 5f).forEach { x -> drawOval(Ink, b(x - 3.4f, 3.4f), Size(6.8f * u, 4.2f * u)); drawOval(body, b(x - 2.8f, 2.8f), Size(5.6f * u, 3f * u)) }
    val c = b(0f, 10.5f)
    drawCircle(Ink, 10f * u + ow, c); drawCircle(body, 10f * u, c)
    drawOval(light, b(-6f, 15f), Size(12f * u, 12f * u))
    val arms = listOf(-1f to buddyArm(pose.armL), 1f to buddyArm(pose.armR))
    fun arm(side: Float, a: BuddyArm) {
        limb(b(side * a.x, a.y), a.angle, a.length, side, k, 3.6f, body, true)
        if (a.raised > 0f) b(side * a.handX, a.handY).let { drawCircle(Ink, 2.3f * u + ow * a.raised, it); drawCircle(body, 2.3f * u, it) }
    }
    arms.filter { it.second.raised < 0.5f }.forEach { (s, a) -> arm(s, a) }
    rotate(pose.headTilt, b(0f, 18f)) {
        // casque: three soft bumps on top, the chameleon cue
        listOf(-6f to 43f, 0f to 46f, 6f to 43f).forEach { (x, y) -> drawCircle(Ink, 3.6f * u + ow, b(x, y)); drawCircle(body, 3.6f * u, b(x, y)) }
        val h = b(0f, 30f)
        drawCircle(Ink, 15f * u + ow, h); drawCircle(body, 15f * u, h)
        listOf(-1f, 1f).forEach { s -> drawCircle(body, 3.6f * u, b(s * 6f, 43f)) }
        val ring = lerp(body, Ink, 0.25f)
        listOf(-1f to b(-6.5f, 31f), 1f to b(6.5f, 31f)).forEach { (s, e) ->
            eye(e, 7f, 5.8f, 2.8f, ring, pose, body, k, mood, wink = mood == BuddyMood.ENCOURAGING && s > 0)
            brow(e, 7f, s, mood, k)
        }
        if (mood == BuddyMood.HAPPY || mood == BuddyMood.ENCOURAGING) listOf(-10.5f, 10.5f).forEach { drawCircle(Blush, 2.2f * u, b(it, 23.5f)) }
        mouth(b(0f, 22f), 3.4f, mood, k)
    }
    arms.filter { it.second.raised >= 0.5f }.forEach { (s, a) -> arm(s, a) } // raised arms in front of the head
}

/** One arm in rig units on the positive side. Hanging arms are as in the concept; raising one lengthens it. */
internal class BuddyArm(val angle: Float, val raised: Float) {
    val x = 8f + 2f * raised
    val y = 14f - raised
    val length = 8f + 6f * raised
    val handX = x + sin(Math.toRadians(angle.toDouble())).toFloat() * length
    val handY = y - cos(Math.toRadians(angle.toDouble())).toFloat() * length
}

internal fun buddyArm(angle: Float) = BuddyArm(angle, ((angle - 60f) / 40f).coerceIn(0f, 1f))

/** One frame of Kami in [pose]: for frame strips and previews. */
@Composable
fun BuddyFrame(modifier: Modifier = Modifier, mood: BuddyMood = BuddyMood.HAPPY, pose: BuddyPose = BuddyPose()) {
    val name = stringResource(R.string.kami_name)
    Canvas(modifier.semantics { contentDescription = name }) {
        val u = min(size.height / 58f, size.width / 56f)
        val rig = BuddyRig(u, Offset(size.width / 2, size.height - 2 * u))
        scale(1f + pose.squash, 1f - pose.squash, rig.p(0f, 0f)) { bigEyes(pose, mood, rig) }
    }
}

/** Kami, full body. [anim] plays while [playing]; otherwise its resting pose is shown. Redraws only, never recomposes. */
@Composable
fun Buddy(modifier: Modifier = Modifier, mood: BuddyMood = BuddyMood.HAPPY, anim: BuddyAnim = BuddyAnim.IDLE, playing: Boolean = false) {
    val clock = animationClock(playing)
    val name = stringResource(R.string.kami_name)
    Canvas(modifier.semantics { contentDescription = name }.graphicsLayer()) { // redraws alone while it moves
        val u = min(size.height / 58f, size.width / 56f)
        val pose = if (playing) anim.at(clock.value) else anim.still
        val rig = BuddyRig(u, Offset(size.width / 2, size.height - 2 * u))
        scale(1f + pose.squash, 1f - pose.squash, rig.p(0f, 0f)) { bigEyes(pose, mood, rig) }
    }
}
