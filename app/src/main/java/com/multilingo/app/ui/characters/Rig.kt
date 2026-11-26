package com.multilingo.app.ui.characters

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import com.multilingo.app.ui.theme.LocalReduceMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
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

/** Shared animations. Each is a pure function of time, so it can be previewed or tested frame by frame. */
enum class Motion(val period: Float) {
    IDLE(3.6f), WALK(1.2f), WAVE(1.2f);

    /** Joints at [t] seconds. Same code for every body type. */
    fun at(t: Float): Joints {
        val p = 2 * PI.toFloat() * (t / period)
        return when (this) {
            // Calm breathing and a slow head sway.
            IDLE -> Joints(
                shoulderL = 12f + 1.5f * sin(p), shoulderR = 12f + 1.5f * sin(p),
                neck = 2.5f * sin(p / 2), bob = 0.5f * sin(p * 2) + 0.5f,
            )
            // Front-view walk cycle: legs lift in turn (hip + knee), arms swing against the legs,
            // the body sways towards the standing leg and rises as the legs pass.
            WALK -> {
                val liftL = max(0f, sin(p)); val liftR = max(0f, -sin(p))
                Joints(
                    hipL = 2f + 22f * liftL, kneeL = -50f * liftL,
                    hipR = 2f + 22f * liftR, kneeR = -50f * liftR,
                    shoulderL = 12f + 9f * sin(p + PI.toFloat()), elbowL = -8f - 14f * liftR,
                    shoulderR = 12f + 9f * sin(p), elbowR = -8f - 14f * liftL,
                    lean = 3f * sin(p), neck = -1.5f * sin(p),
                    bob = 1.2f * abs(sin(p + PI.toFloat() / 2)),
                )
            }
            // Raised right arm, forearm waving twice per cycle; friendly head tilt.
            WAVE -> Joints(
                shoulderR = 140f, elbowR = 18f + 26f * sin(p * 2),
                neck = -5f, bob = 0.4f * sin(p) + 0.4f,
            )
        }
    }

    /** The resting key pose shown when Reduce motion is on. */
    val still: Joints get() = when (this) { WAVE -> Joints(shoulderR = 140f, elbowR = 25f, neck = -5f); else -> Joints() }
}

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

/** True when animation should play: off with Reduce motion, and when a frozen time is given. */
@Composable
fun animate(frozen: Float?): Boolean = frozen != null || !LocalReduceMotion.current
