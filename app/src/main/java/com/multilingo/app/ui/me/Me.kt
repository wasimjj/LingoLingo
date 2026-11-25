package com.multilingo.app.ui.me

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.domain.Achievements
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import com.multilingo.app.ui.components.Space
import com.multilingo.app.ui.components.StatTile
import com.multilingo.app.ui.home.AccountSection
import com.multilingo.app.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Achievement names (interface language strings; English for now). */
fun achievementTitle(id: String): String = when (id) {
    "first_lesson" -> "First steps · finish a lesson"
    "lessons_10" -> "Getting going · 10 lessons"
    "lessons_50" -> "Dedicated · 50 lessons"
    "perfect_1" -> "Flawless · a perfect lesson"
    "perfect_10" -> "Precision · 10 perfect lessons"
    "checkpoint_1" -> "Checkpoint · pass a checkpoint"
    "level_1" -> "Level up · pass a level test"
    "level_5" -> "Five levels · pass 5 level tests"
    "streak_3" -> "On a roll · 3-day streak"
    "streak_7" -> "One week · 7-day streak"
    "streak_30" -> "Habit · 30-day streak"
    "words_50" -> "Word collector · 50 words learned"
    "words_200" -> "Lexicon · 200 words learned"
    "xp_500" -> "500 XP"
    "scenario_1" -> "Conversation starter · a scenario"
    "scenario_10" -> "Social · 10 scenarios"
    "tutor_1" -> "Curious · chat with the tutor"
    "speaker_20" -> "Speaker · 20 speaking exercises"
    else -> id
}

@Composable
fun MeScreen(vm: AppViewModel, go: (String) -> Unit) {
    val stats = vm.stats()
    ScreenScaffold(vm.profile.name.ifBlank { "Me" }, onBack = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            StatTile(vm.displayedStreak.toString(), "day streak", Modifier.weight(1f), "🔥")
            StatTile(vm.totalXp.toString(), "total XP", Modifier.weight(1f), "⚡")
            StatTile(stats.wordsLearned.toString(), "words learned", Modifier.weight(1f), "📚")
        }
        SectionCard("Progress and achievements", onClick = { go(Routes.PROGRESS) }) { Text("Statistics, weekly chart, CEFR progress, achievements") }
        SectionCard("Profile and languages", onClick = { go(Routes.PROFILE) }) { Text("Name, languages, courses, account and sync") }
        SectionCard("Settings", onClick = { go(Routes.SETTINGS) }) { Text("Daily goal, sound, speech, display and accessibility") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProgressScreen(vm: AppViewModel, onBack: () -> Unit) {
    val a = vm.active ?: return
    val stats = vm.stats()
    val streak = vm.streakState
    val app = LocalAppColors.current
    val unlocked = vm.unlockedAchievements()
    ScreenScaffold("Progress", onBack = onBack) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s), maxItemsInEachRow = 3) {
            StatTile("${vm.displayedStreak}", "current streak", Modifier.weight(1f), "🔥")
            StatTile("${streak.longest}", "longest streak", Modifier.weight(1f), "🏆")
            StatTile("${streak.freezes}", "streak freezes", Modifier.weight(1f), "❄️")
            StatTile("${stats.lessonsCompleted}", "lessons", Modifier.weight(1f), "📘")
            StatTile("${stats.levelsPassed}", "levels passed", Modifier.weight(1f), "🎓")
            StatTile("${stats.scenariosCompleted}", "conversations", Modifier.weight(1f), "💬")
        }
        SectionCard("This week") { WeekChart(vm.xpByDay(), vm.profile.settings.dailyGoalXp) }
        SectionCard("CEFR progress") {
            val prog = vm.progression
            val state = vm.courseState()
            a.levels.groupBy { it.cefr.substringBefore('.') }.forEach { (band, levels) ->
                val done = levels.count { prog?.levelCompleted(it.ordinal, state) == true }
                Text("$band · $done/${levels.size} level${if (levels.size > 1) "s" else ""}", style = MaterialTheme.typography.titleSmall)
                ProgressBar(done.toFloat() / levels.size, color = app.success, height = 10.dp)
            }
            Text("Levels map to CEFR bands as described in each level; MultiLingo is not an official CEFR exam.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard("Achievements · ${unlocked.size}/${Achievements.all.size}") {
            Achievements.all.forEach { ach ->
                val got = ach.id in unlocked
                Column {
                    Text((if (got) "🏅 " else "◻️ ") + achievementTitle(ach.id), fontWeight = if (got) FontWeight.Bold else FontWeight.Normal)
                    if (!got) ProgressBar(ach.progress(stats).toFloat() / ach.target, height = 6.dp)
                }
            }
        }
    }
}

@Composable
private fun WeekChart(xpByDay: Map<LocalDate, Int>, goal: Int) {
    val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
    val values = days.map { xpByDay[it] ?: 0 }
    val max = maxOf(goal, values.maxOrNull() ?: 0, 1)
    val bar = MaterialTheme.colorScheme.primary
    val goalColor = LocalAppColors.current.xp
    val desc = days.zip(values).joinToString { (d, v) -> "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} $v XP" }
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "XP in the last 7 days: $desc" }) {
        val w = size.width / 7
        values.forEachIndexed { i, v ->
            val h = size.height * v / max
            drawRoundRect(bar, Offset(i * w + w * 0.2f, size.height - h), Size(w * 0.6f, h), CornerRadius(8f, 8f))
        }
        val y = size.height - size.height * goal / max
        drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f)
    }
    Row(Modifier.fillMaxWidth()) {
        days.forEach { d -> Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    val langs = vm.profile.languages
    ScreenScaffold("Profile", onBack = onBack) {
        SectionCard("You") {
            OutlinedTextField(name, { name = it.take(40); vm.setName(name) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        SectionCard("Languages") {
            Text("Each role can be a different language. Explanations fall back to another language if a course isn't translated yet.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LangPicker(vm, "Native language", langs.native) { c -> vm.updateLanguages { it.copy(native = c) } }
            LangPicker(vm, "App interface", langs.ui, note = "The app's own text is English for now.") { c -> vm.updateLanguages { it.copy(ui = c) } }
            LangPicker(vm, "Explanations and translations", langs.translationLang) { c -> vm.updateLanguages { it.copy(translation = c) } }
            LangPicker(vm, "Pronunciation guides", langs.pronunciationLang) { c -> vm.updateLanguages { it.copy(pronunciation = c) } }
            vm.active?.let { a -> Text("Current course is explained in: " + (vm.registry[a.explain]?.displayName(langs.ui) ?: a.explain), fontWeight = FontWeight.Bold) }
        }
        SectionCard("Courses") {
            vm.courses.forEach { c ->
                val current = vm.active?.course?.id == c.id
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((vm.registry[c.target]?.displayName(langs.ui) ?: c.target) + if (current) "  (current)" else "", Modifier.weight(1f))
                    if (!current) OutlinedButton(onClick = { vm.switchCourse(c.id) }) { Text("Switch") }
                }
            }
        }
        SectionCard("Account & sync") { AccountSection(vm) }
    }
}

@Composable
private fun LangPicker(vm: AppViewModel, label: String, value: String, note: String? = null, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        OutlinedButton(onClick = { open = true }) { Text(vm.registry[value]?.let { "${it.nativeName} · ${it.displayName(vm.profile.languages.ui)}" } ?: value) }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            vm.registry.all.forEach { l ->
                DropdownMenuItem(text = { Text("${l.nativeName} · ${l.displayName(vm.profile.languages.ui)}") }, onClick = { open = false; onPick(l.code) })
            }
        }
    }
}

@Suppress("unused")
private fun LanguagePrefs.describe() = "$native/$ui/$translationLang/$pronunciationLang"
