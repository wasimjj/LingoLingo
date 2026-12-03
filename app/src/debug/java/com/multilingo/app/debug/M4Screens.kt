package com.multilingo.app.debug

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.UnitPack
import com.multilingo.app.domain.CourseState
import com.multilingo.app.ui.characters.AnimatedStickman
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.characters.Pose
import com.multilingo.app.ui.characters.Stickman
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftBubble
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftSegments
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.StepMarker
import com.multilingo.app.ui.soft.StepState
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.UnitSegments
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.soft.sunk
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay

/* M4.1 preview screens. Developer sample copy; nothing here is reachable from the app or saved anywhere. */

@Composable
internal fun M4Screen(screen: String, s: Sample, play: Boolean, finished: Boolean, mode: Int = 0) = when (screen) {
    "home" -> Home(s)
    "path" -> PathScreen(s)
    "level" -> LevelScreen(s, play, finished)
    "lessonintro" -> LessonIntro(s)
    "lesson" -> Lesson(s)
    "vocab" -> Vocabulary(s)
    "conversation" -> Conversation(s)
    "tutor" -> Tutor(mode)
    "celebrate" -> Celebrate(mode)
    else -> SystemSheet()
}

/** The result page's celebration on its own: confetti (mode = pieces, 110 by default) and the streak flame; a sound with the cue extra. */
@Composable
private fun Celebrate(mode: Int) {
    val c = LocalSoft.current
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        val cue = (context as? android.app.Activity)?.intent?.getStringExtra("cue") ?: return@LaunchedEffect
        val sfx = com.multilingo.app.audio.SoundEffects(context)
        delay(700) // loading
        sfx.play(com.multilingo.app.audio.Cue.valueOf(cue.uppercase()))
        delay(3000); sfx.release()
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.multilingo.app.ui.components.GrowingFlame(c.warm, Modifier.size(56.dp))
            Text("377 day streak!", style = SoftType.heading, color = c.text)
        }
        com.multilingo.app.ui.components.Confetti(if (mode > 0) mode else 110, key = 0)
    }
}

// --- shared pieces --------------------------------------------------------------------------------

private val check @Composable get() = painterResource(R.drawable.ic_check)
private val lock @Composable get() = painterResource(R.drawable.ic_lock)
private val speaker @Composable get() = painterResource(R.drawable.ic_speaker)

/** True for a short greeting after the screen opens, then false: no figure moves for longer than it helps. */
@Composable
private fun brief(ms: Long = 2400): Boolean {
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(ms); on = false }
    return on && !LocalReduceMotion.current
}

/** Kami, Concept B. Moves only while [anim] is given. */
@Composable
private fun Buddy(size: Dp, mood: KamiMood = KamiMood.HAPPY, anim: KamiAnim? = null, still: KamiAnim? = null) =
    com.multilingo.app.ui.characters.Buddy(Modifier.size(size), com.multilingo.app.ui.characters.BuddyMood.valueOf(mood.name),
        com.multilingo.app.ui.characters.BuddyAnim.valueOf((anim ?: still ?: KamiAnim.IDLE).name), playing = anim != null)

@Composable
private fun BuddyHead(size: Dp, mood: KamiMood = KamiMood.HAPPY, background: Color = LocalSoft.current.surface) =
    KamiConceptAvatar(KamiConcept.BIG_EYES, size, mood, background)

@Composable
private fun Page(title: String?, back: Painter? = null, trailing: @Composable RowScope.() -> Unit = {}, tab: Int? = null, bottom: (@Composable () -> Unit)? = null,
                 gap: Dp = Spacing.l, body: @Composable ColumnScope.() -> Unit) {
    val c = LocalSoft.current
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        if (title != null) SoftRow(Modifier.heightIn(min = 56.dp).padding(start = if (back == null) 20.dp else 8.dp, end = 20.dp), Spacing.s) {
            back?.let { p -> Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) {}.semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center) { Icon(p, null, tint = c.text) } }
            SoftHeading(title, Modifier.weight(1f))
            trailing()
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = Spacing.s, bottom = Spacing.xl)
            .then(if (tab == null && bottom == null) Modifier.navigationBarsPadding() else Modifier),
            verticalArrangement = Arrangement.spacedBy(gap), content = body)
        bottom?.let { Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Spacing.m).then(if (tab == null) Modifier.navigationBarsPadding() else Modifier)) { it() } }
        tab?.let { Tabs(it) }
    }
}

private val back @Composable get() = rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack)

@Composable
private fun Tabs(selected: Int) {
    val c = LocalSoft.current
    val items = listOf("Home" to rememberVectorPainter(Icons.Filled.Home), "Learn" to painterResource(R.drawable.ic_book), "Practice" to painterResource(R.drawable.ic_bolt),
        "Tutor" to speaker, "Me" to rememberVectorPainter(Icons.Filled.Person))
    Column(Modifier.fillMaxWidth().background(c.surface)) {
        HorizontalDivider(color = c.line)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            items.forEachIndexed { i, (n, p) ->
                val on = i == selected
                Column(Modifier.weight(1f).heightIn(min = 52.dp).selectable(on, role = Role.Tab) {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) c.accentSoft else Color.Transparent).padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Icon(p, null, Modifier.size(22.dp), tint = if (on) c.onAccentSoft else c.muted)
                    }
                    Text(n, style = SoftType.label, color = if (on) c.text else c.muted)
                }
            }
        }
    }
}

/** Outline of "you are here". Full strength in high contrast, where shadows are off. */
@Composable
private fun hereEdge(): Color = LocalSoft.current.let { if (it.depth) it.accent.copy(alpha = .45f) else it.accent }

/** A small speaker with a full-size touch target. */
@Composable
private fun Hear(label: String) = Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) {}.semantics { contentDescription = label },
    contentAlignment = Alignment.Center) { Icon(speaker, null, Modifier.size(22.dp), tint = LocalSoft.current.accent) }

private fun unitDone(u: UnitPack, st: CourseState) = u.lessons.count { it.id in st.completedLessons }
private fun unitPart(u: UnitPack, st: CourseState) = unitDone(u, st).toFloat() / u.lessons.size
private fun percent(f: Float) = "${(f * 100).toInt()}%"

@Composable
private fun LevelBar(l: LevelPack, st: CourseState) = UnitSegments(l.units.map { unitPart(it, st) }, l.units.map { it.lessons.size },
    "${l.units.count { unitPart(it, st) >= 1f }} of ${l.units.size} units complete")

// --- 1 · Home -------------------------------------------------------------------------------------

@Composable
private fun Home(s: Sample) {
    val c = LocalSoft.current
    val p = s.prog.levelProgress(4, s.state)
    Page(null, tab = 0) {
        SoftRow {
            Column(Modifier.weight(1f)) {
                Text("Welcome back", style = SoftType.title, color = c.text)
                Muted("One checkpoint and you finish “${s.unit.title}”.")
            }
            Buddy(92.dp, anim = if (brief()) KamiAnim.WAVE else null, still = KamiAnim.WAVE)
        }
        SoftCard(gap = Spacing.m) {
            SoftRow {
                Column(Modifier.weight(1f)) {
                    Muted("Level 4 · ${s.level.title}")
                    Text(s.unit.lessons.last().title ?: "", style = SoftType.title, color = c.text)
                    Muted("${s.unit.title} · lesson ${s.unit.lessons.size} of ${s.unit.lessons.size}")
                }
                SoftRing(p, size = 60.dp) { Text(percent(p), style = SoftType.label, color = c.accent) }
            }
            LevelBar(s.level, s.state)
            SoftButton("Continue learning", {}, Modifier.fillMaxWidth())
        }
        SoftHeading("Today")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            SoftCard(Modifier.weight(1f).fillMaxHeight(), gap = Spacing.s) {
                Muted("Learning"); Text("6 of 10 XP", style = SoftType.strong, color = c.text)
                SoftProgress(.6f, height = 8.dp, color = c.warm)
            }
            SoftCard(Modifier.weight(1f).fillMaxHeight(), onClick = {}, gap = Spacing.s) {
                Muted("Review"); Text("8 words ready", style = SoftType.strong, color = c.text)
                Text("Review now", style = SoftType.label, color = c.accent)
            }
        }
        SoftHeading("Recently")
        SoftCard(gap = 0.dp, padding = Spacing.m) {
            Milestone(painterResource(R.drawable.ic_check), c.doneSoft, c.onDoneSoft, "Level 3 test passed", "Family and friends")
            HorizontalDivider(Modifier.padding(vertical = Spacing.s), color = c.line)
            Milestone(painterResource(R.drawable.ic_flame), c.warmSoft, c.onWarmSoft, "5 days in a row", "Longest so far")
        }
    }
}

@Composable
private fun Milestone(icon: Painter, bg: Color, fg: Color, title: String, sub: String) = SoftRow {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(SoftShape.small)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = fg) }
    Column(Modifier.weight(1f)) { Text(title, style = SoftType.strong, color = LocalSoft.current.text); Muted(sub) }
}

// --- 2 · Learning path: chapters on a straight rail; only the current one is open ------------------

@Composable
private fun PathScreen(s: Sample) {
    val c = LocalSoft.current
    val total = s.pack.levels.map { s.prog.levelProgress(it.ordinal, s.state) }.average().toFloat()
    Page("French", trailing = { SoftTag("5 days", Tone.WARM, painterResource(R.drawable.ic_flame)) }, tab = 1, gap = 0.dp,
        bottom = { SoftButton("Continue: ${s.unit.lessons.last().title}", {}, Modifier.fillMaxWidth()) }) {
        SoftRow(Modifier.padding(bottom = Spacing.l)) {
            SoftProgress(total, Modifier.weight(1f))
            Text("3 of ${s.pack.levels.size} levels done", style = SoftType.label, color = c.muted)
        }
        s.pack.levels.forEachIndexed { i, l ->
            val state = when { s.prog.levelCompleted(l.ordinal, s.state) -> StepState.DONE; s.prog.levelUnlocked(l.ordinal, s.state) -> StepState.CURRENT; else -> StepState.LOCKED }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    StepMarker(state, l.ordinal.toString(), s.prog.levelProgress(l.ordinal, s.state), check, lock)
                    if (i < s.pack.levels.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(if (state == StepState.DONE) c.done else c.line))
                }
                Box(Modifier.weight(1f).padding(bottom = Spacing.l)) {
                    if (state == StepState.CURRENT) CurrentLevel(s, l) else Column(Modifier.fillMaxWidth().clickable(enabled = state == StepState.DONE, role = Role.Button) {}.heightIn(min = 48.dp)) {
                        Text("Level ${l.ordinal} · ${l.title}", style = SoftType.strong, color = if (state == StepState.LOCKED) c.muted else c.text)
                        Muted(if (state == StepState.DONE) "Complete · ${l.units.size} units" else "Opens after the level ${l.ordinal - 1} test")
                    }
                }
            }
        }
        QuietButton("Jump to another level", {}, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CurrentLevel(s: Sample, l: LevelPack) {
    val c = LocalSoft.current
    val left = l.units.flatMap { it.lessons }.count { it.id !in s.state.completedLessons }
    SoftCard(border = hereEdge()) {
        SoftRow {
            SoftTag("You are here", Tone.ACCENT)
            Spacer(Modifier.weight(1f))
            BuddyHead(40.dp, background = c.guideSoft)
        }
        Text("Level ${l.ordinal} · ${l.title}", style = SoftType.title, color = c.text)
        l.description?.let { Muted(it) }
        LevelBar(l, s.state)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            l.units.forEach { u ->
                val d = unitDone(u, s.state)
                SoftRow(gap = Spacing.s) {
                    val now = u.id == s.unit.id
                    Text(u.title, Modifier.weight(1f), style = if (now) SoftType.strong else SoftType.small, color = if (now || d == u.lessons.size) c.text else c.muted)
                    Text(if (d == u.lessons.size) "Complete" else "$d of ${u.lessons.size}", style = SoftType.label,
                        color = if (d == u.lessons.size) c.done else if (now) c.accent else c.muted)
                }
            }
        }
        Muted("$left lessons and the level test to go")
    }
}

// --- 3 · Level and sublevels, with the completion feedback -----------------------------------------

@Composable
private fun LevelScreen(s: Sample, play: Boolean, finished: Boolean) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    // Preview only: switches between two fixed sample states. No progress, XP or completion code runs.
    var step by remember { mutableIntStateOf(if (finished) 3 else 0) }
    LaunchedEffect(play) { if (play) { delay(2500); step = 1 } }
    LaunchedEffect(step) { if (step in 1..2) { delay(if (reduce) 0 else if (step == 1) 900 else 500); step++ } }
    val st = if (step >= 1) s.afterUnit else s.state
    val l = s.level
    val p = s.prog.levelProgress(4, st)
    val current = l.units.indexOfFirst { unitPart(it, st) < 1f }
    Page("Level 4", back, bottom = {
        SoftButton(if (step == 0) "Continue: ${s.unit.lessons.last().title}" else "Start: ${l.units[2].title}", { if (step == 0) step = 1 }, Modifier.fillMaxWidth())
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(l.title, style = SoftType.title, color = c.text)
            l.description?.let { Text(it, style = SoftType.body, color = c.muted) }
        }
        SoftCard {
            SoftRow {
                SoftRing(p, size = 64.dp, stroke = 6.dp) { Text(percent(p), style = SoftType.strong, color = c.accent) }
                Column(Modifier.weight(1f)) {
                    Text("${l.units.count { unitPart(it, st) >= 1f }} of ${l.units.size} units complete", style = SoftType.strong, color = c.text)
                    Muted("${l.units.sumOf { it.newVocab.size }} new words · ${l.units.sumOf { it.newSentences.size }} sentences")
                    Muted("${l.units.flatMap { it.lessons }.count { it.id !in st.completedLessons }} lessons and the test to go")
                }
            }
            LevelBar(l, st)
        }
        AnimatedVisibility(step >= 2, enter = if (reduce) fadeIn(tween(0)) else fadeIn(tween(300)) + expandVertically(tween(300))) {
            GuideNote("Well done. Next: ${l.units[2].title}.", Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                title = "“${s.unit.title}” complete") {
                Buddy(72.dp, anim = if (!reduce && brief(2400)) KamiAnim.CHEER else null, still = KamiAnim.CHEER)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            l.units.forEachIndexed { i, u ->
                val part = unitPart(u, st)
                val filling = step == 1 && u.id == s.unit.id // fills first, then becomes a check
                val state = when { filling -> StepState.CURRENT; part >= 1f -> StepState.DONE; i == current && (step != 1) -> if (part > 0f) StepState.CURRENT else StepState.NEXT; else -> StepState.LOCKED }
                val here = state == StepState.CURRENT || state == StepState.NEXT
                SoftCard(if (reduce) Modifier else Modifier.animateContentSize(tween(300)), depth = if (here) 5.dp else 0.dp, color = if (here) c.surface else c.ground, border = if (here) hereEdge() else c.line, gap = Spacing.s) {
                    SoftRow {
                        StepMarker(state, "${i + 1}", part, check, lock)
                        Column(Modifier.weight(1f)) {
                            Text(u.title, style = SoftType.strong, color = if (state == StepState.LOCKED) c.muted else c.text)
                            Muted("${u.newVocab.size} words · ${u.newSentences.size} sentences")
                        }
                        when (state) {
                            StepState.DONE -> Text("Complete", style = SoftType.label, color = c.done)
                            StepState.CURRENT -> if (!filling) SoftTag("Now", Tone.ACCENT)
                            StepState.NEXT -> SoftTag("Next", Tone.ACCENT)
                            StepState.LOCKED -> Muted("Later")
                        }
                    }
                    if (state == StepState.CURRENT) {
                        SoftProgress(part, height = 8.dp)
                        Muted("${unitDone(u, st)} of ${u.lessons.size} lessons" + (u.lessons.firstOrNull { it.id !in st.completedLessons }?.let { " · next: ${it.title}" } ?: ""))
                    }
                }
            }
            SoftCard(depth = 0.dp, color = c.ground, border = c.line) {
                SoftRow { StepMarker(StepState.LOCKED, "", 0f, check, lock); Column(Modifier.weight(1f)) { Text("Level test", style = SoftType.strong, color = c.muted); Muted("Opens when all four units are complete") } }
            }
        }
        SoftHeading("Use it in real life")
        SoftCard(onClick = {}) {
            SoftRow {
                CharacterAvatar(Cast.david, size = 48.dp, expression = Expression.HAPPY, ring = c.line, background = c.inset)
                Column(Modifier.weight(1f)) { Text("Ordering at a café", style = SoftType.strong, color = c.text); Muted("Conversation with David") }
            }
        }
    }
}

// --- 4 · Lesson -----------------------------------------------------------------------------------

@Composable
private fun LessonTop(value: Float, text: String) = SoftRow(Modifier.statusBarsPadding().heightIn(min = 56.dp).padding(start = 8.dp, end = 20.dp), Spacing.s) {
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button) {}.semantics { contentDescription = "Quit lesson" }, contentAlignment = Alignment.Center) {
        Icon(rememberVectorPainter(Icons.Filled.Close), null, tint = LocalSoft.current.muted)
    }
    SoftProgress(value, Modifier.weight(1f))
    Text(text, style = SoftType.label, color = LocalSoft.current.muted)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonIntro(s: Sample) {
    val c = LocalSoft.current
    val words = s.unit.newVocab.mapNotNull { s.pack.vocab[it] }
    Column(Modifier.fillMaxSize()) {
        LessonTop(0f, "0 of 12")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
            Column {
                Muted("${s.unit.title} · lesson 5 of 5")
                Text("Checkpoint", style = SoftType.title, color = c.text)
            }
            GuideNote("Take a quick look. In the checkpoint you answer without this list.", title = "Before you start") {
                Buddy(80.dp, KamiMood.ENCOURAGING, anim = if (brief()) KamiAnim.IDLE else null)
            }
            SoftHeading("Words in this lesson")
            SoftCard(gap = 0.dp, padding = Spacing.m) {
                words.take(5).forEachIndexed { i, w ->
                    if (i > 0) HorizontalDivider(color = c.line)
                    SoftRow(Modifier.heightIn(min = 56.dp)) {
                        Text(w.emoji ?: "", style = SoftType.title)
                        Column(Modifier.weight(1f)) { Text(w.text, style = SoftType.strong, color = c.text); Muted(w.gloss.first()) }
                        Hear("Hear ${w.text}")
                    }
                }
            }
            Muted("and ${words.size - 5} more from this unit")
        }
        SoftButton("Start", {}, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Spacing.m).navigationBarsPadding())
    }
}

@Composable
private fun Lesson(s: Sample) {
    val c = LocalSoft.current
    val sentence = s.pack.sentences.values.first { it.text.startsWith("Je ne mange pas de viande") }
    val options = listOf(sentence.tr!!, s.pack.sentences.values.first { it.text == "Je n'aime pas le poisson." }.tr!!, s.pack.sentences.values.first { it.text == "J'ai faim et j'ai soif." }.tr!!)
        .let { listOf(it[1], it[0], it[2]) }
    var pick by remember { mutableIntStateOf(1) }
    Column(Modifier.fillMaxSize()) {
        LessonTop(5f / 12, "5 of 12")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
            SoftHeading("What does this mean?")
            SoftCard(padding = Spacing.xl) {
                Text(sentence.text, style = SoftType.title, color = c.text)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                    SoftIconButton(speaker, "Hear the sentence", {})
                    QuietButton("Slower", {})
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                options.forEachIndexed { i, o ->
                    val on = i == pick
                    Row(Modifier.fillMaxWidth().then(if (on) Modifier.clip(RoundedCornerShape(SoftShape.control)).background(c.accentSoft).border(2.dp, c.accent, RoundedCornerShape(SoftShape.control)) else Modifier.raised(SoftShape.control, 3.dp))
                        .selectable(on, role = Role.RadioButton) { pick = i }.heightIn(min = 60.dp).padding(horizontal = Spacing.l, vertical = Spacing.m),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        Text("${i + 1}", style = SoftType.label, color = if (on) c.onAccentSoft else c.muted)
                        Text(o, Modifier.weight(1f), style = SoftType.body, color = if (on) c.onAccentSoft else c.text)
                        if (on) Icon(check, "Selected", Modifier.size(20.dp), tint = c.onAccentSoft)
                    }
                }
            }
            GuideNote("“Ne … pas” wraps around the verb.", title = "Hint") { BuddyHead(44.dp, KamiMood.CURIOUS) }
        }
        SoftButton("Check", {}, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = Spacing.m).navigationBarsPadding())
    }
}

// --- 5 · Vocabulary -------------------------------------------------------------------------------

@Composable
private fun Vocabulary(s: Sample) {
    val c = LocalSoft.current
    val w = s.word("le café")
    Page("Word", back, trailing = { SoftTag("Learning", Tone.ACCENT) }) {
        SoftCard(padding = Spacing.xl) {
            SoftRow {
                Column(Modifier.weight(1f)) {
                    Text(w.text, style = SoftType.learn, color = c.text)
                    Text(w.gloss.first(), style = SoftType.heading, color = c.accent)
                    Muted("noun · masculine")
                }
                Text(w.emoji ?: "", style = SoftType.learn)
            }
            Column(Modifier.fillMaxWidth().sunk().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                SoftRow { Muted("Say it", Modifier.width(72.dp)); Text(w.respelling ?: "", style = SoftType.heading, color = c.text) }
                SoftRow { Muted("IPA", Modifier.width(72.dp)); Text("/${w.ipa}/", style = SoftType.body, color = c.text) }
                SoftRow { Muted("Stress", Modifier.width(72.dp)); Text(w.syllables.mapIndexed { i, x -> if (i == w.stress) x.uppercase() else x }.joinToString(" · "), style = SoftType.body, color = c.text) }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                SoftIconButton(speaker, "Play ${w.text}", {}, size = 56.dp, filled = true)
                QuietButton("Play slowly", {})
            }
        }
        SoftCard(gap = Spacing.s) {
            SoftRow { SoftHeading("Memory", Modifier.weight(1f)); Text("Next review tomorrow", style = SoftType.label, color = c.muted) }
            val stages = listOf("New", "Learning", "Review", "Strong")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                stages.forEachIndexed { i, t ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (i <= 1) c.accent else c.inset).border(1.dp, if (i <= 1) c.accent else c.line, RoundedCornerShape(4.dp)))
                        Text(t, style = SoftType.label, color = if (i == 1) c.text else c.muted)
                    }
                }
            }
        }
        SoftHeading("In a sentence")
        SoftCard(gap = 0.dp, padding = Spacing.m) {
            w.examples.mapNotNull { s.pack.sentences[it] }.forEachIndexed { i, e ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.s), color = c.line)
                SoftRow {
                    Column(Modifier.weight(1f)) { Text(e.text, style = SoftType.strong, color = c.text); Muted(e.tr ?: "") }
                    Hear("Play example")
                }
            }
        }
        w.note?.let { GuideNote(it, title = "Good to know") { BuddyHead(44.dp, KamiMood.CURIOUS) } }
        SoftHeading("More words from this unit")
        SoftCard(gap = 0.dp, padding = Spacing.m) {
            s.level.units[0].newVocab.mapNotNull { s.pack.vocab[it] }.filter { it.id != w.id }.take(4).forEachIndexed { i, v ->
                if (i > 0) HorizontalDivider(color = c.line)
                SoftRow(Modifier.heightIn(min = 60.dp).clickable(role = Role.Button) {}) {
                    Text(v.emoji ?: "", style = SoftType.title)
                    Column(Modifier.weight(1f)) { Text(v.text, style = SoftType.strong, color = c.text); Muted(v.gloss.first()) }
                    val (t, tone) = listOf("Strong" to Tone.DONE, "Review" to Tone.ACCENT, "Learning" to Tone.ACCENT, "New" to Tone.NEUTRAL)[i]
                    SoftTag(t, tone)
                }
            }
        }
    }
}

// --- 6 · Conversation -----------------------------------------------------------------------------

@Composable
private fun InputBar(hint: String, onHint: (() -> Unit)? = null) {
    val c = LocalSoft.current
    var text by remember { mutableStateOf("") }
    SoftRow(gap = Spacing.s) {
        Box(Modifier.weight(1f).sunk(26.dp).heightIn(min = 52.dp).padding(horizontal = Spacing.l, vertical = Spacing.m), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, style = SoftType.body, color = c.muted)
            BasicTextField(text, { text = it.take(300) }, Modifier.fillMaxWidth().semantics { contentDescription = hint }, textStyle = SoftType.body.copy(color = c.text), cursorBrush = SolidColor(c.accent))
        }
        onHint?.let { QuietButton("Hint", it) }
        SoftIconButton(rememberVectorPainter(Icons.AutoMirrored.Filled.Send), "Send", {}, size = 52.dp, filled = true)
    }
}

@Composable
private fun Conversation(s: Sample) {
    val c = LocalSoft.current
    val sc = s.pack.scenarios.getValue("fr.sc.cafe-coffee")
    val t1 = sc.turns.getValue("t1")
    val t2 = sc.turns.getValue("t2")
    val greet = brief()
    var hint by remember { mutableStateOf(true) }
    val face: @Composable () -> Unit = { CharacterAvatar(Cast.david, size = 36.dp, expression = Expression.HAPPY, ring = c.line, background = c.inset) }
    Page(sc.title, back, bottom = {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (hint) GuideNote(t2.hint ?: "", title = "Hint") { BuddyHead(40.dp, KamiMood.CURIOUS) }
            InputBar("Answer in French", { hint = !hint })
        }
    }, gap = Spacing.m) {
        // The scene: who you are talking to and how far you are. Small, so the dialogue keeps the screen.
        SoftCard(padding = Spacing.m) {
            SoftRow {
                Box(Modifier.width(72.dp).height(104.dp).clip(RoundedCornerShape(SoftShape.control)).background(c.inset), contentAlignment = Alignment.BottomCenter) {
                    if (greet) AnimatedStickman(Cast.david, Motion.IDLE, Modifier.size(72.dp, 100.dp), widthUnits = 46f)
                    else Stickman(Cast.david, Modifier.size(72.dp, 100.dp), Expression.HAPPY, widthUnits = 46f)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Text("David, the waiter", style = SoftType.strong, color = c.text)
                    SoftProgress(1f / sc.objectives.size, height = 8.dp, color = c.done)
                    Muted("1 of ${sc.objectives.size} goals")
                    Text("Now: answer about sugar", style = SoftType.label, color = c.accent)
                }
            }
        }
        SoftBubble(false, portrait = face) { Line(t1.say, t1.tr) }
        SoftBubble(true) {
            Text(t1.replies.first().accept.first(), style = SoftType.body, color = c.onAccentSoft)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(check, null, Modifier.size(16.dp), tint = c.done)
                Text("Ordered a drink", style = SoftType.label, color = c.done)
            }
        }
        SoftBubble(false, portrait = face) { Line(t2.say, t2.tr) }
    }
}

@Composable
private fun Line(text: String, tr: String?) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
    Column(Modifier.weight(1f, fill = false)) {
        Text(text, style = SoftType.body, color = LocalSoft.current.text)
        tr?.let { Muted(it) }
    }
    Hear("Hear it")
}

// --- 7 · AI tutor ---------------------------------------------------------------------------------

@Composable
private fun Tutor(first: Int) {
    val c = LocalSoft.current
    var mode by remember { mutableIntStateOf(first) }
    val hosts = listOf("Kami" to "Explains in English and corrects you", "Tina" to "Only French, like a chat with a friend", "James" to "Practises a job interview with you")
    val face: @Composable (Dp) -> Unit = { size ->
        when (mode) {
            0 -> BuddyHead(size, background = c.guideSoft)
            1 -> CharacterAvatar(Cast.tina, size = size, expression = Expression.HAPPY, ring = c.line, background = c.inset)
            else -> CharacterAvatar(Cast.james, size = size, expression = Expression.NEUTRAL, ring = c.line, background = c.inset)
        }
    }
    Page("AI tutor", trailing = { QuietButton("New chat", {}) }, tab = 3, bottom = { InputBar(if (mode == 0) "Ask in English or French" else "Write in French") }, gap = Spacing.m) {
        SoftSegments(listOf("Learning", "Immersion", "Interview"), mode, { mode = it })
        SoftRow {
            face(48.dp)
            Column(Modifier.weight(1f)) { Text(hosts[mode].first, style = SoftType.strong, color = c.text); Muted(hosts[mode].second) }
            SoftTag("AI")
        }
        HorizontalDivider(color = c.line)
        when (mode) {
            0 -> {
                SoftBubble(true) { Text("How do I say I don't eat meat?", style = SoftType.body, color = c.onAccentSoft) }
                SoftBubble(false, portrait = { face(36.dp) }) {
                    Text("Put “ne … pas” around the verb, and use “de” after it:", style = SoftType.body, color = c.text)
                    Text("Je ne mange pas de viande.", style = SoftType.heading, color = c.text)
                }
                SoftBubble(true) { Text("Je ne mange pas du poisson.", style = SoftType.body, color = c.onAccentSoft) }
                SoftBubble(false, portrait = { face(36.dp) }) {
                    Text("Very close. After “pas”, du becomes de:", style = SoftType.body, color = c.text)
                    Column(Modifier.fillMaxWidth().sunk().padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Muted("You wrote: du poisson")
                        Text("Better: de poisson", style = SoftType.strong, color = c.done)
                    }
                }
            }
            1 -> {
                SoftBubble(false, portrait = { face(36.dp) }) { Text("Salut ! Tu aimes le fromage ?", style = SoftType.body, color = c.text) }
                SoftBubble(true) { Text("Oui, j'aime le fromage.", style = SoftType.body, color = c.onAccentSoft) }
                SoftBubble(false, portrait = { face(36.dp) }) { Text("Moi aussi ! Et le poisson ?", style = SoftType.body, color = c.text) }
            }
            else -> {
                SoftBubble(false, portrait = { face(36.dp) }) { Text("Bonjour. Comment vous appelez-vous ?", style = SoftType.body, color = c.text) }
                SoftBubble(true) { Text("Bonjour, je m'appelle Sam.", style = SoftType.body, color = c.onAccentSoft) }
                SoftBubble(false, portrait = { face(36.dp) }) { Text("Enchanté. Vous parlez anglais ?", style = SoftType.body, color = c.text) }
            }
        }
    }
}

// --- the design system on one sheet ---------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemSheet() {
    val c = LocalSoft.current
    var seg by remember { mutableIntStateOf(0) }
    Page("Design system") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s), maxItemsInEachRow = 5) {
            listOf("ground" to c.ground, "surface" to c.surface, "inset" to c.inset, "text" to c.text, "muted" to c.muted,
                "accent" to c.accent, "done" to c.done, "guide" to c.guide, "warm" to c.warm, "danger" to c.danger).forEach { (n, v) ->
                Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(SoftShape.small)).background(v).border(1.dp, c.line, RoundedCornerShape(SoftShape.small)))
                    Text(n, style = SoftType.label, color = c.muted)
                }
            }
        }
        SoftCard(gap = Spacing.xs) {
            Text("le café", style = SoftType.learn, color = c.text); Text("Screen title", style = SoftType.title, color = c.text)
            SoftHeading("Section heading"); Text("Body text for reading.", style = SoftType.body, color = c.text); Muted("Secondary text")
        }
        SoftRow { SoftButton("Main action", {}, Modifier.weight(1f)); QuietButton("Other action", {}) }
        SoftRow {
            Box(Modifier.weight(1f).raised(SoftShape.control).padding(Spacing.m), contentAlignment = Alignment.Center) { Text("Raised: read", style = SoftType.label, color = c.text) }
            Box(Modifier.weight(1f).sunk().padding(Spacing.m), contentAlignment = Alignment.Center) { Text("Sunk: type, pick", style = SoftType.label, color = c.text) }
        }
        SoftSegments(listOf("Learning", "Immersion", "Interview"), seg, { seg = it })
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) { SoftTag("Neutral"); SoftTag("Now", Tone.ACCENT); SoftTag("Complete", Tone.DONE); SoftTag("Tip", Tone.GUIDE); SoftTag("5 days", Tone.WARM) }
        SoftRow {
            StepMarker(StepState.DONE, "1", 1f, check, lock); StepMarker(StepState.CURRENT, "2", .8f, check, lock); StepMarker(StepState.NEXT, "3", 0f, check, lock); StepMarker(StepState.LOCKED, "4", 0f, check, lock)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { SoftProgress(.44f); UnitSegments(listOf(1f, .8f, 0f, 0f), listOf(4, 5, 4, 4), "1 of 4 units") }
        }
        SoftCard(padding = Spacing.m, gap = Spacing.xs) {
            Row(Modifier.fillMaxWidth().height(112.dp), verticalAlignment = Alignment.Bottom) {
                Cast.all.forEach { Stickman(it, Modifier.weight(1f).height(112.dp), Expression.HAPPY, Pose.IDLE, widthUnits = 46f) }
                Buddy(64.dp, still = KamiAnim.WAVE)
            }
            Row(Modifier.fillMaxWidth()) {
                Cast.all.forEach { Text(it.name, Modifier.weight(1f), style = SoftType.label, color = c.muted, textAlign = TextAlign.Center) }
                Text("Kami", Modifier.width(64.dp), style = SoftType.label, color = c.muted, textAlign = TextAlign.Center)
            }
        }
        GuideNote("Kami speaks in this tint and nowhere else.", title = "Guide note") { BuddyHead(44.dp) }
    }
}
