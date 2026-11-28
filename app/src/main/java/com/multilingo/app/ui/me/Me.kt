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
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import androidx.annotation.StringRes
import com.multilingo.app.i18n.AppLocale
import com.multilingo.app.i18n.plural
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

/** Achievement id (domain code) → title resource in the interface language. */
@StringRes
fun achievementTitle(id: String): Int = when (id) {
    "first_lesson" -> R.string.ach_first_lesson
    "lessons_10" -> R.string.ach_lessons_10
    "lessons_50" -> R.string.ach_lessons_50
    "perfect_1" -> R.string.ach_perfect_1
    "perfect_10" -> R.string.ach_perfect_10
    "checkpoint_1" -> R.string.ach_checkpoint_1
    "level_1" -> R.string.ach_level_1
    "level_5" -> R.string.ach_level_5
    "streak_3" -> R.string.ach_streak_3
    "streak_7" -> R.string.ach_streak_7
    "streak_30" -> R.string.ach_streak_30
    "words_50" -> R.string.ach_words_50
    "words_200" -> R.string.ach_words_200
    "xp_500" -> R.string.ach_xp_500
    "scenario_1" -> R.string.ach_scenario_1
    "scenario_10" -> R.string.ach_scenario_10
    "tutor_1" -> R.string.ach_tutor_1
    "speaker_20" -> R.string.ach_speaker_20
    else -> error("No title for achievement $id")
}

@Composable
fun MeScreen(vm: AppViewModel, go: (String) -> Unit) {
    val stats = vm.stats()
    ScreenScaffold(vm.profile.name.ifBlank { stringResource(R.string.me_title) }, onBack = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            StatTile(vm.displayedStreak.toString(), stringResource(R.string.me_day_streak), Modifier.weight(1f), "🔥")
            StatTile(vm.totalXp.toString(), stringResource(R.string.me_total_xp), Modifier.weight(1f), "⚡")
            StatTile(stats.wordsLearned.toString(), stringResource(R.string.me_words_learned), Modifier.weight(1f), "📚")
        }
        SectionCard(stringResource(R.string.me_progress), onClick = { go(Routes.PROGRESS) }) { Text(stringResource(R.string.me_progress_body)) }
        SectionCard(stringResource(R.string.me_profile), onClick = { go(Routes.PROFILE) }) { Text(stringResource(R.string.me_profile_body)) }
        SectionCard(stringResource(R.string.settings_title), onClick = { go(Routes.SETTINGS) }) { Text(stringResource(R.string.me_settings_body)) }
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
    ScreenScaffold(stringResource(R.string.progress_title), onBack = onBack) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s), maxItemsInEachRow = 3) {
            StatTile(vm.displayedStreak.toString(), stringResource(R.string.stat_current_streak), Modifier.weight(1f), "🔥")
            StatTile(streak.longest.toString(), stringResource(R.string.stat_longest_streak), Modifier.weight(1f), "🏆")
            StatTile(streak.freezes.toString(), stringResource(R.string.stat_freezes), Modifier.weight(1f), "❄️")
            StatTile(stats.lessonsCompleted.toString(), stringResource(R.string.stat_lessons), Modifier.weight(1f), "📘")
            StatTile(stats.levelsPassed.toString(), stringResource(R.string.stat_levels), Modifier.weight(1f), "🎓")
            StatTile(stats.scenariosCompleted.toString(), stringResource(R.string.stat_conversations), Modifier.weight(1f), "💬")
        }
        SectionCard(stringResource(R.string.progress_week)) { WeekChart(vm.xpByDay(), vm.profile.settings.dailyGoalXp) }
        SectionCard(stringResource(R.string.progress_cefr)) {
            val prog = vm.progression
            val state = vm.courseState()
            val classified = a.levels.filter { it.coverage.isNotEmpty() } // no grammar data = no CEFR claim
            if (classified.isEmpty()) Text(stringResource(R.string.progress_cefr_unavailable))
            classified.groupBy { it.cefr.substringBefore('.') }.forEach { (band, levels) ->
                val done = levels.count { prog?.levelCompleted(it.ordinal, state) == true }
                Text(plural(R.plurals.progress_band, levels.size, band, done, levels.size), style = MaterialTheme.typography.titleSmall)
                ProgressBar(done.toFloat() / levels.size, color = app.success, height = 10.dp)
            }
            if (classified.isNotEmpty()) Text(stringResource(R.string.progress_cefr_note),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(stringResource(R.string.progress_achievements, unlocked.size, Achievements.all.size)) {
            Achievements.all.forEach { ach ->
                val got = ach.id in unlocked
                Column {
                    Text(stringResource(if (got) R.string.achievement_got else R.string.achievement_todo, stringResource(achievementTitle(ach.id))), fontWeight = if (got) FontWeight.Bold else FontWeight.Normal)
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
    val dayTemplate = stringResource(R.string.a11y_day_xp)
    val sep = stringResource(R.string.list_separator)
    val desc = days.zip(values).joinToString(sep) { (d, v) -> dayTemplate.format(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), v) }
    val a11y = stringResource(R.string.a11y_week_chart, desc)
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = a11y }) {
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
    ScreenScaffold(stringResource(R.string.profile_title), onBack = onBack) {
        SectionCard(stringResource(R.string.profile_you)) {
            OutlinedTextField(name, { name = it.take(40); vm.setName(name) }, label = { Text(stringResource(R.string.profile_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        SectionCard(stringResource(R.string.profile_languages)) {
            Text(stringResource(R.string.profile_languages_body),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LangPicker(vm, stringResource(R.string.lang_native), langs.native) { c -> vm.updateLanguages { it.copy(native = c) } }
            LangPicker(vm, stringResource(R.string.lang_ui), langs.ui, extra = AppLocale.pseudo,
                note = stringResource(R.string.lang_ui_note, AppLocale.translated.joinToString(stringResource(R.string.list_separator)) { vm.registry[it]?.nativeName ?: it })) { c ->
                vm.updateLanguages { it.copy(ui = c) } // interface only: course, progress and learning language are unchanged
            }
            LangPicker(vm, stringResource(R.string.lang_translation), langs.translationLang) { c -> vm.updateLanguages { it.copy(translation = c) } }
            LangPicker(vm, stringResource(R.string.lang_pronunciation), langs.pronunciationLang) { c -> vm.updateLanguages { it.copy(pronunciation = c) } }
            vm.active?.let { a -> Text(stringResource(R.string.profile_explained_in, vm.registry[a.explain]?.displayName(langs.ui) ?: a.explain), fontWeight = FontWeight.Bold) }
        }
        SectionCard(stringResource(R.string.profile_courses)) {
            vm.courses.forEach { c ->
                val current = vm.active?.course?.id == c.id
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((vm.registry[c.target]?.displayName(langs.ui) ?: c.target).let { if (current) stringResource(R.string.profile_current, it) else it }, Modifier.weight(1f))
                    if (!current) OutlinedButton(onClick = { vm.switchCourse(c.id) }) { Text(stringResource(R.string.action_switch)) }
                }
            }
        }
        SectionCard(stringResource(R.string.profile_account)) { AccountSection(vm) }
    }
}

@Composable
private fun LangPicker(vm: AppViewModel, label: String, value: String, note: String? = null, extra: List<String> = emptyList(), onPick: (String) -> Unit) {
    val optionText = stringResource(R.string.lang_option)
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        OutlinedButton(onClick = { open = true }) { Text(vm.registry[value]?.let { optionText.format(it.nativeName, it.displayName(vm.profile.languages.ui)) } ?: value) }
        note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            vm.registry.all.forEach { l ->
                DropdownMenuItem(text = { Text(optionText.format(l.nativeName, l.displayName(vm.profile.languages.ui))) }, onClick = { open = false; onPick(l.code) })
            }
            // Debug builds: pseudo-locales for localisation testing (never shown in release builds).
            extra.forEach { tag -> DropdownMenuItem(text = { Text(tag) }, onClick = { open = false; onPick(tag) }) }
        }
    }
}

@Suppress("unused")
private fun LanguagePrefs.describe() = "$native/$ui/$translationLang/$pronunciationLang"
