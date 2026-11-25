package com.multilingo.app.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.CharacterFrame
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.KamiMessage
import com.multilingo.app.ui.components.LessonNode
import com.multilingo.app.ui.components.LevelBanner
import com.multilingo.app.ui.components.NodeVisual
import com.multilingo.app.ui.components.ProgressRing
import com.multilingo.app.ui.components.SpeechBubble
import com.multilingo.app.ui.components.StarRating
import com.multilingo.app.ui.components.StatChip
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.MultiLingoTheme
import com.multilingo.app.ui.theme.Radius
import com.multilingo.app.ui.theme.Spacing

/**
 * Debug-only catalogue of the WP2 design system, used for review screenshots. Sample copy here is
 * developer text and never ships (this source set is not in release builds).
 * Extras: theme=light|dark, hc=true|false, section=top|bottom.
 */
class DesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dark = intent.getStringExtra("theme") == "dark"
        val hc = intent.getStringExtra("hc") == "true"
        val settings = Settings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, highContrast = hc)
        setContent { MultiLingoTheme(settings) { Gallery() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Gallery() {
    val s = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Text("Design system · Style B", style = MaterialTheme.typography.headlineMedium, color = s.onBackground)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            listOf("primary" to s.primary, "secondary" to s.secondary, "tertiary" to s.tertiary, "success" to app.success,
                "danger" to app.danger, "xp" to app.xp, "star" to app.star, "streak" to app.streak, "surface" to s.surface,
                "variant" to s.surfaceVariant).forEach { (n, c) -> Swatch(n, c) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            StatChip(R.drawable.ic_flame, "12", app.streak, "12 day streak")
            StatChip(R.drawable.ic_bolt, "340", app.xp, "340 XP")
            StarRating(2)
        }
        LevelBanner("Level 3 · A1.1", "Around town", 0.45f, ringCenter = "45%")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            LessonNode(NodeVisual.COMPLETED, "Greetings", {}, stars = 3)
            LessonNode(NodeVisual.CURRENT, "Ordering", {})
            LessonNode(NodeVisual.AVAILABLE, "Numbers", {}, color = s.secondary)
            LessonNode(NodeVisual.LOCKED, "Checkpoint", {})
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            listOf("Tina", "James", "Lucas", "Sarah", "David").forEach { CharacterFrame(it, null) }
            ProgressRing(0.7f, size = 56.dp) { Text("7/10", style = MaterialTheme.typography.labelLarge, color = s.onSurface) }
        }
        SpeechBubble(false, speaker = { CharacterFrame("James", null, size = 40.dp) }) { Text("Bonjour ! Vous désirez ?") }
        SpeechBubble(true) { Text("Un café, s'il vous plaît.") }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            ChunkyButton("Continue", {}, style = ButtonStyle.PRIMARY)
            ChunkyButton("Check", {}, style = ButtonStyle.SUCCESS)
            ChunkyButton("Quit", {}, style = ButtonStyle.DANGER)
        }
        KamiMessage("Nothing to review yet", "Finish a lesson and Kami will bring your words back at the right time.")
    }
}

@Composable
private fun Swatch(name: String, c: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(Radius.m)).background(c))
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
    }
}
