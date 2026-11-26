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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import com.multilingo.app.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * M3 · WP5 character rig. Every human character is the same simple skeleton (head, torso, two-segment
 * arms, legs) drawn as flat shapes with a clean outline. Build, height, hair, clothes and accessories
 * are parameters, and expressions and poses are data, so one animation system serves every body type
 * and outfits for professions are new parameters, not new artwork. Kami is drawn in the same language.
 */

enum class Build(val shoulder: Float, val waist: Float, val bulge: Float, val limb: Float) {
    SLIM(8.5f, 7.5f, 0f, 5f),
    AVERAGE(10.5f, 10.5f, 1f, 5.5f),
    HEAVY(12.5f, 16f, 4.5f, 6.5f),
}

enum class Hair { PUFF, BOB, SHORT, CROP, MESSY }
enum class Bottom { TROUSERS, SKIRT, SHORTS }
enum class Expression { NEUTRAL, HAPPY, SAD, CONFUSED, THINKING, SURPRISED, ENCOURAGING }

/** Arm angles in degrees: shoulder from straight down (outward positive), forearm bend added on top. */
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

/** Full-body character. The figure stands on the bottom edge, centred, scaled to the box height. */
@Composable
fun Stickman(look: Look, modifier: Modifier = Modifier, expression: Expression = Expression.NEUTRAL, pose: Pose = Pose.IDLE,
             widthUnits: Float = 62f) {
    // widthUnits: horizontal room the figure needs; 62 fits every pose, ~46 is enough for IDLE.
    Canvas(modifier.semantics { contentDescription = look.name }) {
        val u = minOf(size.height / 112f, size.width / widthUnits)
        drawFigure(look, expression, pose, u, Offset(size.width / 2, size.height - 2 * u))
    }
}

/** Round head-and-shoulders avatar for chat, cards and lists. */
@Composable
fun CharacterAvatar(look: Look, modifier: Modifier = Modifier, size: Dp = 40.dp, expression: Expression = Expression.NEUTRAL,
                    ring: Color = MaterialTheme.colorScheme.outline, background: Color = MaterialTheme.colorScheme.surfaceVariant) {
    Box(modifier.size(size).clip(CircleShape).background(background).border(1.dp, ring, CircleShape)
        .semantics { contentDescription = look.name }) {
        Canvas(Modifier.fillMaxSize()) {
            val u = this.size.height / 36f
            val headY = look.height - headRadius(look)
            // Put the head centre at 42 % height; the rest of the body falls outside the circle.
            drawFigure(look, expression, Pose.IDLE, u, Offset(this.size.width / 2, this.size.height * 0.42f + headY * u))
        }
    }
}

private fun headRadius(look: Look) = if (look.child) 12f else 12.5f

private fun DrawScope.drawFigure(look: Look, ex: Expression, pose: Pose, u: Float, ground: Offset) {
    val cx = ground.x
    fun y(h: Float) = ground.y - h * u          // height above ground -> canvas y
    fun x(dx: Float) = cx + dx * u
    val r = headRadius(look)
    val k = if (look.child) 0.82f else 1f        // children: narrower body
    val ow = 1.7f * u                            // outline width
    val sw = look.build.shoulder * k
    val hw = look.build.waist * k
    val limb = look.build.limb * (if (look.child) 0.9f else 1f) * u
    val headCy = look.height - r
    val ys = look.height - 2 * r - 1.5f          // shoulders (height)
    val legLen = 0.46f * (look.height - 2 * r)
    val yh = legLen                              // hips (height)

    // ---- legs, shoes and torso: outline pass, then fill pass (clean outer silhouette) ----
    val footSpread = hw * 0.5f + 1f
    val shortsEnd = yh - legLen * 0.35f
    val skirtEnd = yh - legLen * 0.48f
    val torso = Path().apply {
        val bulge = look.build.bulge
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
    val legColor = if (look.bottom == Bottom.TROUSERS) look.bottomColor else look.skin
    val legTop = when (look.bottom) { Bottom.TROUSERS -> yh - 2; Bottom.SHORTS -> shortsEnd + 1; Bottom.SKIRT -> skirtEnd + 1 }
    val legs = listOf(-1f, 1f).map { s -> Offset(x(s * hw * 0.5f), y(legTop)) to Offset(x(s * footSpread), y(3f)) }
    val shoes = listOf(-1f, 1f).map { s ->
        RoundRect(Rect(x(s * footSpread - 3.2f + s * 1.5f), y(4.2f), x(s * footSpread + 3.2f + s * 1.5f), y(0f)), CornerRadius(2.2f * u))
    }
    // outline pass
    legs.forEach { (a, b) -> drawLine(Outline, a, b, limb * 1.2f + 2 * ow, StrokeCap.Round) }
    shoes.forEach { drawPath(Path().apply { addRoundRect(it) }, Outline, style = Stroke(2 * ow)) }
    drawPath(hips, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round))
    drawPath(torso, Outline, style = Stroke(2 * ow, join = StrokeJoin.Round))
    // fill pass
    legs.forEach { (a, b) -> drawLine(legColor, a, b, limb * 1.2f, StrokeCap.Round) }
    shoes.forEach { drawPath(Path().apply { addRoundRect(it) }, look.shoes) }
    drawPath(hips, look.bottomColor)
    drawPath(torso, look.top)

    // ---- arms (own pass so they read in front of the torso) ----
    val upper = 0.215f * (look.height - 2 * r)
    val fore = 0.2f * (look.height - 2 * r)
    val arms = listOf(-1f to pose.left, 1f to pose.right).map { (s, ang) ->
        val sh = Offset(x(s * (sw - 1.5f)), y(ys - 3))
        val a = Math.toRadians(ang.first.toDouble()); val f = Math.toRadians((ang.first + ang.second).toDouble())
        val el = sh + Offset((s * sin(a)).toFloat() * upper * u, cos(a).toFloat() * upper * u)
        val hand = el + Offset((s * sin(f)).toFloat() * fore * u, cos(f).toFloat() * fore * u)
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

    // ---- head group: back hair + ears + head, outline then fill ----
    val c = Offset(cx, y(headCy))
    val ru = r * u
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
    drawFace(c, ru, u, ex, look.child, look.glasses, look.beard)
}

/** Eyes, brows, mouth and cheeks; shared by people and Kami. [s] is the head radius in px. */
private fun DrawScope.drawFace(c: Offset, s: Float, u: Float, ex: Expression, bigEyes: Boolean, glasses: Boolean, beard: Boolean) {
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
            ex == Expression.SURPRISED -> { drawCircle(Outline, eyeR * 1.35f, e); drawCircle(Color.White, eyeR * 0.45f, e + Offset(-eyeR * 0.4f, -eyeR * 0.4f)) }
            ex == Expression.THINKING -> drawCircle(Outline, eyeR, e + Offset(eyeR * 0.5f, -eyeR * 0.6f))
            ex == Expression.SAD -> drawCircle(Outline, eyeR * 0.9f, e + Offset(0f, eyeR * 0.3f))
            else -> drawCircle(Outline, eyeR, e)
        }
        if (!(ex == Expression.HAPPY || wink)) drawCircle(Color.White, eyeR * 0.32f, e + Offset(eyeR * 0.3f, -eyeR * 0.35f))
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
// Kami, the chameleon mascot, in the same flat, outlined language.

object KamiColors {
    val body = Color(0xFF7A5BE0)
    val belly = Color(0xFF3CC0B4)
    val scarf = Color(0xFFFFA45C)
    val eyeRing = Color(0xFF3CC0B4)
}

enum class KamiPose { SIT, WAVE, CHEER }

/** Kami, full body, sitting on the bottom edge and facing right. */
@Composable
fun Kami(modifier: Modifier = Modifier, expression: Expression = Expression.HAPPY, pose: KamiPose = KamiPose.SIT) {
    val name = stringResource(R.string.kami_name)
    Canvas(modifier.semantics { contentDescription = name }) {
        val u = minOf(size.height / 64f, size.width / 64f)
        drawKami(expression, pose, u, Offset(size.width / 2, size.height - 2 * u))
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
            drawKami(expression, KamiPose.SIT, u, Offset(this.size.width / 2 - 5 * u, this.size.height / 2 + 37 * u))
        }
    }
}

private fun DrawScope.drawKami(ex: Expression, pose: KamiPose, u: Float, g: Offset) {
    val ow = 1.7f * u
    fun p(x: Float, y: Float) = Offset(g.x + x * u, g.y - y * u)
    // tail: a spiral behind the body
    val tail = Path().apply {
        val centre = p(-19f, 13f)
        var first = true
        var t = 0.0
        while (t <= 2.6 * PI) {
            val rad = (9.5 - t * 1.0) * u
            val pt = centre + Offset((cos(t + PI) * rad).toFloat(), (sin(t + PI) * rad).toFloat() * -1f)
            if (first) { moveTo(p(-8f, 10f).x, p(-8f, 10f).y); lineTo(pt.x, pt.y); first = false } else lineTo(pt.x, pt.y)
            t += 0.15
        }
    }
    val tailW = 5.5f * u
    val body = Path().apply { addOval(Rect(p(-14f, 26f), p(14f, 2f))) }
    val belly = Path().apply { addOval(Rect(p(-4f, 20f), p(11f, 4f))) }
    val head = Offset(p(5f, 37f).x, p(5f, 37f).y)
    val hr = 13f * u
    val crest = Path().apply { addOval(Rect(Offset(head.x - 2f * u, head.y - hr * 0.92f), 5f * u)) }
    val legs = listOf(p(-8f, 6f) to p(-10f, 0.5f), p(8f, 6f) to p(10f, 0.5f))
    val arm = when (pose) {
        KamiPose.SIT -> p(8f, 15f) to p(13f, 9f)
        KamiPose.WAVE -> p(9f, 17f) to p(17f, 30f)
        KamiPose.CHEER -> p(9f, 17f) to p(15f, 33f)
    }
    val arm2 = if (pose == KamiPose.CHEER) p(-9f, 17f) to p(-15f, 33f) else p(-8f, 15f) to p(-12f, 9f)
    // outline pass
    drawPath(tail, Color(0xFF2B2F36), style = Stroke(tailW + 2 * ow, cap = StrokeCap.Round, join = StrokeJoin.Round))
    legs.forEach { (a, b) -> drawLine(Color(0xFF2B2F36), a, b, 5f * u + 2 * ow, StrokeCap.Round) }
    drawPath(body, Color(0xFF2B2F36), style = Stroke(2 * ow))
    drawPath(crest, Color(0xFF2B2F36), style = Stroke(2 * ow))
    drawCircle(Color(0xFF2B2F36), hr + ow, head)
    // fill pass
    drawPath(tail, KamiColors.body, style = Stroke(tailW, cap = StrokeCap.Round, join = StrokeJoin.Round))
    legs.forEach { (a, b) -> drawLine(KamiColors.body, a, b, 5f * u, StrokeCap.Round) }
    drawPath(body, KamiColors.body)
    drawPath(belly, KamiColors.belly)
    drawPath(crest, KamiColors.body)
    drawCircle(KamiColors.body, hr, head)
    // lighter jaw
    clipPath(Path().apply { addOval(Rect(head, hr)) }) {
        drawOval(KamiColors.belly, Offset(head.x - hr * 0.55f, head.y + hr * 0.38f), Size(hr * 1.5f, hr))
    }
    // scarf
    val scarf = RoundRect(Rect(p(-9f, 27.5f), p(16f, 22.5f)), CornerRadius(2.5f * u))
    val flap = Path().apply { moveTo(p(-6f, 24f).x, p(-6f, 24f).y); lineTo(p(-13f, 16f).x, p(-13f, 16f).y); lineTo(p(-7.5f, 15f).x, p(-7.5f, 15f).y); lineTo(p(-2f, 23f).x, p(-2f, 23f).y); close() }
    drawPath(flap, Color(0xFF2B2F36), style = Stroke(2 * ow, join = StrokeJoin.Round)); drawPath(flap, KamiColors.scarf)
    drawPath(Path().apply { addRoundRect(scarf) }, Color(0xFF2B2F36), style = Stroke(2 * ow)); drawPath(Path().apply { addRoundRect(scarf) }, KamiColors.scarf)
    // arms in front
    for ((a, b) in listOf(arm2, arm)) { drawLine(Color(0xFF2B2F36), a, b, 4.2f * u + 2 * ow, StrokeCap.Round); drawCircle(Color(0xFF2B2F36), 2.6f * u + ow, b) }
    for ((a, b) in listOf(arm2, arm)) { drawLine(KamiColors.body, a, b, 4.2f * u, StrokeCap.Round); drawCircle(KamiColors.body, 2.6f * u, b) }
    // turret eyes: teal ring around a white eye
    for (side in listOf(-1f, 1f)) {
        val e = Offset(head.x + side * hr * 0.42f, head.y - hr * 0.12f)
        drawCircle(Color(0xFF2B2F36), 5.6f * u + ow * 0.6f, e)
        drawCircle(KamiColors.eyeRing, 5.6f * u, e)
        drawCircle(Color.White, 4.1f * u, e)
    }
    // face (pupils, brows, mouth) using the shared face, scaled to Kami's head
    drawFace(Offset(head.x, head.y - hr * 0.12f + 0.1f), hr * 1.1f, u * 1.05f, ex, bigEyes = true, glasses = false, beard = false)
}
