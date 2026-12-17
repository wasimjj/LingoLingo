package com.multilingo.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * MultiLingo design tokens: clean and modern (M3 owner decision). Neutral canvas, soft accents,
 * subtle borders. Characters bring the personality; the UI brings clarity. See docs/DESIGN_SYSTEM.md.
 */
object Palette {
    // Neutrals, light
    val Canvas = Color(0xFFF4F6F9)      // app background (very light neutral)
    val White = Color(0xFFFFFFFF)       // cards, sheets
    val Grey50 = Color(0xFFF0F2F5)      // light grey fills, inputs
    val Grey100 = Color(0xFFE8EBEF)
    val Grey200 = Color(0xFFDDE1E6)     // subtle borders
    val Grey400 = Color(0xFFB4BBC5)
    val Grey600 = Color(0xFF5B6472)     // secondary text
    val Grey900 = Color(0xFF1F2933)     // soft dark grey text

    // Neutrals, dark (charcoal / blue-grey)
    val Ink950 = Color(0xFF13171C)      // background
    val Ink900 = Color(0xFF1B2027)      // cards
    val Ink850 = Color(0xFF222831)
    val Ink800 = Color(0xFF29303A)      // muted fills
    val Ink700 = Color(0xFF353D48)      // borders
    val Ink300 = Color(0xFFA9B2BE)      // secondary text
    val Ink100 = Color(0xFFE7EAEE)      // text

    // Accents: light theme (readable with white) and dark theme (soft bright)
    val Blue600 = Color(0xFF2B65D9); val Blue50 = Color(0xFFE8F0FD); val Blue900 = Color(0xFF0E2D63)
    val Blue300 = Color(0xFF7FAAFF); val Blue800d = Color(0xFF1D3358); val Blue100 = Color(0xFFDCE7FF)
    val Green700 = Color(0xFF1C7A52); val Green50 = Color(0xFFE4F4EC); val Green900 = Color(0xFF0A3B26)
    val Green300 = Color(0xFF63CF9C); val Green800d = Color(0xFF173B2C); val Green100 = Color(0xFFCFF2E1)
    // Kami's violet: brand accent for the guide, tips and achievements
    val Violet600 = Color(0xFF6548D6); val Violet50 = Color(0xFFF0ECFD); val Violet900 = Color(0xFF2A1B6B)
    val Violet300 = Color(0xFFBBA9FF); val Violet800d = Color(0xFF2B2747); val Violet100 = Color(0xFFE6E0FF)
    val Teal500 = Color(0xFF2BB3A8)     // Kami's belly
    val Apricot400 = Color(0xFFFFA45C)  // Kami's scarf
    val Red600 = Color(0xFFC6364F); val Red50 = Color(0xFFFDE8EC)
    val Red300 = Color(0xFFFF8E9F); val Red800d = Color(0xFF47202A)
    val Amber700 = Color(0xFF9A5B00)    // XP text, light
    val Amber300 = Color(0xFFFFC24D)    // XP text dark, stars
    val Orange500 = Color(0xFFE8640E)   // streak flame (3:1 on white and canvas)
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

/**
 * Motion durations in ms and easings (docs/UI_MOTION_PROPOSAL.md). All animation is skipped when reduce-motion is on.
 * QUICK: press, selection. STANDARD: exercise swap, panels, tabs. EMPHASIS: screen push and pop, unlocks. REWARD: count-ups, fills.
 */
object Motion {
    const val QUICK = 120
    const val STANDARD = 240
    const val EMPHASIS = 360
    const val REWARD = 700
    const val SHORT = 150
    const val MEDIUM = 250
    const val LONG = 400
    const val PULSE = 1200
    /** Things arriving: fast start, long gentle stop. */
    val Enter = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** Things leaving: gentle start, quick end. */
    val Exit = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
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
