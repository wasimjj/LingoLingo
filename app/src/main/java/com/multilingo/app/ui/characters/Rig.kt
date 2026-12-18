package com.multilingo.app.ui.characters

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import com.multilingo.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * One animation rig for every human character.
 *
 * Skeleton (front view, pivots in brackets):
 *   head ─[neck]─ torso ─[shoulder]─ upper arm ─[elbow]─ forearm
 *                   └──[hip]─ thigh ─[knee]─ shin ─ shoe
 *
 * A pose is a set of joint angles ([Joints]); an animation is a function from time to joints ([Motion]).
 * Characters differ only in [Proportions] (computed from height, build and child flag) and appearance
 * ([Look]), so slim, average, heavier and child bodies all run exactly the same motion code.
 */

/**
 * Joint angles in degrees, plus whole-body offsets in rig units (an adult is about 100 units tall).
 *
 * Arms and legs: 0° points straight down; positive swings *outward* (away from the body's centre line),
 * so one value means the same movement on both sides. Elbow and knee bends are added on top of the
 * upper segment. [lean] tilts the upper body around the hips; [neck] tilts the head around the neck.
 * [bob] raises the whole figure (breathing, walking, jumping).
 */
data class Joints(
    val shoulderL: Float = 12f, val elbowL: Float = -4f,
    val shoulderR: Float = 12f, val elbowR: Float = -4f,
    val hipL: Float = 2f, val kneeL: Float = 0f,
    val hipR: Float = 2f, val kneeR: Float = 0f,
    val lean: Float = 0f,
    val neck: Float = 0f,
    val bob: Float = 0f,
)

/** Body measurements in rig units, derived from a [Look]. One formula for every body type. */
data class Proportions(
    val height: Float,
    val headR: Float,
    val shoulderHalf: Float,
    val waistHalf: Float,
    val bulge: Float,
    val limbWidth: Float,
    val hipY: Float,
    val shoulderY: Float,
    val upperArm: Float,
    val forearm: Float,
    val thigh: Float,
    val shin: Float,
) {
    companion object {
        fun of(look: Look): Proportions {
            val k = if (look.child) 0.82f else 1f // children: narrower body
            val r = if (look.child) 12f else 12.5f
            val body = look.height - 2 * r
            val legLen = 0.46f * body
            return Proportions(
                height = look.height,
                headR = r,
                shoulderHalf = look.build.shoulder * k,
                waistHalf = look.build.waist * k,
                bulge = look.build.bulge,
                limbWidth = look.build.limb * (if (look.child) 0.9f else 1f),
                hipY = legLen,
                shoulderY = look.height - 2 * r - 1.5f,
                upperArm = 0.215f * body,
                forearm = 0.2f * body,
                thigh = (legLen - 3f) / 2f,
                shin = (legLen - 3f) / 2f,
            )
        }
    }
}

/**
 * How a body carries the shared motions: amplitude only, never different code or timing. Derived from the
 * look, so a heavier body sways and settles more, a child bounces and swings more, a slim body is lighter.
 */
data class MotionStyle(val swing: Float = 1f, val bounce: Float = 1f, val sway: Float = 1f) {
    companion object {
        fun of(look: Look) = when {
            look.child -> MotionStyle(swing = 1.15f, bounce = 1.4f, sway = 0.9f)
            look.build == Build.HEAVY -> MotionStyle(swing = 0.85f, bounce = 1.2f, sway = 1.35f)
            look.build == Build.SLIM -> MotionStyle(swing = 1.05f, bounce = 0.9f, sway = 0.9f)
            else -> MotionStyle()
        }
    }
}

/**
 * Shared animations. Each is a pure function of time, so it can be previewed or tested frame by frame.
 * Every term is a whole number of cycles per period, so loops are seamless. To avoid a mechanical look,
 * linked parts follow each other with small delays (forearms after upper arms, the head after the body)
 * and lifts ease in and out.
 */
enum class Motion(val period: Float) {
    IDLE(3.6f), WALK(1.2f), WAVE(1.2f), CHEER(1.4f), THINK(3.2f);

    /** Joints at [t] seconds. Same code for every body type; [style] only scales amplitudes. */
    fun at(t: Float, style: MotionStyle = MotionStyle()): Joints {
        val p = 2 * PI.toFloat() * (t / period)
        val pi = PI.toFloat()
        return when (this) {
            // Breathing (shoulders rise a moment after the chest), a slow weight shift and an easy head sway.
            IDLE -> {
                val breath = (1 - cos(p)) / 2                       // 0..1, eased
                val lag = (1 - cos(p - 0.5f)) / 2
                Joints(
                    shoulderL = 11f + 2f * lag, elbowL = -6f - 3f * lag,
                    shoulderR = 11f + 2f * lag + 0.8f * sin(p + 1f), elbowR = -6f - 3f * lag,
                    hipL = 2f + 0.8f * sin(p), hipR = 2f - 0.8f * sin(p),
                    lean = 1.4f * style.sway * sin(p),
                    neck = 2.2f * sin(p + 0.9f) - 0.6f * style.sway * sin(p),
                    bob = 0.6f * style.bounce * breath,
                )
            }
            // Front-view walk: one leg lifts at a time (the knee leads the hip slightly), arms swing against
            // the legs with the forearm trailing, the body rides up mid-step and sways onto the standing leg,
            // and the head steadies itself against the sway.
            WALK -> {
                fun lift(x: Float) = max(0f, sin(x)).let { it * it * (3 - 2 * it) } // eased 0..1
                val liftL = lift(p); val liftR = lift(p + pi)
                Joints(
                    hipL = 2f + 22f * liftL, kneeL = -52f * min(liftL * 1.1f, 1f),
                    hipR = 2f + 22f * liftR, kneeR = -52f * min(liftR * 1.1f, 1f),
                    shoulderL = 12f + 10f * style.swing * sin(p + pi - 0.3f), elbowL = -8f - 16f * style.swing * lift(p + pi - 0.6f),
                    shoulderR = 12f + 10f * style.swing * sin(p - 0.3f), elbowR = -8f - 16f * style.swing * lift(p - 0.6f),
                    lean = 3f * style.sway * sin(p - 0.2f),
                    neck = -2f * style.sway * sin(p - 0.5f) + 0.8f * sin(2 * p),
                    bob = 1.1f * style.bounce * abs(sin(p)),
                )
            }
            // The upper arm sways and the forearm follows a beat later; the body leans away from the raised
            // arm and rocks with each wave; the head tilts and nods along, slightly behind.
            WAVE -> Joints(
                shoulderR = 142f + 6f * sin(2 * p - 0.6f), elbowR = 20f + 28f * style.swing * sin(2 * p - 1.2f),
                shoulderL = 10f + 2f * sin(2 * p + 1f), elbowL = -6f,
                hipL = 3f, hipR = 1f,
                lean = -3.5f * style.sway + 1.2f * sin(2 * p),
                neck = -6f + 2.5f * sin(2 * p - 1.6f),
                bob = 0.5f * style.bounce * (1 - cos(2 * p)) / 2,
            )
            // Anticipation (a dip with the arms swung low), a jump with both arms up and a little stretch, a soft landing, then the
            // arms stay up and sway while the head bobs along. The approved CELEBRATE pose is the key pose.
            CHEER -> {
                val x = t / period - kotlin.math.floor(t / period)
                val crouch = hump(x, 0f, 0.2f)
                val air = if (x in 0.18f..0.6f) sin(pi * (x - 0.18f) / 0.42f) else 0f
                val land = hump(x, 0.58f, 0.8f)
                val arm = 145f - 115f * crouch + 8f * air
                Joints(
                    shoulderL = arm + 5f * sin(2 * p), elbowL = 15f + 30f * crouch,
                    shoulderR = arm + 5f * sin(2 * p + 0.7f), elbowR = 15f + 30f * crouch,
                    hipL = 2f + 5f * air, hipR = 2f + 5f * air,
                    neck = 3f * style.sway * sin(2 * p) * (1 - crouch),
                    bob = style.bounce * (6f * air - 1.2f * crouch - 0.8f * land),
                )
            }
            // Hand at the chin (the approved THINK pose), the head tilted and slowly rocking, two small chin taps, weight shifting.
            THINK -> {
                val x = t / period - kotlin.math.floor(t / period)
                val tap = hump(x, 0.55f, 0.68f) + hump(x, 0.7f, 0.83f)
                Joints(
                    shoulderR = 70f + 2f * sin(p), elbowR = 145f - 8f * tap,
                    shoulderL = 12f + 1.5f * sin(p + 1f), elbowL = -6f,
                    hipL = 2f + 0.8f * sin(p), hipR = 2f - 0.8f * sin(p),
                    lean = 1.2f * style.sway * sin(p),
                    neck = 7f + 2.5f * sin(p - 0.8f),
                    bob = 0.5f * style.bounce * (1 - cos(p)) / 2,
                )
            }
        }
    }

    /** The resting key pose shown when Reduce motion is on. */
    val still: Joints get() = when (this) {
        WAVE -> Joints(shoulderR = 142f, elbowR = 25f, lean = -3.5f, neck = -6f)
        CHEER -> Pose.CELEBRATE.joints
        THINK -> Joints(shoulderR = 70f, elbowR = 145f, neck = 7f)
        else -> Joints()
    }
}

/** Smooth 0→1→0 between [a] and [b] of a loop position. */
private fun hump(x: Float, a: Float, b: Float): Float = if (x <= a || x >= b) 0f else sin(PI.toFloat() * (x - a) / (b - a)).let { it * it }

/** Blink for 0.12 s every few seconds; [seed] offsets characters so they don't blink in unison. */
fun blinkAt(t: Float, seed: Int = 0): Boolean = ((t + (seed and 0xFF) * 0.37f) % 3.4f) < 0.12f

/** Joints for the static poses used by M2-era screens (kept for compatibility). */
val Pose.joints: Joints
    get() = Joints(shoulderL = left.first, elbowL = left.second, shoulderR = right.first, elbowR = right.second)

// ------------------------------------------------------------------------------------------------
// Kami: a smaller rig of its own (body, head, two arms, tail, eyes).

/**
 * Kami's joints. Arms are single segments from the shoulder: [armL]/[armR] are angles from straight down
 * (outward positive) and [armLen] their lengths. [tail] wags the tail around its root; [headTilt] tilts the
 * head; [bob] raises the body.
 */
data class KamiJoints(
    val armL: Float = 34f, val armLenL: Float = 7.2f,   // resting: hands on the knees
    val armR: Float = 40f, val armLenR: Float = 7.8f,
    val headTilt: Float = 0f,
    val tail: Float = 0f,
    val bob: Float = 0f,
)

enum class KamiMotion(val period: Float) {
    SIT(2.4f), WAVE(1.2f), CHEER(1.2f);

    fun at(t: Float): KamiJoints {
        val p = 2 * PI.toFloat() * (t / period)
        return when (this) {
            SIT -> KamiJoints(bob = 0.4f * sin(p) + 0.4f, tail = 6f * sin(p), headTilt = 2f * sin(p / 2))
            WAVE -> KamiJoints(armR = 148f + 18f * sin(p * 2), armLenR = 15f, headTilt = -4f, tail = 8f * sin(p), bob = 0.4f)
            CHEER -> KamiJoints(armL = 159f + 8f * sin(p * 2), armLenL = 17f, armR = 159f + 8f * sin(p * 2), armLenR = 17f,
                bob = 3f * abs(sin(p)), tail = 10f * sin(p * 2))
        }
    }

    val still: KamiJoints get() = when (this) {
        SIT -> KamiJoints()
        WAVE -> KamiJoints(armR = 148f, armLenR = 15f, headTilt = -4f)
        CHEER -> KamiJoints(armL = 159f, armLenL = 17f, armR = 159f, armLenR = 17f)
    }
}

/** Animation clock in seconds. Returns [frozen] when given (previews, screenshots, tests). */
@Composable
fun animationTime(frozen: Float? = null): Float {
    if (frozen != null) return frozen
    val t by produceState(0f) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { value = (it - start) / 1_000_000_000f }
    }
    return t
}

/**
 * Animation clock for drawing: read it inside a draw block, so a tick redraws the figure and recomposes nothing. Ticks at
 * most 30 times a second, and stops when the figure leaves the screen or the app goes to the background.
 */
@Composable
fun animationClock(running: Boolean, frozen: Float? = null): State<Float> = produceState(frozen ?: 0f, running, frozen) {
    if (frozen != null) { value = frozen; return@produceState }
    if (!running) return@produceState
    val start = withFrameNanos { it }
    var last = start
    while (true) withFrameNanos { if (it - last >= 30_000_000L) { last = it; value = (it - start) / 1_000_000_000f } }
}

/** True when animation should play: off with Reduce motion, and when a frozen time is given. */
@Composable
fun animate(frozen: Float?): Boolean = frozen != null || !LocalReduceMotion.current
