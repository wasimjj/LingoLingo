package androidx.compose.ui.platform

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { error("No context") }

/** The window's size in dp. */
class Configuration(val screenWidthDp: Int, val screenHeightDp: Int)
val LocalConfiguration = staticCompositionLocalOf { Configuration(390, 844) }
