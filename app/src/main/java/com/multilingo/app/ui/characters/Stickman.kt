package com.multilingo.app.ui.characters

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * M3 · WP5 characters. Every human is the same jointed skeleton (see Rig.kt) drawn as flat shapes with a
 * clean outline. Build, height, hair, clothes and accessories are parameters ([Look]); poses are joint
 * angles ([Joints]) and animations are functions of time ([Motion]). Outfits for professions are new
 * parameters, not new artwork. Kami has a small rig of its own in the same visual language.
 */

enum class Build(val shoulder: Float, val waist: Float, val bulge: Float, val limb: Float) {
    SLIM(8.5f, 7.5f, 0f, 5f),
    AVERAGE(10.5f, 10.5f, 1f, 5.5f),
    HEAVY(12.5f, 16f, 4.5f, 6.5f),
}

enum class Hair { PUFF, BOB, SHORT, CROP, MESSY }
enum class Bottom { TROUSERS, SKIRT, SHORTS }
enum class Expression { NEUTRAL, HAPPY, SAD, CONFUSED, THINKING, SURPRISED, ENCOURAGING }

/** Static arm poses (shoulder angle, elbow bend) kept from M2; converted to [Joints] by `Pose.joints`. */
enum class Pose(val left: Pair<Float, Float>, val right: Pair<Float, Float>) {
    IDLE(12f to -4f, 12f to -4f),
    WAVE(12f to -4f, 140f to 25f),
    TALK(12f to -4f, 35f to 75f),
    EXPLAIN(40f to 60f, 40f to 60f),
    THINK(12f to -4f, 70f to 145f),
    CELEBRATE(145f to 15f, 145f to 15f),
}

data class Look(
    val id: String,
    val name: String,
    val build: Build,
    /** Standing height in rig units; adults are about 100. */
    val height: Float,
    val skin: Color,
    val hair: Hair,
    val hairColor: Color,
    val top: Color,
    val bottom: Bottom,
    val bottomColor: Color,
    val shoes: Color = Color(0xFF3A3F47),
    val glasses: Boolean = false,
    val beard: Boolean = false,
    val child: Boolean = false,
)

/** The five base characters (generic: no professions or personalities yet). */
object Cast {
    val tina = Look("tina", "Tina", Build.SLIM, 96f, Color(0xFFA8693F), Hair.PUFF, Color(0xFF231B18),
        top = Color(0xFFE9AE2E), bottom = Bottom.TROUSERS, bottomColor = Color(0xFF3D4F73), glasses = true)
    val sarah = Look("sarah", "Sarah", Build.AVERAGE, 98f, Color(0xFFF5D2B8), Hair.BOB, Color(0xFFE6BF5E),
        top = Color(0xFFF07F6A), bottom = Bottom.SKIRT, bottomColor = Color(0xFF2F3E66))
    val james = Look("james", "James", Build.SLIM, 106f, Color(0xFFF1C7A5), Hair.SHORT, Color(0xFFC65F2A),
        top = Color(0xFF8DB8E8), bottom = Bottom.TROUSERS, bottomColor = Color(0xFF6B7280), beard = true)
    val david = Look("david", "David", Build.HEAVY, 100f, Color(0xFF6E4327), Hair.CROP, Color(0xFFB9BDC4),
        top = Color(0xFF2BA39C), bottom = Bottom.TROUSERS, bottomColor = Color(0xFFCDB68F))
    val lucas = Look("lucas", "Lucas", Build.AVERAGE, 72f, Color(0xFFC99766), Hair.MESSY, Color(0xFF2B2320),
        top = Color(0xFF4DAF7C), bottom = Bottom.SHORTS, bottomColor = Color(0xFF34495E), child = true)
    val all = listOf(tina, sarah, james, david, lucas)
    fun byId(id: String) = all.firstOrNull { it.id == id }
}

private val Outline = Color(0xFF2B2F36)
private val Blush = Color(0x59FF7A8A)

/** Full-body character in a static pose. Stands on the bottom edge, centred, scaled to the box. */
@Composable
fun Stickman(look: Look, modifier: Modifier = Modifier, expression: Expression = Expression.NEUTRAL, pose: Pose = Pose.IDLE,
             widthUnits: Float = 62f) = StickmanFrame(look, modifier, expression, pose.joints, widthUnits = widthUnits)

/**
 * Full-body character playing a shared [motion]. The same motion code drives every body type; only the
 * proportions differ. Shows the motion's key pose when Reduce motion is on. [frozenTime] pins the clock
 * (previews and screenshots).
 */
@Composable
fun AnimatedStickman(look: Look, motion: Motion, modifier: Modifier = Modifier, expression: Expression = Expression.HAPPY,
                     widthUnits: Float = 62f, frozenTime: Float? = null) {
    val playing = animate(frozenTime)
    val clock = animationClock(playing, frozenTime)
    val style = remember(look) { MotionStyle.of(look) }
    Canvas(modifier.semantics { contentDescription = look.name }) {
        val u = minOf(size.height / 116f, size.width / widthUnits)
        val t = if (playing) clock.value else 0f
        drawFigure(look, expression, if (playing) motion.at(t, style) else motion.still, u, Offset(size.width / 2, size.height - 4 * u),
            playing && blinkAt(t, look.id.hashCode()))
    }
}

/** One frame of a character: a pose ([Joints]) plus face state. The building block for poses and animation. */
@Composable
fun StickmanFrame(look: Look, modifier: Modifier = Modifier, expression: Expression = Expression.NEUTRAL, joints: Joints = Joints(),
                  blink: Boolean = false, widthUnits: Float = 62f) {
    // widthUnits: horizontal room the figure needs; 62 fits every pose, ~46 is enough for IDLE.
    Canvas(modifier.semantics { contentDescription = look.name }) {
        val u = minOf(size.height / 116f, size.width / widthUnits)
        drawFigure(look, expression, joints, u, Offset(size.width / 2, size.height - 4 * u), blink)
    }
}

/** Round head-and-shoulders avatar for chat, cards and lists. */
@Composable
fun CharacterAvatar(look: Look, modifier: Modifier = Modifier, size: Dp = 40.dp, expression: Expression = Expression.NEUTRAL,
                    ring: Color = MaterialTheme.colorScheme.outline, background: Color = MaterialTheme.colorScheme.surfaceVariant,
                    joints: () -> Joints = { Joints() }, blink: () -> Boolean = { false }) {
    Box(modifier.size(size).clip(CircleShape).background(background).border(1.dp, ring, CircleShape)
        .semantics { text = AnnotatedString(look.name) }) { // as text: see SoftProgress
        Canvas(Modifier.fillMaxSize()) {
            val u = this.size.height / 36f
            val p = Proportions.of(look)
            val headY = look.height - p.headR
            // Put the head centre at 42 % height; the rest of the body falls outside the circle.
            // joints and blink are read while drawing, so a moving avatar redraws without recomposing.
            drawFigure(look, expression, joints(), u, Offset(this.size.width / 2, this.size.height * 0.42f + headY * u), blink())
        }
    }
}

/**
 * Draws the skeleton with forward kinematics. Rig units: y up from the ground, x from the centre line.
 * Order: leg outlines → upper-body outlines → leg fills → upper body (torso, arms, head) fills, so the
 * outer silhouette has one clean outline. The upper body is drawn rotated by [Joints.lean] around the hips
 * and the head by [Joints.neck] around the neck pivot.
 */
private fun DrawScope.drawFigure(look: Look, ex: Expression, j: Joints, u: Float, ground: Offset, blink: Boolean = false) {
    val p = Proportions.of(look)
    val cx = ground.x
    fun y(h: Float) = ground.y - (h + j.bob) * u   // height above ground -> canvas y (whole figure bobs)
    fun x(dx: Float) = cx + dx * u
    fun pt(dx: Float, h: Float) = Offset(x(dx), y(h))
    val ow = 1.7f * u                               // outline width
    val sw = p.shoulderHalf
    val hw = p.waistHalf
    val limb = p.limbWidth * u
    val ys = p.shoulderY
    val yh = p.hipY
    val hipPivot = pt(0f, yh)
    val neckPivot = pt(0f, ys + 0.5f)

    // ---- legs: hip → knee → foot, from joint angles (0° = straight down, + = outward) ----
    val shortsEnd = yh - p.thigh * 0.7f
    val skirtEnd = yh - p.thigh * 0.96f
    val legColor = if (look.bottom == Bottom.TROUSERS) look.bottomColor else look.skin
    data class Leg(val hip: Offset, val knee: Offset, val foot: Offset, val side: Float)
    val legs = listOf(-1f to (j.hipL to j.kneeL), 1f to (j.hipR to j.kneeR)).map { (s, a) ->
        val hip = pt(s * hw * 0.5f, yh - 1f)
        val t1 = Math.toRadians(a.first.toDouble()); val t2 = Math.toRadians((a.first + a.second).toDouble())
        val knee = hip + Offset((s * sin(t1)).toFloat() * p.thigh * u, cos(t1).toFloat() * p.thigh * u)
        val foot = knee + Offset((s * sin(t2)).toFloat() * p.shin * u, cos(t2).toFloat() * p.shin * u)
        Leg(hip, knee, foot, s)
    }
    fun shoe(l: Leg) = RoundRect(Rect(l.foot.x - 3.2f * u + l.side * 1.5f * u, l.foot.y - 1.2f * u,
        l.foot.x + 3.2f * u + l.side * 1.5f * u, l.foot.y + 3f * u), CornerRadius(2.2f * u))

    // Torso and hips are built in an upright frame and drawn rotated by the lean.
    val bulge = p.bulge
    val torso = Path().apply {
        moveTo(x(-sw + 3), y(ys)); quadraticTo(x(-sw), y(ys), x(-sw), y(ys - 3))
        cubicTo(x(-sw - bulge), y(ys - (ys - yh) * 0.45f), x(-hw - bulge * 0.7f), y(yh + 4), x(-hw), y(yh))
        lineTo(x(hw), y(yh))
        cubicTo(x(hw + bulge * 0.7f), y(yh + 4), x(sw + bulge), y(ys - (ys - yh) * 0.45f), x(sw), y(ys - 3))
        quadraticTo(x(sw), y(ys), x(sw - 3), y(ys)); close()
    }
    val hips = Path().apply {
        when (look.bottom) {
            Bottom.SKIRT -> { moveTo(x(-hw), y(yh + 1)); lineTo(x(hw), y(yh + 1)); lineTo(x(hw + 5), y(skirtEnd)); lineTo(x(-hw - 5), y(skirtEnd)); close() }
            Bottom.SHORTS -> { moveTo(x(-hw), y(yh + 1)); lineTo(x(hw), y(yh + 1)); lineTo(x(hw + 1.5f), y(shortsEnd)); lineTo(x(-hw - 1.5f), y(shortsEnd)); close() }
            Bottom.TROUSERS -> addRoundRect(RoundRect(Rect(x(-hw), y(yh + 1), x(hw), y(yh - 5)), CornerRadius(2 * u)))
        }
    }
    fun drawLeg(l: Leg, c: Color, w: Float) {
        drawLine(c, l.hip, l.knee, w, StrokeCap.Round); drawLine(c, l.knee, l.foot, w, StrokeCap.Round)
    }

    // outline pass
    legs.forEach { drawLeg(it, Outline, limb * 1.2f + 2 * ow); drawPath(Path().apply { addRoundRect(shoe(it)) }, Outline, style = Stroke(2 * ow)) }
    rotate(j.lean, hipPivot) {
        drawPath(hips, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round))
        drawPath(torso, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round))
    }
    // fill pass: legs (skin under shorts and skirts), shoes, then the upper body
    legs.forEach { drawLeg(it, legColor, limb * 1.2f); drawPath(Path().apply { addRoundRect(shoe(it)) }, look.shoes) }
    if (look.bottom != Bottom.TROUSERS) legs.forEach { l ->
        // trouser-coloured upper thigh under shorts, so the leg reads as one piece when it bends
        val end = if (look.bottom == Bottom.SHORTS) 0.55f else 0.2f
        drawLine(look.bottomColor, l.hip, l.hip + (l.knee - l.hip) * end, limb * 1.2f, StrokeCap.Round)
    }
    rotate(j.lean, hipPivot) {
        drawPath(hips, look.bottomColor)
        drawPath(torso, look.top)

        // ---- arms: shoulder → elbow → hand ----
        val arms = listOf(-1f to (j.shoulderL to j.elbowL), 1f to (j.shoulderR to j.elbowR)).map { (s, a) ->
            val sh = pt(s * (sw - 1.5f), ys - 3)
            val t1 = Math.toRadians(a.first.toDouble()); val t2 = Math.toRadians((a.first + a.second).toDouble())
            val el = sh + Offset((s * sin(t1)).toFloat() * p.upperArm * u, cos(t1).toFloat() * p.upperArm * u)
            val hand = el + Offset((s * sin(t2)).toFloat() * p.forearm * u, cos(t2).toFloat() * p.forearm * u)
            Triple(sh, el, hand)
        }
        arms.forEach { (sh, el, hand) ->
            drawLine(Outline, sh, el, limb + 2 * ow, StrokeCap.Round); drawLine(Outline, el, hand, limb + 2 * ow, StrokeCap.Round)
            drawCircle(Outline, limb * 0.62f + ow, hand)
        }
        arms.forEach { (sh, el, hand) ->
            drawLine(look.top, sh, el, limb, StrokeCap.Round); drawLine(look.top, el, hand, limb, StrokeCap.Round)
            drawCircle(look.skin, limb * 0.62f, hand)
        }

        rotate(j.neck, neckPivot) { drawHead(look, ex, p, pt(0f, look.height - p.headR), u, ow, blink) }
    }
}

/** Head: back hair, ears, face, hair cap, beard, then the face parts. [c] is the head centre in px. */
private fun DrawScope.drawHead(look: Look, ex: Expression, p: Proportions, c: Offset, u: Float, ow: Float, blink: Boolean) {
    val cx = c.x
    val ru = p.headR * u
    val head = Path().apply { addOval(Rect(c, ru)) }
    val back = Path().apply {
        when (look.hair) {
            Hair.PUFF -> addOval(Rect(Offset(cx, c.y - ru * 1.05f), ru * 0.8f))
            Hair.BOB -> addRoundRect(RoundRect(Rect(cx - ru * 1.2f, c.y - ru * 1.14f, cx + ru * 1.2f, c.y + ru * 0.6f), CornerRadius(ru * 0.9f)))
            Hair.SHORT -> addOval(Rect(cx - ru * 1.02f, c.y - ru * 1.3f, cx + ru * 0.8f, c.y - ru * 0.45f))
            Hair.MESSY -> for (i in -2..2) {
                val a = (-90 + i * 26) * PI / 180
                val tip = c + Offset((cos(a) * ru * 1.32f).toFloat(), (sin(a) * ru * 1.32f).toFloat())
                val b1 = c + Offset((cos(a - 0.32) * ru * 0.85f).toFloat(), (sin(a - 0.32) * ru * 0.85f).toFloat())
                val b2 = c + Offset((cos(a + 0.32) * ru * 0.85f).toFloat(), (sin(a + 0.32) * ru * 0.85f).toFloat())
                moveTo(b1.x, b1.y); lineTo(tip.x, tip.y); lineTo(b2.x, b2.y); close()
            }
            Hair.CROP -> {}
        }
    }
    val ears = if (look.hair == Hair.BOB) emptyList() else listOf(-1f, 1f).map { s -> Offset(cx + s * ru * 0.98f, c.y + ru * 0.1f) }
    drawPath(back, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round))
    ears.forEach { drawCircle(Outline, ru * 0.24f + ow, it) }
    drawCircle(Outline, ru + ow, c)
    drawPath(back, look.hairColor)
    ears.forEach { drawCircle(look.skin, ru * 0.24f, it) }
    drawCircle(look.skin, ru, c)
    // hair cap and beard, clipped to the head
    val capTo = when (look.hair) { Hair.CROP -> 0.5f; Hair.BOB -> 0.3f; Hair.PUFF -> 0.42f; else -> 0.36f }
    clipPath(head) {
        drawRect(look.hairColor, Offset(cx - ru, c.y - ru), Size(2 * ru, ru * (1 - capTo)))
        if (look.hair == Hair.BOB) {
            drawRect(look.hairColor, Offset(cx - ru, c.y - ru), Size(ru * 0.32f, ru * 1.5f))
            drawRect(look.hairColor, Offset(cx + ru * 0.68f, c.y - ru), Size(ru * 0.32f, ru * 1.5f))
        }
        if (look.beard) {
            // short beard on the jaw only, joined to thin sideburns; the mouth is drawn on top
            drawOval(look.hairColor, Offset(cx - ru * 0.95f, c.y + ru * 0.3f), Size(1.9f * ru, ru * 1.1f))
            drawRect(look.hairColor, Offset(cx - ru, c.y - ru * 0.3f), Size(ru * 0.16f, ru * 0.9f))
            drawRect(look.hairColor, Offset(cx + ru * 0.84f, c.y - ru * 0.3f), Size(ru * 0.16f, ru * 0.9f))
        }
    }
    drawFace(c, ru, u, ex, look.child, look.glasses, blink)
}

/**
 * Eyes, brows, mouth and cheeks: interchangeable parts chosen by [ex], shared by people and Kami.
 * [s] is the head radius in px. [blink] closes the eyes (a short line) without changing the expression.
 */
private fun DrawScope.drawFace(c: Offset, s: Float, u: Float, ex: Expression, bigEyes: Boolean, glasses: Boolean, blink: Boolean = false) {
    val eyeDx = s * 0.38f
    val eyeY = c.y + s * 0.02f
    val eyeR = (if (bigEyes) 1.85f else 1.6f) * u
    val line = 1.25f * u
    val mouthY = c.y + s * 0.44f
    for (side in listOf(-1f, 1f)) {
        val e = Offset(c.x + side * eyeDx, eyeY)
        val wink = ex == Expression.ENCOURAGING && side > 0
        when {
            ex == Expression.HAPPY || wink -> drawArc(Outline, 200f, 140f, false, Offset(e.x - eyeR * 1.4f, e.y - eyeR * 0.6f),
                Size(eyeR * 2.8f, eyeR * 2.4f), style = Stroke(line * 1.2f, cap = StrokeCap.Round))
            blink -> drawLine(Outline, e + Offset(-eyeR * 1.1f, 0f), e + Offset(eyeR * 1.1f, 0f), line * 1.2f, StrokeCap.Round)
            ex == Expression.SURPRISED -> { drawCircle(Outline, eyeR * 1.35f, e); drawCircle(Color.White, eyeR * 0.45f, e + Offset(-eyeR * 0.4f, -eyeR * 0.4f)) }
            ex == Expression.THINKING -> drawCircle(Outline, eyeR, e + Offset(eyeR * 0.5f, -eyeR * 0.6f))
            ex == Expression.SAD -> drawCircle(Outline, eyeR * 0.9f, e + Offset(0f, eyeR * 0.3f))
            else -> drawCircle(Outline, eyeR, e)
        }
        if (!(ex == Expression.HAPPY || wink || blink)) drawCircle(Color.White, eyeR * 0.32f, e + Offset(eyeR * 0.3f, -eyeR * 0.35f))
        // brows: (inner, outer) lift in units; negative = up
        val (inner, outer) = when (ex) {
            Expression.HAPPY -> -0.6f to -0.6f
            Expression.SAD -> -1.8f to 0.5f
            Expression.CONFUSED -> if (side > 0) -2.2f to -2.4f else 0.4f to 0.2f
            Expression.THINKING -> if (side > 0) -1.3f to -1.9f else 0.5f to 0.3f
            Expression.SURPRISED -> -2.2f to -2.2f
            Expression.ENCOURAGING -> -1f to -1f
            Expression.NEUTRAL -> 0f to 0f
        }
        val by = eyeY - 4.3f * u
        drawLine(Outline, Offset(c.x + side * (eyeDx - 1.6f * u), by + inner * u), Offset(c.x + side * (eyeDx + 1.7f * u), by + outer * u),
            line * 1.15f, StrokeCap.Round)
        if (glasses) drawCircle(Outline, 3.1f * u, e, style = Stroke(line * 0.85f))
    }
    if (glasses) drawLine(Outline, Offset(c.x - eyeDx + 3.1f * u, eyeY), Offset(c.x + eyeDx - 3.1f * u, eyeY), line * 0.85f)
    if (ex == Expression.HAPPY || ex == Expression.ENCOURAGING) for (side in listOf(-1f, 1f))
        drawCircle(Blush, 2.1f * u, Offset(c.x + side * (eyeDx + 1.8f * u), mouthY - 2.2f * u))
    val stroke = Stroke(line * 1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val m = Path()
    when (ex) {
        Expression.NEUTRAL -> { m.moveTo(c.x - 3f * u, mouthY); m.quadraticTo(c.x, mouthY + 1.6f * u, c.x + 3f * u, mouthY); drawPath(m, Outline, style = stroke) }
        Expression.ENCOURAGING -> { m.moveTo(c.x - 4f * u, mouthY - 0.5f * u); m.quadraticTo(c.x, mouthY + 3f * u, c.x + 4f * u, mouthY - 0.5f * u); drawPath(m, Outline, style = stroke) }
        Expression.HAPPY -> {
            m.moveTo(c.x - 4.2f * u, mouthY - 0.8f * u); m.lineTo(c.x + 4.2f * u, mouthY - 0.8f * u)
            m.quadraticTo(c.x + 3.8f * u, mouthY + 4.6f * u, c.x, mouthY + 4.6f * u); m.quadraticTo(c.x - 3.8f * u, mouthY + 4.6f * u, c.x - 4.2f * u, mouthY - 0.8f * u); m.close()
            drawPath(m, Outline)
            drawOval(Color(0xFFE86A7A), Offset(c.x - 2f * u, mouthY + 2f * u), Size(4f * u, 2.2f * u))
        }
        Expression.SAD -> { m.moveTo(c.x - 3f * u, mouthY + 1.2f * u); m.quadraticTo(c.x, mouthY - 1.4f * u, c.x + 3f * u, mouthY + 1.2f * u); drawPath(m, Outline, style = stroke) }
        Expression.CONFUSED -> { m.moveTo(c.x - 3.5f * u, mouthY + 0.6f * u); m.cubicTo(c.x - 1.5f * u, mouthY - 1.4f * u, c.x + 1.5f * u, mouthY + 2f * u, c.x + 3.5f * u, mouthY - 0.6f * u); drawPath(m, Outline, style = stroke) }
        Expression.THINKING -> drawLine(Outline, Offset(c.x - 0.5f * u, mouthY + 0.4f * u), Offset(c.x + 3f * u, mouthY - 0.3f * u), line * 1.2f, StrokeCap.Round)
        Expression.SURPRISED -> drawOval(Outline, Offset(c.x - 1.6f * u, mouthY - 0.8f * u), Size(3.2f * u, 4f * u))
    }
}

// ------------------------------------------------------------------------------------------------
// Kami, the chameleon mascot, in the same flat, outlined language, with its own small rig (KamiJoints).

object KamiColors {
    val body = Color(0xFF7A5BE0)
    val belly = Color(0xFF3CC0B4)
    val scarf = Color(0xFFFFA45C)
    val eyeRing = Color(0xFF3CC0B4)
}

enum class KamiPose(val joints: KamiJoints) {
    SIT(KamiMotion.SIT.still), WAVE(KamiMotion.WAVE.still), CHEER(KamiMotion.CHEER.still)
}

/** Kami, full body, sitting on the bottom edge and facing right. */
@Composable
fun Kami(modifier: Modifier = Modifier, expression: Expression = Expression.HAPPY, pose: KamiPose = KamiPose.SIT) =
    KamiFrame(modifier, expression, pose.joints)

/** Kami playing [motion] (sit with breathing and tail, wave, cheer), with blinking. Still when Reduce motion is on. */
@Composable
fun AnimatedKami(motion: KamiMotion, modifier: Modifier = Modifier, expression: Expression = Expression.HAPPY, frozenTime: Float? = null) {
    val playing = animate(frozenTime)
    val clock = animationClock(playing, frozenTime)
    val name = stringResource(R.string.kami_name)
    Canvas(modifier.semantics { contentDescription = name }) {
        val u = minOf(size.height / 66f, size.width / 64f)
        val t = if (playing) clock.value else 0f
        drawKami(expression, if (playing) motion.at(t) else motion.still, u, Offset(size.width / 2, size.height - 2 * u), playing && blinkAt(t, 7))
    }
}

@Composable
fun KamiFrame(modifier: Modifier = Modifier, expression: Expression = Expression.HAPPY, joints: KamiJoints = KamiJoints(), blink: Boolean = false) {
    val name = stringResource(R.string.kami_name)
    Canvas(modifier.semantics { contentDescription = name }) {
        val u = minOf(size.height / 66f, size.width / 64f)
        drawKami(expression, joints, u, Offset(size.width / 2, size.height - 2 * u), blink)
    }
}

/** Round Kami avatar (tips, tutor, achievements). */
@Composable
fun KamiAvatar(modifier: Modifier = Modifier, size: Dp = 40.dp, expression: Expression = Expression.HAPPY,
               background: Color = MaterialTheme.colorScheme.tertiaryContainer) {
    val name = stringResource(R.string.kami_name)
    Box(modifier.size(size).clip(CircleShape).background(background).semantics { contentDescription = name }) {
        Canvas(Modifier.fillMaxSize()) {
            // Frame the head (centre at 50 %, crest inside the circle); the scarf sits at the bottom edge.
            val u = this.size.height / 40f
            drawKami(expression, KamiJoints(), u, Offset(this.size.width / 2 - 5 * u, this.size.height / 2 + 37 * u))
        }
    }
}

/**
 * Kami's rig: tail (wags around its root), legs, body, two single-segment arms from the shoulders, and a
 * head that tilts around the neck. [KamiJoints.bob] lifts everything above the feet.
 */
private fun DrawScope.drawKami(ex: Expression, j: KamiJoints, u: Float, g: Offset, blink: Boolean = false) {
    val ow = 1.7f * u
    fun p(x: Float, y: Float) = Offset(g.x + x * u, g.y - y * u)
    fun pb(x: Float, y: Float) = p(x, y + j.bob)   // body parts that bob
    // tail: a spiral behind the body
    val tail = Path().apply {
        val centre = pb(-19f, 13f)
        var first = true
        var t = 0.0
        while (t <= 2.6 * PI) {
            val rad = (9.5 - t * 1.0) * u
            val pt = centre + Offset((cos(t + PI) * rad).toFloat(), (sin(t + PI) * rad).toFloat() * -1f)
            if (first) { moveTo(pb(-8f, 10f).x, pb(-8f, 10f).y); lineTo(pt.x, pt.y); first = false } else lineTo(pt.x, pt.y)
            t += 0.15
        }
    }
    val tailW = 5.5f * u
    val body = Path().apply { addOval(Rect(pb(-14f, 26f), pb(14f, 2f))) }
    val belly = Path().apply { addOval(Rect(pb(-4f, 20f), pb(11f, 4f))) }
    val head = pb(5f, 37f)
    val hr = 13f * u
    val crest = Path().apply { addOval(Rect(Offset(head.x - 2f * u, head.y - hr * 0.92f), 5f * u)) }
    val legs = listOf(pb(-8f, 6f) to p(-10f, 0.5f), pb(8f, 6f) to p(10f, 0.5f))
    fun arm(side: Float, angle: Float, len: Float): Pair<Offset, Offset> {
        val sh = if (side > 0) pb(8.5f, 16f) else pb(-8.5f, 16f)
        val a = Math.toRadians(angle.toDouble())
        return sh to sh + Offset((side * sin(a)).toFloat() * len * u, cos(a).toFloat() * len * u) // 0° = down, canvas y grows downward
    }
    val armR = arm(1f, j.armR, j.armLenR)
    val armL = arm(-1f, j.armL, j.armLenL)
    val tailRoot = pb(-8f, 10f)
    // outline pass
    rotate(j.tail, tailRoot) { drawPath(tail, Outline, style = Stroke(tailW + 2 * ow, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    legs.forEach { (a, b) -> drawLine(Outline, a, b, 5f * u + 2 * ow, StrokeCap.Round) }
    drawPath(body, Outline, style = Stroke(2 * ow))
    // fill pass
    rotate(j.tail, tailRoot) { drawPath(tail, KamiColors.body, style = Stroke(tailW, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    legs.forEach { (a, b) -> drawLine(KamiColors.body, a, b, 5f * u, StrokeCap.Round) }
    drawPath(body, KamiColors.body)
    drawPath(belly, KamiColors.belly)
    // head group tilts around the neck
    rotate(j.headTilt, pb(5f, 26f)) {
        drawPath(crest, Outline, style = Stroke(2 * ow))
        drawCircle(Outline, hr + ow, head)
        drawPath(crest, KamiColors.body)
        drawCircle(KamiColors.body, hr, head)
        clipPath(Path().apply { addOval(Rect(head, hr)) }) {
            drawOval(KamiColors.belly, Offset(head.x - hr * 0.55f, head.y + hr * 0.38f), Size(hr * 1.5f, hr))
        }
        // turret eyes: teal ring around a white eye; a blink draws the lid over the eye
        for (side in listOf(-1f, 1f)) {
            val e = Offset(head.x + side * hr * 0.42f, head.y - hr * 0.12f)
            drawCircle(Outline, 5.6f * u + ow * 0.6f, e)
            drawCircle(KamiColors.eyeRing, 5.6f * u, e)
            drawCircle(if (blink) KamiColors.body else Color.White, 4.1f * u, e)
        }
        drawFace(Offset(head.x, head.y - hr * 0.12f + 0.1f), hr * 1.1f, u * 1.05f, ex, bigEyes = true, glasses = false, blink = blink)
    }
    // scarf
    val scarf = RoundRect(Rect(pb(-9f, 27.5f), pb(16f, 22.5f)), CornerRadius(2.5f * u))
    val flap = Path().apply { moveTo(pb(-6f, 24f).x, pb(-6f, 24f).y); lineTo(pb(-13f, 16f).x, pb(-13f, 16f).y); lineTo(pb(-7.5f, 15f).x, pb(-7.5f, 15f).y); lineTo(pb(-2f, 23f).x, pb(-2f, 23f).y); close() }
    drawPath(flap, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round)); drawPath(flap, KamiColors.scarf)
    drawPath(Path().apply { addRoundRect(scarf) }, Outline, style = Stroke(2 * ow)); drawPath(Path().apply { addRoundRect(scarf) }, KamiColors.scarf)
    // arms in front
    for ((a, b) in listOf(armL, armR)) { drawLine(Outline, a, b, 4.2f * u + 2 * ow, StrokeCap.Round); drawCircle(Outline, 2.6f * u + ow, b) }
    for ((a, b) in listOf(armL, armR)) { drawLine(KamiColors.body, a, b, 4.2f * u, StrokeCap.Round); drawCircle(KamiColors.body, 2.6f * u, b) }
}

