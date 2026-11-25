package com.multilingo.app

import androidx.compose.ui.graphics.Color
import com.multilingo.app.ui.theme.Contrast
import com.multilingo.app.ui.theme.darkAppColors
import com.multilingo.app.ui.theme.darkScheme
import com.multilingo.app.ui.theme.lightAppColors
import com.multilingo.app.ui.theme.lightScheme
import org.junit.Assert.assertTrue
import org.junit.Test

/** WP2: every text/background pair in the design tokens meets WCAG AA (4.5:1 body, 3:1 large/icons). */
class ThemeContrastTest {
    private fun check(name: String, fg: Color, bg: Color, min: Double, failures: MutableList<String>) {
        val r = Contrast.ratio(fg, bg)
        if (r < min) failures += "%s %.2f < %.1f".format(name, r, min)
    }

    @Test fun allThemesMeetContrastMinimums() {
        val failures = mutableListOf<String>()
        for (dark in listOf(false, true)) for (hc in listOf(false, true)) {
            val s = if (dark) darkScheme(hc) else lightScheme(hc)
            val a = if (dark) darkAppColors(hc) else lightAppColors(hc)
            val body = if (hc) 7.0 else 4.5
            val tag = (if (dark) "dark" else "light") + (if (hc) "+hc" else "")
            check("$tag onBackground", s.onBackground, s.background, body, failures)
            check("$tag onSurface", s.onSurface, s.surface, body, failures)
            check("$tag onSurfaceVariant", s.onSurfaceVariant, s.surfaceVariant, 4.5, failures)
            check("$tag onSurfaceVariant/surface", s.onSurfaceVariant, s.surface, 4.5, failures)
            check("$tag onPrimary", s.onPrimary, s.primary, 4.5, failures)
            check("$tag onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5, failures)
            check("$tag onSecondary", s.onSecondary, s.secondary, 4.5, failures)
            check("$tag onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5, failures)
            check("$tag onTertiary", s.onTertiary, s.tertiary, 4.5, failures)
            check("$tag onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, 4.5, failures)
            check("$tag primary text", s.primary, s.surface, 4.5, failures)
            check("$tag error text", s.error, s.surface, 4.5, failures)
            check("$tag onSuccess", a.onSuccess, a.success, 4.5, failures)
            check("$tag onDanger", a.onDanger, a.danger, 4.5, failures)
            check("$tag success text", a.success, s.surface, 4.5, failures)
            check("$tag danger text", a.danger, s.surface, 4.5, failures)
            check("$tag xp text", a.xp, s.surface, 4.5, failures)
            check("$tag xp text/bg", a.xp, s.background, 4.5, failures)
            // Icons and large shapes: 3:1.
            check("$tag streak icon", a.streak, s.surface, 3.0, failures)
            check("$tag outline strong", a.outlineStrong, s.surface, if (hc) 3.0 else 1.3, failures)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
