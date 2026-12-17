package com.multilingo.app.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.multilingo.app.ui.theme.LocalHapticsEnabled
import com.multilingo.app.ui.theme.LocalReduceMotion

/** One short pulse: how strong (0..1) and how long after the pulse before it, in ms. */
class Pulse(val strength: Float, val gap: Int = 0) {
    /** Many phones cannot vary the strength, so a stronger pulse is also a longer one. */
    val ms: Long get() = (10 + 20 * strength).toLong()
}

/** The moments that are felt, and how. Reward moments only: never an ordinary tap or answer, never longer than a third of a second. */
enum class Buzz(vararg val pulses: Pulse) {
    /** Sparks landing, a lesson finished, the day's streak. */
    REWARD(Pulse(.35f)),
    ITEM(Pulse(.35f), Pulse(.6f, 90)),
    ACHIEVEMENT(Pulse(.4f), Pulse(.8f, 100)),
    BOOST(Pulse(.3f), Pulse(.5f, 60), Pulse(.8f, 60)),
    LEVEL(Pulse(.6f), Pulse(.6f, 90), Pulse(1f, 120)),
    /** A perfect lesson, the daily goal, a streak milestone. */
    MILESTONE(Pulse(.6f), Pulse(.9f, 130)),
    RANK_UP(Pulse(.5f), Pulse(.5f, 70)),
    RANK_DOWN(Pulse(.3f));

    /** With reduced motion: one pulse, the strongest. */
    fun single(): List<Pulse> = listOf(Pulse(pulses.maxOf { it.strength }))
}

/** Pause, pulse, pause, pulse… as [VibrationEffect.createWaveform] wants it. */
internal fun List<Pulse>.timings(): LongArray = flatMap { listOf(it.gap.toLong(), it.ms) }.toLongArray()
internal fun List<Pulse>.amplitudes(): IntArray = flatMap { listOf(0, (it.strength * 255).toInt().coerceIn(1, 255)) }.toIntArray()

/**
 * The only place the app vibrates for a reward. Silent without a vibrator, with the app's haptics setting off, or with the phone's own
 * touch feedback off (it is sent as touch feedback, so Android applies that setting).
 */
class HapticFeedbackManager(private val context: Context, private val enabled: Boolean, private val calm: Boolean = false) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator else context.getSystemService(Vibrator::class.java)

    fun play(b: Buzz) {
        val v = vibrator?.takeIf { enabled && it.hasVibrator() } ?: return
        val effect = effect(v, if (calm) b.single() else b.pulses.toList())
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        else if (Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 0) @Suppress("DEPRECATION")
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
    }

    /** The best this phone can do: its own tuned pulses, one of its standard effects, or plain timed pulses. */
    private fun effect(v: Vibrator, p: List<Pulse>): VibrationEffect = when {
        Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(Composition.PRIMITIVE_TICK, Composition.PRIMITIVE_CLICK) ->
            VibrationEffect.startComposition().apply {
                p.forEach { addPrimitive(if (it.strength < .5f) Composition.PRIMITIVE_TICK else Composition.PRIMITIVE_CLICK, it.strength, it.gap) }
            }.compose()
        Build.VERSION.SDK_INT >= 29 && p.size == 1 -> VibrationEffect.createPredefined(
            p[0].strength.let { if (it < .5f) VibrationEffect.EFFECT_TICK else if (it < .8f) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_HEAVY_CLICK })
        else -> VibrationEffect.createWaveform(p.timings(), p.amplitudes(), -1)
    }
}

@Composable
fun rememberHaptics(): HapticFeedbackManager {
    val context = LocalContext.current
    val on = LocalHapticsEnabled.current
    val calm = LocalReduceMotion.current
    return remember(context, on, calm) { HapticFeedbackManager(context, on, calm) }
}
