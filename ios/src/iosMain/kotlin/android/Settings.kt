@file:Suppress("UNUSED_PARAMETER")
package android.provider

import android.content.ContentResolver
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled

object Settings {
    const val ACTION_APPLICATION_DETAILS_SETTINGS = "settings"
    object Global {
        const val ANIMATOR_DURATION_SCALE = "animations"
        /** Asked only for the animation speed: 0 when the phone's "Reduce Motion" is on. */
        fun getFloat(r: ContentResolver, name: String, fallback: Float) = if (UIAccessibilityIsReduceMotionEnabled()) 0f else fallback
    }
}
