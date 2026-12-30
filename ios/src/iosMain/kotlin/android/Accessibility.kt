package android.view.accessibility

import platform.UIKit.UIAccessibilityIsVoiceOverRunning

object AccessibilityManager { val isTouchExplorationEnabled: Boolean get() = UIAccessibilityIsVoiceOverRunning() }
