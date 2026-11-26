package com.multilingo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode

/** Colors outside Material's scheme: feedback, streak and XP accents. */
@Immutable
data class AppColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val streak: Color,
    val xp: Color,
    /** Filled stars and XP bars (decorative; not used for text). */
    val star: Color,
    val locked: Color,
    val outlineStrong: Color,
)

val LocalAppColors = staticCompositionLocalOf { lightAppColors(false) }
val LocalDarkTheme = staticCompositionLocalOf { false }
/** When true, components skip non-essential animation. */
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalHapticsEnabled = staticCompositionLocalOf { true }

internal fun lightScheme(hc: Boolean): ColorScheme {
    val text = if (hc) Color.Black else Palette.Grey900
    val muted = if (hc) Color(0xFF1A1A1A) else Palette.Grey600
    return lightColorScheme(
        primary = if (hc) Color(0xFF0B3EA8) else Palette.Blue600,
        onPrimary = Color.White,
        primaryContainer = Palette.Blue50,
        onPrimaryContainer = Palette.Blue900,
        inversePrimary = Palette.Blue300,
        secondary = if (hc) Color(0xFF005A35) else Palette.Green700,
        onSecondary = Color.White,
        secondaryContainer = Palette.Green50,
        onSecondaryContainer = Palette.Green900,
        tertiary = Palette.Violet600,
        onTertiary = Color.White,
        tertiaryContainer = Palette.Violet50,
        onTertiaryContainer = Palette.Violet900,
        background = if (hc) Color.White else Palette.Canvas,
        onBackground = text,
        surface = Palette.White,
        onSurface = text,
        surfaceVariant = Palette.Grey50,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        outline = if (hc) Color(0xFF333333) else Palette.Grey200,
        outlineVariant = Palette.Grey100,
        error = Palette.Red600,
        onError = Color.White,
        errorContainer = Palette.Red50,
        onErrorContainer = Color(0xFF5C0F1E),
        surfaceBright = Palette.White,
        surfaceDim = Palette.Grey100,
        surfaceContainerLowest = Palette.White,
        surfaceContainerLow = Palette.White,
        surfaceContainer = Palette.White,
        surfaceContainerHigh = Palette.Grey50,
        surfaceContainerHighest = Palette.Grey100,
    )
}

internal fun darkScheme(hc: Boolean): ColorScheme {
    val text = if (hc) Color.White else Palette.Ink100
    val muted = if (hc) Color(0xFFF0F0F0) else Palette.Ink300
    return darkColorScheme(
        primary = if (hc) Color(0xFFB9D0FF) else Palette.Blue300,
        onPrimary = Color(0xFF0A1F45),
        primaryContainer = Palette.Blue800d,
        onPrimaryContainer = Palette.Blue100,
        inversePrimary = Palette.Blue600,
        secondary = if (hc) Color(0xFF9BF0C6) else Palette.Green300,
        onSecondary = Color(0xFF032E1B),
        secondaryContainer = Palette.Green800d,
        onSecondaryContainer = Palette.Green100,
        tertiary = Palette.Violet300,
        onTertiary = Color(0xFF221556),
        tertiaryContainer = Palette.Violet800d,
        onTertiaryContainer = Palette.Violet100,
        background = if (hc) Color.Black else Palette.Ink950,
        onBackground = text,
        surface = if (hc) Color(0xFF0B0B0B) else Palette.Ink900,
        onSurface = text,
        surfaceVariant = if (hc) Color(0xFF242424) else Palette.Ink800,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        outline = if (hc) Color(0xFFE0E0E0) else Palette.Ink700,
        outlineVariant = Palette.Ink800,
        error = Palette.Red300,
        onError = Color(0xFF3A0010),
        errorContainer = Palette.Red800d,
        onErrorContainer = Color(0xFFFFD9DF),
        surfaceBright = Palette.Ink800,
        surfaceDim = Palette.Ink950,
        surfaceContainerLowest = Palette.Ink950,
        surfaceContainerLow = Palette.Ink900,
        surfaceContainer = Palette.Ink900,
        surfaceContainerHigh = Palette.Ink850,
        surfaceContainerHighest = Palette.Ink800,
    )
}

internal fun lightAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF005A35) else Palette.Green700,
    onSuccess = Color.White,
    successContainer = Palette.Green50,
    danger = if (hc) Color(0xFF9E0024) else Palette.Red600,
    onDanger = Color.White,
    dangerContainer = Palette.Red50,
    streak = Palette.Orange500,
    xp = Palette.Amber700,
    star = Palette.Amber300,
    locked = Palette.Grey200,
    outlineStrong = if (hc) Color.Black else Palette.Grey400,
)

internal fun darkAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF9BF0C6) else Palette.Green300,
    onSuccess = Color(0xFF032E1B),
    successContainer = Palette.Green800d,
    danger = if (hc) Color(0xFFFFB3C0) else Palette.Red300,
    onDanger = Color(0xFF3A0010),
    dangerContainer = Palette.Red800d,
    streak = Color(0xFFFF9150),
    xp = Palette.Amber300,
    star = Palette.Amber300,
    locked = Palette.Ink700,
    outlineStrong = if (hc) Color.White else Color(0xFF56606D),
)

// Clean, professional type: semibold headings, regular body, sentence-case buttons.
private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    ).withContentDirection()
}

/**
 * Each paragraph takes its direction from its own first strong character, not from the layout. Course
 * content in a left-to-right language stays left-to-right (punctuation at the end) inside a right-to-left
 * interface, and the other way round.
 */
private fun Typography.withContentDirection(): Typography {
    fun TextStyle.c() = copy(textDirection = TextDirection.Content)
    return copy(
        displayLarge = displayLarge.c(), displayMedium = displayMedium.c(), displaySmall = displaySmall.c(),
        headlineLarge = headlineLarge.c(), headlineMedium = headlineMedium.c(), headlineSmall = headlineSmall.c(),
        titleLarge = titleLarge.c(), titleMedium = titleMedium.c(), titleSmall = titleSmall.c(),
        bodyLarge = bodyLarge.c(), bodyMedium = bodyMedium.c(), bodySmall = bodySmall.c(),
        labelLarge = labelLarge.c(), labelMedium = labelMedium.c(), labelSmall = labelSmall.c(),
    )
}

@Composable
fun MultiLingoTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val hc = settings.highContrast
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalAppColors provides if (dark) darkAppColors(hc) else lightAppColors(hc),
        LocalReduceMotion provides settings.reduceMotion,
        LocalDarkTheme provides dark,
        LocalHapticsEnabled provides settings.haptics,
        // In-app text size multiplies the system font scale.
        LocalDensity provides Density(density.density, density.fontScale * settings.textScale),
    ) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme(hc) else lightScheme(hc),
            typography = AppTypography,
            content = content,
        )
    }
}
