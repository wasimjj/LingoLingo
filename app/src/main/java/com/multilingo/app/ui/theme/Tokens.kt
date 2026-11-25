package com.multilingo.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * MultiLingo design tokens (Style B, "warm storybook game"). Components read only these and the
 * Material colour scheme built from them. See docs/DESIGN_SYSTEM.md.
 */
object Palette {
    // Brand
    val Violet600 = Color(0xFF5B3FD0)   // primary (light)
    val Violet700 = Color(0xFF4A2FB8)   // pressed / high contrast
    val Violet100 = Color(0xFFEDE7FF)   // primary container (light)
    val Violet900 = Color(0xFF1E1250)
    val Violet300 = Color(0xFFB9A8FF)   // primary (dark)
    val Teal700 = Color(0xFF0E7377)     // secondary (light, readable with white)
    val Teal100 = Color(0xFFD3F3F1)
    val Teal300 = Color(0xFF6ED6D2)     // secondary (dark)
    val Apricot400 = Color(0xFFFFA45C)  // tertiary: Kami's scarf, highlights
    val Apricot100 = Color(0xFFFFE8D4)
    val Apricot900 = Color(0xFF3D1F00)

    // Neutrals (warm cream in light, deep indigo in dark)
    val Cream50 = Color(0xFFFFF9F1)
    val Ink900 = Color(0xFF1F1A33)
    val Ink600 = Color(0xFF574F70)
    val Lilac100 = Color(0xFFF2ECFB)
    val Lilac300 = Color(0xFFD8CEF0)
    val Night950 = Color(0xFF13101F)
    val Night900 = Color(0xFF1C1830)
    val Night800 = Color(0xFF282244)
    val Night100 = Color(0xFFEDEAF7)
    val Night300 = Color(0xFFC0B9DA)

    // Feedback and game accents
    val Leaf700 = Color(0xFF1E7A4B)     // success text/buttons (light)
    val Leaf100 = Color(0xFFD8F3E4)
    val Leaf300 = Color(0xFF6FD9A2)     // success (dark)
    val Rose600 = Color(0xFFC92A52)     // danger (light)
    val Rose100 = Color(0xFFFFE1E8)
    val Rose300 = Color(0xFFFF8AA6)     // danger (dark)
    val Flame500 = Color(0xFFF26A1B)    // streak icon
    val Gold700 = Color(0xFF9A6A00)     // XP text on light backgrounds
    val Gold400 = Color(0xFFFFC53D)     // XP fills / stars
    val Stone300 = Color(0xFFCFC8DD)    // locked (light)
    val Stone700 = Color(0xFF453E5E)    // locked (dark)
}

object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
}

object Radius {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val pill = 999.dp
}

/** Motion durations in ms. All animation is skipped when reduce-motion is on. */
object Motion {
    const val SHORT = 150
    const val MEDIUM = 250
    const val LONG = 400
    const val PULSE = 1200
}

/** Minimum touch target and the "lip" depth of game buttons and nodes. */
object Sizes {
    val touch = 48.dp
    val lip = 4.dp
    val node = 72.dp
    val portraitS = 40.dp
    val portraitM = 64.dp
    val portraitL = 120.dp
}

/** WCAG relative luminance / contrast ratio, used by the token contrast test. */
object Contrast {
    private fun channel(c: Float): Double = if (c <= 0.03928f) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    fun ratio(a: Color, b: Color): Double {
        val (l1, l2) = luminance(a) to luminance(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }
}
