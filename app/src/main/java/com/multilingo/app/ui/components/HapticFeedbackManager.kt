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
