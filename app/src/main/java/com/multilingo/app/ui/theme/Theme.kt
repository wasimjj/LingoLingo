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
    val dangerContainer: Color,
    val streak: Color,
    val xp: Color,
    val locked: Color,
    val outlineStrong: Color,
)

val LocalAppColors = staticCompositionLocalOf { lightAppColors(false) }
/** When true, components skip non-essential animation. */
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalHapticsEnabled = staticCompositionLocalOf { true }

private val Indigo = Color(0xFF5B4BDB)
private val IndigoDark = Color(0xFF3A2DA8)
private val Amber = Color(0xFFFFB547)
private val Teal = Color(0xFF12A579)
private val Coral = Color(0xFFE5484D)

private fun lightScheme(hc: Boolean): ColorScheme = lightColorScheme(
    primary = if (hc) IndigoDark else Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E0FF),
    onPrimaryContainer = Color(0xFF1C1260),
    secondary = Amber,
    onSecondary = Color(0xFF3A2500),
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF3A2500),
    background = if (hc) Color.White else Color(0xFFF7F5FF),
    onBackground = if (hc) Color.Black else Color(0xFF1B1830),
    surface = Color.White,
    onSurface = if (hc) Color.Black else Color(0xFF1B1830),
    surfaceVariant = if (hc) Color(0xFFE6E6E6) else Color(0xFFECE9FB),
    onSurfaceVariant = if (hc) Color(0xFF1A1A1A) else Color(0xFF55516E),
    outline = if (hc) Color(0xFF222222) else Color(0xFFD5D1EA),
    error = Coral,
)

private fun darkScheme(hc: Boolean): ColorScheme = darkColorScheme(
    primary = if (hc) Color(0xFFC9C2FF) else Color(0xFF9A8FFF),
    onPrimary = Color(0xFF14104A),
    primaryContainer = Color(0xFF332A80),
    onPrimaryContainer = Color(0xFFE4E0FF),
    secondary = Amber,
    onSecondary = Color(0xFF3A2500),
    secondaryContainer = Color(0xFF5A3D00),
    onSecondaryContainer = Color(0xFFFFE7C2),
    background = if (hc) Color.Black else Color(0xFF14121F),
    onBackground = if (hc) Color.White else Color(0xFFECEAF7),
    surface = if (hc) Color(0xFF0A0A0A) else Color(0xFF1F1C30),
    onSurface = if (hc) Color.White else Color(0xFFECEAF7),
    surfaceVariant = if (hc) Color(0xFF262626) else Color(0xFF2A2641),
    onSurfaceVariant = if (hc) Color(0xFFF0F0F0) else Color(0xFFBDB8D6),
    outline = if (hc) Color(0xFFEEEEEE) else Color(0xFF423D5E),
    error = Color(0xFFFF6B6F),
)

private fun lightAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF00703F) else Teal,
    onSuccess = Color.White,
    successContainer = Color(0xFFD9F5EA),
    danger = if (hc) Color(0xFFB00020) else Coral,
    dangerContainer = Color(0xFFFFE1E1),
    streak = Color(0xFFFF8A1F),
    xp = Color(0xFFE2A400),
    locked = Color(0xFFC9C6D6),
    outlineStrong = if (hc) Color.Black else Color(0xFFBEB8E0),
)

private fun darkAppColors(hc: Boolean) = AppColors(
    success = if (hc) Color(0xFF5CFFB0) else Color(0xFF3DD69E),
    onSuccess = Color(0xFF00281A),
    successContainer = Color(0xFF113D2F),
    danger = if (hc) Color(0xFFFF8A8A) else Color(0xFFFF6B6F),
    dangerContainer = Color(0xFF4A1A1E),
    streak = Color(0xFFFF9D45),
    xp = Color(0xFFFFCB3D),
    locked = Color(0xFF3F3A57),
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
