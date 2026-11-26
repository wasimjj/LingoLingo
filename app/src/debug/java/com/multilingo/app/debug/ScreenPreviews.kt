package com.multilingo.app.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.characters.Cast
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
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.components.ProgressRing
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.components.SpeechBubble
import com.multilingo.app.ui.components.StarRating
import com.multilingo.app.ui.components.StatChip
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.Spacing

/* Static mock-ups of the redesigned screens, built from the real design-system components with sample
 * data. They show the direction for approval; the working screens are rebuilt in WP3, WP4 and WP7. */

@Composable
internal fun ScreenPreview(screen: String) {
    val tab = when (screen) { "home" -> 0; "map", "lesson" -> 1; "vocab", "conversation" -> 2; "tutor" -> 3; else -> 4 }
    val withBar = screen in setOf("home", "map", "tutor", "profile", "vocab")
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = { if (withBar) BottomBar(tab) }) { pad ->
        Box(Modifier.padding(pad)) {
            when (screen) {
                "home" -> Home()
                "map" -> LearningMap()
                "lesson" -> Lesson()
                "vocab" -> Vocabulary()
                "conversation" -> Conversation()
                "tutor" -> Tutor()
                else -> Profile()
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        listOf("Home" to R.drawable.ic_flame, "Learn" to R.drawable.ic_book, "Practice" to R.drawable.ic_bolt,
            "Tutor" to R.drawable.ic_speaker, "Me" to R.drawable.ic_chart).forEachIndexed { i, (label, icon) ->
            NavigationBarItem(selected = i == selected, onClick = {}, icon = { Icon(painterResource(icon), null) }, label = { Text(label) })
        }
    }
}

@Composable
private fun TopBar(title: String, back: Boolean = false, trailing: @Composable RowScope.() -> Unit = {}, lead: (@Composable () -> Unit)? = null) {
    Column(Modifier.background(MaterialTheme.colorScheme.surface).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = Spacing.l), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (back) Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = MaterialTheme.colorScheme.onSurface)
            lead?.invoke()
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            trailing()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun Body(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m), content = content)

@Composable
private fun Muted(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// 1. Home dashboard ----------------------------------------------------------------------------------
@Composable
private fun Home() {
    val app = LocalAppColors.current
    val s = MaterialTheme.colorScheme
    Column {
        TopBar("MultiLingo", lead = { KamiAvatar(size = 32.dp) }, trailing = {
            StatChip(R.drawable.ic_flame, "12", app.streak, "12 day streak"); StatChip(R.drawable.ic_bolt, "340", app.xp, "340 XP")
        })
        Body {
            Text("Good evening, Sam", style = MaterialTheme.typography.headlineSmall, color = s.onBackground)
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Column(Modifier.weight(1f)) {
                        Muted("French · Level 3 · A1.1")
                        Text("At the café", style = MaterialTheme.typography.titleLarge, color = s.onSurface)
                        Muted("Unit 2 · Lesson 4 of 6")
                    }
                    Stickman(Cast.sarah, Modifier.size(56.dp, 80.dp), Expression.HAPPY, Pose.WAVE)
                }
                ProgressBar(0.6f)
                ChunkyButton("Continue lesson", {}, Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                SectionCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        ProgressRing(0.75f, size = 48.dp, stroke = 5.dp, color = s.secondary)
                        Column { Text("15 / 20 XP", style = MaterialTheme.typography.titleSmall, color = s.onSurface); Muted("Daily goal") }
                    }
                }
                SectionCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(s.primaryContainer), contentAlignment = Alignment.Center) {
                            Text("12", style = MaterialTheme.typography.titleMedium, color = s.onPrimaryContainer)
                        }
                        Column { Text("Words due", style = MaterialTheme.typography.titleSmall, color = s.onSurface); Muted("Review · 3 min") }
                    }
                }
            }
            KamiMessage("Tip from Kami", "Repeat each new word out loud. Speaking it helps you remember it.")
            Text("Practise", style = MaterialTheme.typography.titleMedium, color = s.onBackground)
            SectionCard {
                PracticeRow({ CharacterAvatar(Cast.james, size = 44.dp, expression = Expression.HAPPY) }, "Conversation: ordering a coffee", "With James · 5 min")
                HorizontalDivider(color = s.outline)
                PracticeRow({ CharacterAvatar(Cast.david, size = 44.dp) }, "Listening: at the bakery", "With David · 4 min")
            }
        }
    }
}

@Composable
private fun PracticeRow(avatar: @Composable () -> Unit, title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        avatar()
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface); Muted(sub) }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// 2. Learning map --------------------------------------------------------------------------------------
@Composable
private fun LearningMap() {
    val s = MaterialTheme.colorScheme
    Column {
        TopBar("Learn", trailing = { Tag("French", s.primaryContainer, s.onPrimaryContainer) })
        Body {
            LevelBanner("Level 3 · A1.1", "Around town", 0.45f, ringCenter = "45%")
            UnitHeader("Unit 1 · Getting around", "Completed")
            MapPath(listOf(NodeVisual.COMPLETED to 3, NodeVisual.COMPLETED to 2, NodeVisual.COMPLETED to 3))
            UnitHeader("Unit 2 · At the café", "2 of 6 lessons")
            Box {
                MapPath(listOf(NodeVisual.COMPLETED to 2, NodeVisual.CURRENT to 0, NodeVisual.AVAILABLE to 0, NodeVisual.LOCKED to 0))
                // Kami cheers next to the current lesson
                Kami(Modifier.size(72.dp).align(Alignment.TopEnd).offset(x = (-24).dp, y = 96.dp), Expression.ENCOURAGING, KamiPose.CHEER)
            }
            SectionCard(container = s.surfaceVariant) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Icon(painterResource(R.drawable.ic_lock), null, tint = s.onSurfaceVariant)
                    Column(Modifier.weight(1f)) {
                        Text("Level 3 test", style = MaterialTheme.typography.titleSmall, color = s.onSurface)
                        Muted("Pass with 80 % to unlock Level 4 · A1.2")
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitHeader(title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground); Muted(sub) }
    }
}

@Composable
private fun MapPath(nodes: List<Pair<NodeVisual, Int>>) {
    // Gentle zig-zag: nodes sway left and right of the centre line.
    val offsets = listOf(0, -56, -80, -40, 30, 70)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        nodes.forEachIndexed { i, (state, stars) ->
            LessonNode(state, "Lesson ${i + 1}", {}, Modifier.offset(x = offsets[i % offsets.size].dp), stars = stars,
                color = if (state == NodeVisual.AVAILABLE) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
        }
    }
}

// 3. Lesson -----------------------------------------------------------------------------------------------
@Composable
private fun Lesson() {
    val s = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Icon(Icons.Filled.Close, null, tint = s.onSurfaceVariant)
            ProgressBar(0.55f, Modifier.weight(1f))
            Muted("6 / 11")
        }
        Text("Translate this sentence", style = MaterialTheme.typography.titleLarge, color = s.onBackground)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Stickman(Cast.sarah, Modifier.size(84.dp, 140.dp), Expression.NEUTRAL, Pose.TALK)
            Box(Modifier.weight(1f).padding(bottom = 56.dp)) {
                SpeechBubble(false) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        SpeakerButton({}, size = 36.dp); Text("Je voudrais un croissant.", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        // answer line
        Row(Modifier.fillMaxWidth().height(56.dp).border(1.dp, s.outline, RoundedCornerShape(12.dp)).padding(horizontal = Spacing.s),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            listOf("I", "would like").forEach { WordChip(it, OptionState.SELECTED) }
        }
        WordBank(listOf("a", "croissant", "please", "the", "coffee", "want"))
        Spacer(Modifier.weight(1f))
        KamiMessage("Hint", "« Je voudrais » is the polite way to say \"I would like\".", expression = Expression.ENCOURAGING)
        ChunkyButton("Check", {}, Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordBank(words: List<String>) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Spacing.s)) { words.forEach { WordChip(it, OptionState.IDLE) } }
}

@Composable
private fun WordChip(text: String, state: OptionState) =
    OptionCard(state, {}, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }

// 4. Vocabulary ----------------------------------------------------------------------------------------
@Composable
private fun Vocabulary() {
    val s = MaterialTheme.colorScheme
    Column {
        TopBar("Vocabulary", back = true, trailing = { Icon(Icons.Filled.Search, null, tint = s.onSurfaceVariant) })
        Body {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                listOf("All · 148" to true, "Due · 12" to false, "Learned · 96" to false).forEach { (t, on) ->
                    Tag(t, if (on) s.primary else s.surface, if (on) s.onPrimary else s.onSurface)
                }
            }
            SectionCard {
                listOf(
                    Triple("le croissant", "/kʁwa.sɑ̃/ · noun, m.", "croissant") to 1f,
                    Triple("un café", "/kafe/ · noun, m.", "a coffee") to 0.8f,
                    Triple("l'addition", "/la.di.sjɔ̃/ · noun, f.", "the bill") to 0.4f,
                    Triple("s'il vous plaît", "/sil vu plɛ/ · phrase", "please (polite)") to 0.6f,
                    Triple("je voudrais", "/ʒə vu.dʁɛ/ · phrase", "I would like") to 0.2f,
                ).forEachIndexed { i, (w, strength) ->
                    if (i > 0) HorizontalDivider(color = s.outline)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        SpeakerButton({}, size = 36.dp)
                        Column(Modifier.weight(1f)) {
                            Text(w.first, style = MaterialTheme.typography.titleMedium, color = s.onSurface)
                            Muted(w.second)
                            Text(w.third, style = MaterialTheme.typography.bodyMedium, color = s.onSurface)
                        }
                        Strength(strength)
                    }
                }
            }
        }
    }
}

@Composable
private fun Strength(v: Float) {
    val s = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        (1..4).forEach { i -> Box(Modifier.width(5.dp).height((6 + i * 4).dp).clip(RoundedCornerShape(2.dp))
            .background(if (v * 4 >= i) s.secondary else s.surfaceVariant)) }
    }
}

// 5. Conversation (scenario) ---------------------------------------------------------------------------
@Composable
private fun Conversation() {
    val s = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        TopBar("At the café", back = true, lead = { CharacterAvatar(Cast.james, size = 36.dp) }, trailing = { Muted("2 / 5 goals") })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Row(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)).background(s.surfaceVariant),
                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceEvenly) {
                Stickman(Cast.james, Modifier.size(80.dp, 140.dp), Expression.HAPPY, Pose.TALK)
                Stickman(Cast.tina, Modifier.size(80.dp, 140.dp), Expression.NEUTRAL, Pose.IDLE)
            }
            SpeechBubble(false, speaker = { CharacterAvatar(Cast.james, expression = Expression.HAPPY) }) {
                Column { Text("Bonjour ! Vous désirez ?"); Muted("Hello! What would you like?") }
            }
            SpeechBubble(true) { Text("Un café, s'il vous plaît.") }
            SpeechBubble(false, speaker = { CharacterAvatar(Cast.james) }) {
                Column { Text("Sur place ou à emporter ?"); Muted("For here or to go?") }
            }
            Muted("Suggested replies")
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                WordChip("Sur place", OptionState.IDLE); WordChip("À emporter", OptionState.IDLE)
            }
        }
        InputBar("Reply in French…")
    }
}

@Composable
private fun InputBar(hint: String) {
    val s = MaterialTheme.colorScheme
    Column(Modifier.background(s.surface)) {
        HorizontalDivider(color = s.outline)
        Row(Modifier.fillMaxWidth().padding(Spacing.m), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Box(Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp)).background(s.surfaceVariant).padding(horizontal = Spacing.l),
                contentAlignment = Alignment.CenterStart) { Text(hint, color = s.onSurfaceVariant) }
            Box(Modifier.size(44.dp).clip(CircleShape).background(s.primary), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_speaker), null, tint = s.onPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

// 6. AI tutor -------------------------------------------------------------------------------------------
@Composable
private fun Tutor() {
    val s = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Tutor", lead = { KamiAvatar(size = 36.dp) }, trailing = { Tag("Local AI", s.secondaryContainer, s.onSecondaryContainer) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            SpeechBubble(false, speaker = { KamiAvatar(size = 36.dp) }) { Text("Salut Sam ! Tell me about your weekend, in French if you can.") }
            SpeechBubble(true) { Text("Je suis allé au marché et j'ai acheté des pommes.") }
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = app.success, modifier = Modifier.size(20.dp))
                    Text("Great sentence!", style = MaterialTheme.typography.titleSmall, color = s.onSurface, modifier = Modifier.weight(1f))
                    Tag("Checked by course", app.successContainer, s.onSurface)
                }
                Muted("« Je suis allé » is correct: aller uses être in the passé composé.")
            }
            SpeechBubble(false, speaker = { KamiAvatar(size = 36.dp) }) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text("Très bien ! Qu'est-ce que tu as fait après ?")
                    Tag("AI · may make mistakes", s.surfaceVariant, s.onSurfaceVariant)
                }
            }
        }
        InputBar("Message your tutor…")
    }
}

// 7. Profile and progress ---------------------------------------------------------------------------------
@Composable
private fun Profile() {
    val s = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    Column {
        TopBar("Me", trailing = { Icon(Icons.Filled.Settings, null, tint = s.onSurfaceVariant) })
        Body {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(s.primaryContainer), contentAlignment = Alignment.Center) {
                        Text("S", style = MaterialTheme.typography.titleLarge, color = s.onPrimaryContainer)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Sam", style = MaterialTheme.typography.titleLarge, color = s.onSurface)
                        Muted("Learning French · Level 3 · A1.1")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Stat("12", "Day streak", app.streak, Modifier.weight(1f)); Stat("1 240", "Total XP", app.xp, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Stat("96", "Words learned", s.secondary, Modifier.weight(1f)); Stat("34", "Lessons", s.primary, Modifier.weight(1f))
            }
            SectionCard("This week") { WeekChart(listOf(20, 35, 15, 40, 25, 0, 30)) }
            SectionCard("Achievements") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("First lesson" to true, "7-day streak" to true, "50 words" to true, "Level 3" to false).forEach { (t, got) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
                            Box(Modifier.size(52.dp).clip(CircleShape).background(if (got) s.tertiaryContainer else s.surfaceVariant),
                                contentAlignment = Alignment.Center) {
                                Icon(painterResource(if (got) R.drawable.ic_star else R.drawable.ic_lock), null,
                                    tint = if (got) app.star else s.onSurfaceVariant, modifier = Modifier.size(26.dp))
                            }
                            Text(t, style = MaterialTheme.typography.labelSmall, color = s.onSurface, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier) =
    SectionCard(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent)); Muted(label)
        }
    }

@Composable
private fun WeekChart(xp: List<Int>, height: Dp = 96.dp) {
    val s = MaterialTheme.colorScheme
    val max = xp.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(height + 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
        listOf("M", "T", "W", "T", "F", "S", "S").zip(xp).forEachIndexed { i, (d, v) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.width(24.dp).height(height * (v.toFloat() / max).coerceAtLeast(0.03f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    .background(if (i == 6) s.primary else s.primary.copy(alpha = 0.35f)))
                Muted(d)
            }
        }
    }
}

