package com.multilingo.app.debug

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.characters.animationClock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * Kami redesign: three concepts for owner review (debug builds only). The chosen one moves to
 * ui/characters after approval. All three share one small pose model and three animations; each concept
 * only has its own drawing. Moods: happy, encouraging, curious, confused.
 */

enum class KamiConcept(val title: String, val note: String) {
    CLASSIC("A · Classic chameleon", "Simplified current Kami: 3/4 view, violet and teal, apricot crest, two big eyes"),
    BIG_EYES("B · Big-eyed buddy", "Front-facing, large head and eyes for clear expressions; colour shifts with mood"),
    MINIMAL("C · Minimal mark", "Flat, no outline, app blue; one big eye and a spiral tail; reads like an app icon"),
}

enum class KamiMood { HAPPY, ENCOURAGING, CURIOUS, CONFUSED }

/** Kami's pose: whole-body bob and squash, head tilt, gaze, eyelids, two arms and a tail wag. */
data class KamiPose(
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

enum class KamiAnim(val period: Float) {
    IDLE(3.6f), WAVE(1.2f), CHEER(1.2f);

    fun at(t: Float): KamiPose {
        val x = ((t % period) + period) % period / period   // 0..1 within the loop
        val p = 2 * PI.toFloat() * x
        return when (this) {
            // Breathing, a slow look around, an easy head sway, a tail that trails the body, and blinks.
            IDLE -> {
                val breath = (1 - cos(p)) / 2
                KamiPose(
                    bob = 0.6f * breath, squash = 0.025f * (0.5f - breath),
                    headTilt = 4f * sin(p + 0.6f),
                    lookX = 0.75f * sin(p), lookY = 0.25f * sin(2 * p),
                    lid = blinks(x * period, listOf(1.0f, 2.85f, 3.1f)),
                    armL = 26f + 4f * breath, armR = 26f + 4f * breath,
                    tail = 8f * sin(p - 0.9f),
                )
            }
            // Big, friendly wave: the arm sways twice per loop, the body bounces with it, head and tail follow late.
            WAVE -> KamiPose(
                bob = 0.8f * (1 - cos(2 * p)) / 2,
                headTilt = -7f + 3f * sin(2 * p - 0.9f),
                lookX = 0.35f, lid = blinks(x * period, listOf(0.9f)),
                armL = 24f, armR = 150f + 22f * sin(2 * p),
                tail = 12f * sin(2 * p - 1.2f),
            )
            // Cheer: crouch (anticipation), jump with arms up and a stretch, squash on landing, settle.
            CHEER -> {
                val crouch = bump(x, 0f, 0.16f)
                val air = if (x in 0.14f..0.62f) sin(PI.toFloat() * (x - 0.14f) / 0.48f) else 0f
                val land = bump(x, 0.6f, 0.82f)
                KamiPose(
                    bob = 7f * air,
                    squash = 0.12f * crouch - 0.08f * air + 0.1f * land,
                    headTilt = 3f * sin(p),
                    lookY = 0.5f * air,
                    armL = 120f + 45f * air + 10f * sin(2 * p), armR = 120f + 45f * air + 10f * sin(2 * p + 0.5f),
                    tail = 18f * air - 8f * land,
                )
            }
        }
    }

    val still: KamiPose get() = when (this) {
        IDLE -> KamiPose()
        WAVE -> KamiPose(headTilt = -7f, armR = 150f, lookX = 0.35f)
        CHEER -> KamiPose(armL = 160f, armR = 160f, bob = 3f)
    }
}

/** Smooth 0→1→0 bump between [a] and [b]. */
private fun bump(x: Float, a: Float, b: Float): Float = if (x <= a || x >= b) 0f else sin(PI.toFloat() * (x - a) / (b - a)).let { it * it }

/** Eyelid closure from blinks starting at the given times (seconds), each 0.16 s, closing and opening smoothly. */
private fun blinks(t: Float, at: List<Float>): Float = at.maxOf { s -> bump(t, s, s + 0.16f) }

// ------------------------------------------------------------------------------------------------
// Drawing

private val Ink = Color(0xFF2B2F36)
private val Violet = Color(0xFF7A5BE0)
private val Teal = Color(0xFF3CC0B4)
private val Apricot = Color(0xFFFFA45C)
private val Blush = Color(0x59FF7A8A)
private val Brand = Color(0xFF3B6FE0)
private val BrandLight = Color(0xFFDCE7FF)

private fun moodColor(m: KamiMood) = when (m) {
    KamiMood.HAPPY -> Violet
    KamiMood.ENCOURAGING -> Color(0xFF2FA7A0)
    KamiMood.CURIOUS -> Color(0xFF4F7BEA)
    KamiMood.CONFUSED -> Color(0xFF9C86D9)
}

/** Rig units, y up from the ground. */
private class K(val u: Float, val g: Offset) {
    fun p(x: Float, y: Float) = Offset(g.x + x * u, g.y - y * u)
}

/** Full-body concept. [units] is the vertical rig units the box shows (116 = same scale as the people). */
@Composable
fun KamiConceptFigure(concept: KamiConcept, modifier: Modifier = Modifier, mood: KamiMood = KamiMood.HAPPY, anim: KamiAnim? = null,
                      frozen: Float? = null, units: Float = 58f, still: KamiPose? = null) {
    val clock = animationClock(anim != null, frozen) // read while drawing: no recomposition per frame
    Canvas(modifier) {
        val pose = anim?.at(clock.value) ?: still ?: KamiPose()
        val u = min(size.height / units, size.width / 56f)
        drawConcept(concept, pose, mood, K(u, Offset(size.width / 2, size.height - 2 * u)))
    }
}

/** Round head avatar for a concept, to judge recognisability at small sizes. */
@Composable
fun KamiConceptAvatar(concept: KamiConcept, size: Dp, mood: KamiMood = KamiMood.HAPPY, background: Color) {
    Box(Modifier.size(size).clip(CircleShape).background(background)) {
        Canvas(Modifier.fillMaxSize()) {
            val (span, hx, hy) = when (concept) {
                KamiConcept.CLASSIC -> Triple(34f, 3f, 32f)
                KamiConcept.BIG_EYES -> Triple(38f, 0f, 31f)
                KamiConcept.MINIMAL -> Triple(32f, 3f, 26f)
            }
            val u = this.size.height / span
            drawConcept(concept, KamiPose(), mood, K(u, Offset(this.size.width / 2 - hx * u, this.size.height / 2 + hy * u)))
        }
    }
}

private fun DrawScope.drawConcept(c: KamiConcept, pose: KamiPose, mood: KamiMood, k: K) {
    val pivot = k.p(0f, 0f)
    scale(1f + pose.squash, 1f - pose.squash, pivot) {
        when (c) {
            KamiConcept.CLASSIC -> classic(pose, mood, k)
            KamiConcept.BIG_EYES -> bigEyes(pose, mood, k)
            KamiConcept.MINIMAL -> minimal(pose, mood, k)
        }
    }
}

private fun spiral(k: K, root: Offset, centre: Offset, r0: Float, turns: Double): Path = Path().apply {
    moveTo(root.x, root.y)
    var a = 0.0
    while (a <= turns * 2 * PI) {
        val r = (r0 * (1 - 0.78 * a / (turns * 2 * PI))).toFloat() * k.u
        lineTo(centre.x + (cos(a + PI) * r).toFloat(), centre.y - (sin(a + PI) * r).toFloat())
        a += 0.15
    }
}

private fun DrawScope.limb(from: Offset, angle: Float, len: Float, side: Float, k: K, w: Float, color: Color, outline: Boolean) {
    val a = Math.toRadians(angle.toDouble())
    val to = from + Offset((side * sin(a)).toFloat() * len * k.u, cos(a).toFloat() * len * k.u)
    if (outline) { drawLine(Ink, from, to, w * k.u + 2.8f * k.u, StrokeCap.Round) }
    drawLine(color, from, to, w * k.u, StrokeCap.Round)
}

/** An eye: optional ring, white, pupil that follows the gaze, and a lid that closes from the top. */
private fun DrawScope.eye(c: Offset, ring: Float, white: Float, pupil: Float, ringColor: Color?, pose: KamiPose, lidColor: Color,
                          k: K, mood: KamiMood, wink: Boolean = false, outline: Boolean = true) {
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
    val look = when (mood) { KamiMood.CURIOUS -> Offset(0.5f, 0.6f); KamiMood.CONFUSED -> Offset(-0.6f, 0.3f); else -> Offset(pose.lookX, pose.lookY) }
    val pr = pupil * (if (mood == KamiMood.CURIOUS) 1.15f else 1f)
    val pc = c + Offset(look.x * (white - pr) * 0.75f * u, -look.y * (white - pr) * 0.75f * u)
    drawCircle(Ink, pr * u, pc)
    drawCircle(Color.White, pr * 0.35f * u, pc + Offset(-pr * 0.35f * u, -pr * 0.35f * u))
    if (pose.lid > 0.01f) clipPath(Path().apply { addOval(Rect(c, white * u)) }) {
        val h = 2 * white * u * pose.lid
        drawRect(lidColor, Offset(c.x - white * u, c.y - white * u), Size(2 * white * u, h))
        drawLine(Ink, Offset(c.x - white * u, c.y - white * u + h), Offset(c.x + white * u, c.y - white * u + h), 1.1f * u)
    }
}

private fun DrawScope.mouth(c: Offset, w: Float, mood: KamiMood, k: K) {
    val u = k.u
    val path = Path()
    when (mood) {
        KamiMood.HAPPY -> {
            path.moveTo(c.x - w * u, c.y - 0.5f * u); path.lineTo(c.x + w * u, c.y - 0.5f * u)
            path.quadraticTo(c.x, c.y + w * 1.3f * u, c.x - w * u, c.y - 0.5f * u); path.close()
            drawPath(path, Ink)
            drawOval(Color(0xFFE86A7A), Offset(c.x - w * 0.45f * u, c.y + w * 0.35f * u), Size(w * 0.9f * u, w * 0.4f * u))
        }
        KamiMood.ENCOURAGING -> {
            path.moveTo(c.x - w * u, c.y); path.quadraticTo(c.x, c.y + w * 0.9f * u, c.x + w * u, c.y)
            drawPath(path, Ink, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        }
        KamiMood.CURIOUS -> drawOval(Ink, Offset(c.x - w * 0.3f * u, c.y - w * 0.15f * u), Size(w * 0.6f * u, w * 0.7f * u))
        KamiMood.CONFUSED -> {
            path.moveTo(c.x - w * u, c.y + 0.3f * u)
            path.cubicTo(c.x - w * 0.4f * u, c.y - w * 0.5f * u, c.x + w * 0.4f * u, c.y + w * 0.6f * u, c.x + w * u, c.y - 0.3f * u)
            drawPath(path, Ink, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        }
    }
}

/** Brows (or none) for a mood above an eye at [c]; [side] -1 left, 1 right. */
private fun DrawScope.brow(c: Offset, r: Float, side: Float, mood: KamiMood, k: K) {
    val u = k.u
    val (inner, outer) = when (mood) {
        KamiMood.HAPPY -> return
        KamiMood.ENCOURAGING -> -0.6f to -0.6f
        KamiMood.CURIOUS -> if (side > 0) -1.8f to -2.4f else 0f to 0f
        KamiMood.CONFUSED -> if (side > 0) -2f to 0.2f else 0.6f to -1.2f
    }
    val y = c.y - (r + 1.8f) * u
    drawLine(Ink, Offset(c.x - side * r * 0.6f * u, y + inner * u), Offset(c.x + side * r * 0.7f * u, y + outer * u), 1.3f * u, StrokeCap.Round)
}

// A · Classic chameleon (3/4 view, facing right)
private fun DrawScope.classic(pose: KamiPose, mood: KamiMood, k: K) {
    val u = k.u
    fun b(x: Float, y: Float) = k.p(x, y + pose.bob)
    val ow = 1.4f * u
    val tailRoot = b(-9f, 9f)
    val tail = spiral(k, tailRoot, b(-18f, 14f), 9f, 1.05)
    rotate(pose.tail, tailRoot) {
        drawPath(tail, Ink, style = Stroke(3.8f * u + 2 * ow, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(tail, Violet, style = Stroke(3.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    listOf(-6f, 6f).forEach { x -> drawOval(Ink, b(x - 3.6f, 3.4f), Size(7.2f * u, 4.2f * u)); drawOval(Violet, b(x - 3f, 2.8f), Size(6f * u, 3f * u)) }
    val body = Rect(b(-12f, 23f), b(12f, 1.5f))
    drawOval(Ink, body.topLeft - Offset(ow, ow), Size(body.width + 2 * ow, body.height + 2 * ow))
    drawOval(Violet, body.topLeft, body.size)
    drawOval(Teal, b(-3.5f, 18f), Size(13f * u, 15f * u))
    limb(b(-6f, 15f), pose.armL, 8f, -1f, k, 3.6f, Violet, true)
    rotate(pose.headTilt, b(3f, 21f)) {
        val crest = Path().apply { val a = b(-8f, 31f); moveTo(a.x, a.y); val c1 = b(-9f, 44f); val e = b(-2f, 45f); quadraticTo(c1.x, c1.y, e.x, e.y); val c2 = b(4f, 45f); val f = b(6f, 40f); quadraticTo(c2.x, c2.y, f.x, f.y); close() }
        drawPath(crest, Ink, style = Stroke(2 * ow, join = StrokeJoin.Round)); drawPath(crest, Apricot)
        val h = b(4f, 30f)
        drawCircle(Ink, 12f * u + ow, h); drawCircle(Violet, 12f * u, h)
        clipPath(Path().apply { addOval(Rect(h, 12f * u)) }) { drawOval(Teal, Offset(h.x - 8f * u, h.y + 3.5f * u), Size(18f * u, 12f * u)) }
        listOf(-1f to b(-0.5f, 31f), 1f to b(8.5f, 31f)).forEach { (s, c) ->
            eye(c, 5.2f, 3.9f, 1.9f, Teal, pose, Violet, k, mood, wink = mood == KamiMood.ENCOURAGING && s > 0)
            brow(c, 5.2f, s, mood, k)
        }
        if (mood == KamiMood.HAPPY || mood == KamiMood.ENCOURAGING) listOf(-4f, 13f).forEach { drawCircle(Blush, 1.8f * u, b(it, 25.5f)) }
        mouth(b(5f, 23.5f), 3f, mood, k)
    }
    limb(b(8f, 15f), pose.armR, 8f, 1f, k, 3.6f, Violet, true)
}

// B · Big-eyed buddy (front view, colour follows mood)
private fun DrawScope.bigEyes(pose: KamiPose, mood: KamiMood, k: K) {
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
    limb(b(-8f, 14f), pose.armL, 8f, -1f, k, 3.6f, body, true)
    limb(b(8f, 14f), pose.armR, 8f, 1f, k, 3.6f, body, true)
    rotate(pose.headTilt, b(0f, 18f)) {
        // casque: three soft bumps on top, the chameleon cue
        listOf(-6f to 43f, 0f to 46f, 6f to 43f).forEach { (x, y) -> drawCircle(Ink, 3.6f * u + ow, b(x, y)); drawCircle(body, 3.6f * u, b(x, y)) }
        val h = b(0f, 30f)
        drawCircle(Ink, 15f * u + ow, h); drawCircle(body, 15f * u, h)
        listOf(-1f, 1f).forEach { s -> drawCircle(body, 3.6f * u, b(s * 6f, 43f)) }
        val ring = lerp(body, Ink, 0.25f)
        listOf(-1f to b(-6.5f, 31f), 1f to b(6.5f, 31f)).forEach { (s, e) ->
            eye(e, 7f, 5.8f, 2.8f, ring, pose, body, k, mood, wink = mood == KamiMood.ENCOURAGING && s > 0)
            brow(e, 7f, s, mood, k)
        }
        if (mood == KamiMood.HAPPY || mood == KamiMood.ENCOURAGING) listOf(-10.5f, 10.5f).forEach { drawCircle(Blush, 2.2f * u, b(it, 23.5f)) }
        mouth(b(0f, 22f), 3.4f, mood, k)
    }
}

// C · Minimal mark (flat profile, no outlines)
private fun DrawScope.minimal(pose: KamiPose, mood: KamiMood, k: K) {
    val u = k.u
    fun b(x: Float, y: Float) = k.p(x, y + pose.bob)
    val dark = lerp(Brand, Ink, 0.3f)
    val tailRoot = b(-8f, 8f)
    rotate(pose.tail, tailRoot) { drawPath(spiral(k, tailRoot, b(-16f, 13f), 8.5f, 1.05), Brand, style = Stroke(4.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    limb(b(-3f, 13f), pose.armL, 8f, -1f, k, 4f, dark, false)
    listOf(-5f, 5f).forEach { x -> drawRoundRect(dark, b(x - 3f, 3f), Size(6f * u, 3f * u), androidx.compose.ui.geometry.CornerRadius(1.5f * u)) }
    drawRoundRect(Brand, b(-11f, 22f), Size(22f * u, 21f * u), androidx.compose.ui.geometry.CornerRadius(10.5f * u))
    drawOval(BrandLight, b(-4f, 15f), Size(13f * u, 13f * u))
    rotate(pose.headTilt, b(2f, 20f)) {
        // casque: the chameleon's helmet crest, sweeping back from the crown
        val casque = Path().apply { val a = b(-7f, 26f); moveTo(a.x, a.y); val c1 = b(-9f, 41f); val e = b(-1f, 41f); quadraticTo(c1.x, c1.y, e.x, e.y); val f = b(6f, 37f); lineTo(f.x, f.y); close() }
        drawPath(casque, dark)
        val h = b(3f, 27f)
        drawCircle(Brand, 11.5f * u, h)
        val e = b(6f, 29f)
        eye(e, 6.5f, 5f, 2.4f, Apricot, pose, Brand, k, mood, wink = mood == KamiMood.ENCOURAGING, outline = false)
        brow(e, 6.5f, 1f, mood, k)
        if (mood != KamiMood.CONFUSED) drawCircle(Apricot.copy(alpha = 0.55f), 1.8f * u, b(10.5f, 22.5f))
        mouth(b(9.5f, 20.5f), 3.2f, mood, k)
    }
    limb(b(5f, 13f), pose.armR, 8f, 1f, k, 4f, Brand, false)
}

