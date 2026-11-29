package com.multilingo.app.ui.theme

import android.provider.Settings.Global
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilingo.app.data.Settings

/*
 * M4.1 design system "Soft": calm surfaces with subtle neumorphism. Approved by the owner on 2026-11-29 and used by the whole app. One set of roles for both themes; a component never asks which theme it is in. See docs/M4_DESIGN.md.
 */

@Immutable
data class SoftColors(
    /** Screen background. Cards are one small step away from it; the shadow does the rest. */
    val ground: Color,
    val surface: Color,
    /** Sunk areas: text fields, tracks, the selected segment's groove. */
    val inset: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    /** Main action and "you are here". */
    val accent: Color, val onAccent: Color, val accentSoft: Color, val onAccentSoft: Color,
    /** Completed. */
    val done: Color, val onDone: Color, val doneSoft: Color, val onDoneSoft: Color,
    /** Kami's voice: tips, encouragement, milestones. */
    val guide: Color, val guideSoft: Color, val onGuideSoft: Color,
    /** XP and streak. */
    val warm: Color, val warmSoft: Color, val onWarmSoft: Color,
    val danger: Color,
    val shade: Color,
    val light: Color,
    val edgeTop: Color,
    val edgeBottom: Color,
    /** False in high contrast: borders instead of shadows. */
    val depth: Boolean = true,
)

internal fun softLight(hc: Boolean) = SoftColors(
    ground = if (hc) Color.White else Color(0xFFEDF0F5),
    surface = if (hc) Color.White else Color(0xFFF5F7FA),
    inset = if (hc) Color(0xFFF0F0F0) else Color(0xFFE4E8EF),
    text = if (hc) Color.Black else Color(0xFF1E2936),
    muted = if (hc) Color(0xFF262626) else Color(0xFF536072),
    line = if (hc) Color(0xFF444444) else Color(0xFFD3DAE4),
    accent = if (hc) Color(0xFF17397D) else Color(0xFF3A5FAB), onAccent = Color.White,
    accentSoft = Color(0xFFDEE7F6), onAccentSoft = Color(0xFF213F7A),
    done = if (hc) Color(0xFF0C4A3E) else Color(0xFF2A7062), onDone = Color.White,
    doneSoft = Color(0xFFDCEDE8), onDoneSoft = Color(0xFF1B5347),
    guide = Color(0xFF6A52B8), guideSoft = Color(0xFFE8E3F5), onGuideSoft = Color(0xFF3E2D7C),
    warm = Color(0xFF8A5712), warmSoft = Color(0xFFF4E8D4), onWarmSoft = Color(0xFF6B430C),
    danger = Color(0xFFAE3449),
    shade = Color(0x33708096), light = Color(0xE6FFFFFF), edgeTop = if (hc) Color(0xFF444444) else Color(0xFFFFFFFF),
    edgeBottom = if (hc) Color(0xFF444444) else Color(0xFFDDE3EC), depth = !hc,
)

internal fun softDark(hc: Boolean) = SoftColors(
    ground = if (hc) Color.Black else Color(0xFF181E27),
    surface = if (hc) Color(0xFF0C0C0C) else Color(0xFF212934),
    inset = if (hc) Color(0xFF1C1C1C) else Color(0xFF141920),
    text = if (hc) Color.White else Color(0xFFE5EAF1),
    muted = if (hc) Color(0xFFE6E6E6) else Color(0xFFA4B0C0),
    line = if (hc) Color(0xFFD0D0D0) else Color(0xFF333E4C),
    accent = if (hc) Color(0xFFC2D6FF) else Color(0xFF8FAFEA), onAccent = Color(0xFF0F1F3B),
    accentSoft = Color(0xFF283952), onAccentSoft = Color(0xFFD0DFF9),
    done = if (hc) Color(0xFFB2EBDC) else Color(0xFF7BC5B3), onDone = Color(0xFF0B2A23),
    doneSoft = Color(0xFF203A37), onDoneSoft = Color(0xFFBFE8DD),
    guide = Color(0xFFB9A8F0), guideSoft = Color(0xFF2D2B45), onGuideSoft = Color(0xFFE0D9FA),
    warm = Color(0xFFE0B56C), warmSoft = Color(0xFF38332B), onWarmSoft = Color(0xFFF0D6A8),
    danger = Color(0xFFF09AA8),
    shade = Color(0x73000000), light = Color(0x0FB8CCEC), edgeTop = if (hc) Color(0xFFD0D0D0) else Color(0xFF333E4D),
    edgeBottom = if (hc) Color(0xFFD0D0D0) else Color(0xFF232C38), depth = !hc,
)

/** Seven text roles. Course text takes its direction from its own characters (French stays LTR in an RTL interface). */
object SoftType {
    private fun s(size: Int, line: Int, w: FontWeight, spacing: Float = 0f) = TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = w,
        letterSpacing = spacing.sp, textDirection = TextDirection.Content)
    /** The word or sentence being learned. */
    val learn = s(30, 38, FontWeight.SemiBold, -0.3f)
    val title = s(22, 28, FontWeight.SemiBold, -0.2f)
    val heading = s(17, 23, FontWeight.SemiBold)
    val body = s(16, 23, FontWeight.Normal)
    val strong = s(16, 22, FontWeight.Medium)
    val small = s(14, 20, FontWeight.Normal)
    val label = s(13, 18, FontWeight.Medium)
}

object SoftShape {
    val card = 20.dp
    val control = 14.dp
    val small = 10.dp
}

val LocalSoft = staticCompositionLocalOf { softLight(false) }

/** Wraps the app's theme, so settings (theme, contrast, text size, motion) and every existing component keep working inside. */
@Composable
fun SoftTheme(settings: Settings, content: @Composable () -> Unit) = MultiLingoTheme(settings) { SoftLayer(settings, content) }

/** For one Soft screen inside the app, which already applies [MultiLingoTheme]. */
@Composable
fun SoftLayer(settings: Settings, content: @Composable () -> Unit) {
    val dark = LocalDarkTheme.current
    val c = remember(dark, settings.highContrast) { if (dark) softDark(settings.highContrast) else softLight(settings.highContrast) }
    val resolver = LocalContext.current.contentResolver
    // Android's "Remove animations" counts as reduce motion too, not only the app's own setting.
    val systemOff = remember(resolver) { Global.getFloat(resolver, Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(background = c.ground, surface = c.surface, surfaceVariant = c.inset, outline = c.line,
            onBackground = c.text, onSurface = c.text, onSurfaceVariant = c.muted, primary = c.accent, onPrimary = c.onAccent,
            primaryContainer = c.accentSoft, onPrimaryContainer = c.onAccentSoft, secondary = c.done, onSecondary = c.onDone,
            secondaryContainer = c.accentSoft, onSecondaryContainer = c.onAccentSoft, tertiary = c.guide,
            tertiaryContainer = c.guideSoft, onTertiaryContainer = c.onGuideSoft, outlineVariant = c.line, error = c.danger,
            surfaceBright = c.surface, surfaceDim = c.ground, surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface,
            surfaceContainer = c.surface, surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface),
    ) {
        CompositionLocalProvider(
            LocalSoft provides c, LocalContentColor provides c.text,
            LocalAppColors provides LocalAppColors.current.copy(success = c.done, onSuccess = c.onDone, successContainer = c.doneSoft, danger = c.danger,
                streak = c.warm, xp = c.warm, locked = c.inset),
            LocalReduceMotion provides (settings.reduceMotion || systemOff), content = content,
        )
    }
}
