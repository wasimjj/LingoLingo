package com.multilingo.app.ui.components

import android.content.Context
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UIKit.UISelectionFeedbackGenerator
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSEC_PER_MSEC
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

// Kept and woken up before use: one made for a single pulse comes late or not at all. Light ones are not felt through a case.
private val medium by lazy { UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium) }
private val heavy by lazy { UIImpactFeedbackGenerator(UIImpactFeedbackStyle.UIImpactFeedbackStyleHeavy) }
private val detent by lazy { UISelectionFeedbackGenerator() } // what iOS's own wheels tick with

/** The only place the app vibrates. The phone's own "System Haptics" setting is applied by iOS. */
@Suppress("UNUSED_PARAMETER")
class HapticFeedbackManager(context: Context, private val enabled: Boolean, private val calm: Boolean = false) {
    fun play(b: Buzz) {
        if (!enabled) return
        if (b == Buzz.SCROLL) { detent.selectionChanged(); return detent.prepare() }
        medium.prepare(); heavy.prepare()
        var at = 0L
        for (p in if (calm) b.single() else b.pulses.toList()) {
            at += p.gap
            dispatch_after(dispatch_time(DISPATCH_TIME_NOW, at * NSEC_PER_MSEC.toLong()), dispatch_get_main_queue()) {
                // 0..1 is Android's scale; below about half, an iPhone's pulse is not noticed.
                (if (p.strength < .5f) medium else heavy).impactOccurredWithIntensity(.5 + .5 * p.strength)
            }
            at += p.ms
        }
    }
}
