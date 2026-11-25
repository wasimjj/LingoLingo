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

internal fun lightScheme(hc: Boolean): ColorScheme = lightColorScheme(
    primary = if (hc) Palette.Violet700 else Palette.Violet600,
    onPrimary = Color.White,
    primaryContainer = Palette.Violet100,
    onPrimaryContainer = Palette.Violet900,
    secondary = Palette.Teal700,
    onSecondary = Color.White,
    secondaryContainer = Palette.Teal100,
    onSecondaryContainer = Color(0xFF00363A),
    tertiary = Palette.Apricot400,
    onTertiary = Palette.Apricot900,
    tertiaryContainer = Palette.Apricot100,
    onTertiaryContainer = Palette.Apricot900,
    background = if (hc) Color.White else Palette.Cream50,
    onBackground = if (hc) Color.Black else Palette.Ink900,
    surface = Color.White,
    onSurface = if (hc) Color.Black else Palette.Ink900,
    surfaceVariant = if (hc) Color(0xFFEDEDED) else Palette.Lilac100,
    onSurfaceVariant = if (hc) Color(0xFF1A1A1A) else Palette.Ink600,
    outline = if (hc) Color(0xFF222222) else Palette.Lilac300,
    error = Palette.Rose600,
)

internal fun darkScheme(hc: Boolean): ColorScheme = darkColorScheme(
    primary = if (hc) Color(0xFFDCD3FF) else Palette.Violet300,
    onPrimary = Palette.Violet900,
    primaryContainer = Color(0xFF3B2A86),
    onPrimaryContainer = Palette.Violet100,
    secondary = Palette.Teal300,
    onSecondary = Color(0xFF00363A),
    secondaryContainer = Color(0xFF0B4F52),
    onSecondaryContainer = Palette.Teal100,
    tertiary = Color(0xFFFFC08A),
    onTertiary = Palette.Apricot900,
    tertiaryContainer = Color(0xFF5C3310),
    onTertiaryContainer = Palette.Apricot100,
    background = if (hc) Color.Black else Palette.Night950,
    onBackground = if (hc) Color.White else Palette.Night100,
    surface = if (hc) Color(0xFF0A0A0A) else Palette.Night900,
    onSurface = if (hc) Color.White else Palette.Night100,
    surfaceVariant = if (hc) Color(0xFF262626) else Palette.Night800,
    onSurfaceVariant = if (hc) Color(0xFFF0F0F0) else Palette.Night300,
    outline = if (hc) Color(0xFFEEEEEE) else Color(0xFF4A4370),
    error = Palette.Rose300,
)

internal fun lightAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF005A30) else Palette.Leaf700,
    onSuccess = Color.White,
    successContainer = Palette.Leaf100,
    danger = if (hc) Color(0xFF9E0024) else Palette.Rose600,
    onDanger = Color.White,
    dangerContainer = Palette.Rose100,
    streak = Palette.Flame500,
    xp = Palette.Gold700,
    star = Palette.Gold400,
    locked = Palette.Stone300,
    outlineStrong = if (hc) Color.Black else Palette.Lilac300,
)

internal fun darkAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF7DFFC0) else Palette.Leaf300,
    onSuccess = Color(0xFF00281A),
    successContainer = Color(0xFF123D2C),
    danger = if (hc) Color(0xFFFFA3B6) else Palette.Rose300,
    onDanger = Color(0xFF3A0010),
    dangerContainer = Color(0xFF4D1726),
    streak = Color(0xFFFF8F4D),
    xp = Palette.Gold400,
    star = Palette.Gold400,
    locked = Palette.Stone700,
    outlineStrong = if (hc) Color.White else Color(0xFF5A5480),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold),
        labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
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
