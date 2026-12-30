package com.multilingo.app.ui.components

import android.content.Context
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** The only place the app vibrates for a reward. The phone's own "System Haptics" setting is applied by iOS. */
@Suppress("UNUSED_PARAMETER")
class HapticFeedbackManager(context: Context, private val enabled: Boolean, private val calm: Boolean = false) {
    fun play(b: Buzz) {
        if (!enabled) return
        var at = 0L
        for (p in if (calm) b.single() else b.pulses.toList()) {
            at += p.gap
            dispatch_after(dispatch_time(DISPATCH_TIME_NOW, at * NSEC_PER_MSEC.toLong()), dispatch_get_main_queue()) {
                UIImpactFeedbackGenerator(if (p.strength < .5f) UIImpactFeedbackStyle.UIImpactFeedbackStyleLight else UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium)
                    .impactOccurredWithIntensity(p.strength.toDouble())
            }
            at += p.ms
        }
    }
}
