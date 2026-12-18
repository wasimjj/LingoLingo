package com.multilingo.app.debug

import com.multilingo.app.ui.components.breathe
import com.multilingo.app.ui.components.flicker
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.Settings
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.ui.characters.AnimatedKami
import com.multilingo.app.ui.characters.AnimatedStickman
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.KamiMotion
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.characters.MotionStyle
import com.multilingo.app.ui.characters.StickmanFrame
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Kami
import com.multilingo.app.ui.characters.KamiAvatar
import com.multilingo.app.ui.characters.KamiPose
import com.multilingo.app.ui.characters.Pose
import com.multilingo.app.ui.characters.Stickman
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.KamiMessage
import com.multilingo.app.ui.components.LessonNode
import com.multilingo.app.ui.components.LevelBanner
import com.multilingo.app.ui.components.NodeVisual
import com.multilingo.app.ui.components.ProgressRing
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.SpeechBubble
import com.multilingo.app.ui.components.StarRating
import com.multilingo.app.ui.components.StatChip
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.MultiLingoTheme
import com.multilingo.app.ui.theme.Radius
import com.multilingo.app.ui.theme.Spacing

/**
 * Debug-only design previews for owner review (never in release builds; sample copy is developer text).
 * Extras: theme=light|dark, hc=true|false, screen=gallery|characters|animation|frames|kami|kamianim (concept=A|B|C)|home|map|lesson|vocab|conversation|tutor|profile,
 * t=<seconds> freezes the animation clock (exact frames for screenshots).
 */
class DesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val dark = intent.getStringExtra("theme") == "dark"
        val hc = intent.getStringExtra("hc") == "true"
        val screen = intent.getStringExtra("screen") ?: "gallery"
        val frozen = intent.getStringExtra("t")?.toFloatOrNull()
        val concept = when (intent.getStringExtra("concept")) { "B" -> KamiConcept.BIG_EYES; "C" -> KamiConcept.MINIMAL; else -> KamiConcept.CLASSIC }
        val settings = Settings(theme = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, highContrast = hc)
        setContent {
            MultiLingoTheme(settings) {
                when (screen) {
                    "characters" -> CharacterSheet()
                    "animation" -> AnimationDemo(frozen)
                    "frames" -> FrameStrips()
                    "ambient" -> AmbientDemo()
                    "kami" -> KamiComparison(frozen)
                    "kamianim" -> KamiConceptDemo(concept, frozen)
                    "gallery" -> Gallery()
                    else -> ScreenPreview(screen)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Gallery() {
    val s = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Text("Design system", style = MaterialTheme.typography.headlineSmall, color = s.onBackground)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            listOf("primary" to s.primary, "secondary" to s.secondary, "brand" to s.tertiary, "success" to app.success,
                "danger" to app.danger, "xp" to app.xp, "star" to app.star, "streak" to app.streak, "canvas" to s.background,
                "card" to s.surface, "fill" to s.surfaceVariant, "border" to s.outline).forEach { (n, c) -> Swatch(n, c) }
        }
        Text("Headline · Title · Body", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        Text("Body text is soft dark grey on a light neutral canvas. Secondary text is muted.", color = s.onBackground)
        Text("Secondary text, captions and metadata.", color = s.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            ChunkyButton("Continue", {}); ChunkyButton("Check", {}, style = ButtonStyle.SUCCESS); ChunkyButton("Skip", {}, style = ButtonStyle.OUTLINE)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            StatChip(R.drawable.ic_flame, "12", app.streak, "12 day streak"); StatChip(R.drawable.ic_bolt, "340", app.xp, "340 XP"); StarRating(2)
        }
        SectionCard("Card title") { Text("Cards are white with a hairline border and 12 dp corners.", color = s.onSurfaceVariant) }
        KamiMessage("Tip from Kami", "Say the word out loud after you hear it. It helps you remember.")
    }
}

@Composable
private fun Swatch(name: String, c: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(Radius.s)).background(c)
            .then(Modifier.padding(0.dp)))
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onBackground)
    }
}

/** WP5 comparison sheet: the five characters, their expressions and poses, and Kami. */
@Composable
private fun CharacterSheet() {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Text("Characters · comparison sheet", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        SectionCard {
            Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                Cast.all.forEach { Stickman(it, Modifier.weight(1f).height(150.dp), Expression.HAPPY, widthUnits = 46f) }
                Kami(Modifier.weight(0.8f).height(80.dp), Expression.HAPPY, KamiPose.WAVE)
            }
            Row(Modifier.fillMaxWidth()) {
                (Cast.all.map { it.name to buildLabel(it.id) } + ("Kami" to "Mascot")).forEachIndexed { i, (n, b) ->
                    Column(Modifier.weight(if (i == 5) 0.8f else 1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(n, style = MaterialTheme.typography.titleSmall, color = s.onSurface)
                        Text(b, style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        SectionCard("Expressions") {
            Text("neutral · happy · sad · confused · thinking · surprised · encouraging", style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant)
            (Cast.all).forEach { look ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Expression.entries.forEach { CharacterAvatar(look, size = 44.dp, expression = it) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Expression.entries.forEach { KamiAvatar(size = 44.dp, expression = it) }
            }
        }
        SectionCard("Poses (same rig for every body type)") {
            Text("idle · wave · talk · explain · think · celebrate", style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant)
            // Three per row so outstretched arms never overlap the next figure.
            listOf(Cast.james to Expression.NEUTRAL, Cast.david to Expression.ENCOURAGING, Cast.lucas to Expression.HAPPY).forEach { (look, ex) ->
                Text(look.name, style = MaterialTheme.typography.titleSmall, color = s.onSurface)
                Pose.entries.chunked(3).forEach { poses ->
                    Row(Modifier.fillMaxWidth().height(130.dp), verticalAlignment = Alignment.Bottom) {
                        poses.forEach { Stickman(look, Modifier.weight(1f).height(130.dp), ex, it) }
                    }
                }
            }
        }
        SectionCard("Kami · sit · wave · cheer") {
            Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                Kami(Modifier.size(100.dp), Expression.NEUTRAL, KamiPose.SIT)
                Kami(Modifier.size(100.dp), Expression.HAPPY, KamiPose.WAVE)
                Kami(Modifier.size(100.dp), Expression.SURPRISED, KamiPose.CHEER)
            }
        }
    }
}

/** Live demo: one shared motion on three body types, plus Kami's own rig. [frozen] pins the clock. */
@Composable
private fun AnimationDemo(frozen: Float?) {
    val s = MaterialTheme.colorScheme
    val trio = listOf(Cast.james, Cast.david, Cast.lucas)
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text("Animation · one rig, every body type", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        listOf(Motion.WALK to "Walk", Motion.WAVE to "Wave").forEach { (m, label) ->
            SectionCard(label) {
                Row(Modifier.fillMaxWidth().height(130.dp), verticalAlignment = Alignment.Bottom) {
                    trio.forEach { AnimatedStickman(it, m, Modifier.weight(1f).height(130.dp), frozenTime = frozen) }
                }
                Row(Modifier.fillMaxWidth()) {
                    listOf("James · slim, tall", "David · heavier", "Lucas · child").forEach {
                        Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        SectionCard("Idle (breathing, blinking)") {
            Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.Bottom) {
                Cast.all.forEach { AnimatedStickman(it, Motion.IDLE, Modifier.weight(1f).height(96.dp), widthUnits = 46f, frozenTime = frozen) }
            }
        }
        SectionCard("Kami · sit · wave · cheer") {
            Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                KamiMotion.entries.forEach { AnimatedKami(it, Modifier.size(96.dp), frozenTime = frozen) }
            }
        }
    }
}

/** Six evenly spaced frames of each motion, side by side: the joint movement at a glance. */
@Composable
private fun FrameStrips() {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text("Every motion · 6 frames per cycle", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        SectionCard("kami") {
            com.multilingo.app.ui.characters.BuddyAnim.entries.forEach { m ->
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.Bottom) {
                    Text(m.name.lowercase(), Modifier.width(48.dp), style = MaterialTheme.typography.labelSmall)
                    (0 until 6).forEach { k -> com.multilingo.app.ui.characters.BuddyFrame(Modifier.weight(1f).height(64.dp), pose = m.at(k * m.period / 6)) }
                }
            }
        }
        Motion.entries.filter { it != Motion.IDLE }.forEach { m ->
            SectionCard(m.name.lowercase()) {
                listOf(Cast.james, Cast.david, Cast.lucas).forEach { look ->
                    Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.Bottom) {
                        (0 until 6).forEach { k ->
                            StickmanFrame(look, Modifier.weight(1f).height(96.dp), Expression.HAPPY, m.at(k * m.period / 6, MotionStyle.of(look)))
                        }
                    }
                }
            }
        }
    }
}

/** All three Kami concepts beside the people at the same scale, at avatar sizes, and in four moods. */
@Composable
private fun KamiComparison(frozen: Float?) {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text("Kami · three concepts", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        KamiConcept.entries.forEach { c ->
            SectionCard {
                Text(c.title, style = MaterialTheme.typography.titleSmall, color = s.onSurface)
                Text(c.note, style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant)
                // Same scale as the people: 116 rig units per box height.
                Row(Modifier.fillMaxWidth().height(92.dp), verticalAlignment = Alignment.Bottom) {
                    Cast.all.forEach { StickmanFrame(it, Modifier.weight(1f).height(92.dp), Expression.HAPPY, widthUnits = 46f) }
                    KamiConceptFigure(c, Modifier.weight(1.3f).height(92.dp), anim = KamiAnim.IDLE, frozen = frozen, units = 116f)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    listOf(24.dp, 40.dp, 56.dp).forEach { KamiConceptAvatar(c, it, background = s.tertiaryContainer) }
                    Spacer(Modifier.width(Spacing.s))
                    KamiMood.entries.forEach { KamiConceptAvatar(c, 40.dp, it, background = s.surfaceVariant) }
                }
            }
        }
        Text("Avatars at 24 · 40 · 56 dp, then moods: happy · encouraging · curious · confused", style = MaterialTheme.typography.labelSmall, color = s.onSurfaceVariant)
    }
}

/** One concept large: idle, wave and cheer animated, and the four moods. */
@Composable
private fun KamiConceptDemo(c: KamiConcept, frozen: Float?) {
    val s = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().background(s.background).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(c.title, style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        SectionCard("Idle · wave · cheer") {
            Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                KamiAnim.entries.forEach { KamiConceptFigure(c, Modifier.weight(1f).height(150.dp), anim = it, frozen = frozen) }
            }
        }
        SectionCard("Moods · happy · encouraging · curious · confused") {
            Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom) {
                KamiMood.entries.forEach { KamiConceptFigure(c, Modifier.weight(1f).height(110.dp), mood = it, anim = KamiAnim.IDLE, frozen = frozen) }
            }
        }
        SectionCard("Beside the people (same scale)") {
            Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom) {
                listOf(Cast.sarah, Cast.lucas).forEach { AnimatedStickman(it, Motion.IDLE, Modifier.weight(1f).height(120.dp), widthUnits = 46f, frozenTime = frozen) }
                KamiConceptFigure(c, Modifier.weight(1.2f).height(120.dp), anim = KamiAnim.WAVE, frozen = frozen, units = 116f)
                AnimatedStickman(Cast.david, Motion.WAVE, Modifier.weight(1.2f).height(120.dp), frozenTime = frozen)
            }
        }
    }
}

private fun buildLabel(id: String) = when (id) {
    "tina" -> "Slim"; "sarah" -> "Average"; "james" -> "Slim · tall"; "david" -> "Heavier"; "lucas" -> "Child"; else -> ""
}

@Composable
internal fun SampleNodes() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        LessonNode(NodeVisual.COMPLETED, "Greetings", {}, stars = 3)
        LessonNode(NodeVisual.CURRENT, "Ordering", {})
        LessonNode(NodeVisual.LOCKED, "Checkpoint", {})
    }
}

@Composable
internal fun SampleBanner() = LevelBanner("Level 3 · A1.1", "Around town", 0.45f, ringCenter = "45%")

@Composable
internal fun SampleBubbles() {
    SpeechBubble(false, speaker = { CharacterAvatar(Cast.james) }) { Text("Bonjour ! Vous désirez ?") }
    SpeechBubble(true) { Text("Un café, s'il vous plaît.") }
}

@Composable
internal fun SampleRing() = ProgressRing(0.7f, size = 56.dp) { Text("7/10", style = MaterialTheme.typography.labelMedium) }

/** The looping and waiting motion of components/Ambient.kt, side by side. */
@Composable
private fun AmbientDemo() {
    val c = com.multilingo.app.ui.theme.LocalSoft.current
    Column(Modifier.fillMaxSize().background(c.ground).safeDrawingPadding().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Text("Ambient motion", style = MaterialTheme.typography.titleLarge, color = c.text)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            com.multilingo.app.ui.components.TypingDots(c.muted); Text("Writing…", color = c.muted)
        }
        Box(Modifier.breathe(true, c.warm)) { com.multilingo.app.ui.soft.SoftTag("×2 · 14:59", com.multilingo.app.ui.soft.Tone.WARM) }
        androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.multilingo.app.R.drawable.ic_flame), null,
            Modifier.size(44.dp).flicker(true), tint = c.warm)
        com.multilingo.app.ui.components.SkeletonRows("Loading", c.line.copy(alpha = .55f), c.surface, rows = 4)
    }
}
