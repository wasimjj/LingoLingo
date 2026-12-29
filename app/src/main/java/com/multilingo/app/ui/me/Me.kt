package com.multilingo.app.ui.me

import com.multilingo.app.ui.components.flicker
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import com.multilingo.app.data.LanguagePrefs
import com.multilingo.app.domain.AchievementState
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.Sparks
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.SectionCard
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.home.AccountSection
import com.multilingo.app.ui.home.openingMotion
import com.multilingo.app.ui.soft.FitWords
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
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

/** The title resource holds the name, then how it is earned ("First steps · finish a lesson"): the two apart. */
@Composable
internal fun achievementText(id: String): Pair<String, String?> {
    val parts = stringResource(achievementTitle(id)).split(stringResource(R.string.dot_separator), limit = 2)
    return parts[0] to parts.getOrNull(1)
}

@Composable
fun MeScreen(vm: AppViewModel, go: (String) -> Unit) {
    val stats = vm.stats()
    ScreenScaffold(vm.profile.name.ifBlank { stringResource(R.string.me_title) }, onBack = null) {
        val c = LocalSoft.current
        GuideNote(stringResource(if (vm.practicedToday) R.string.me_kami_done else R.string.me_kami_open), title = vm.active?.course?.title) { Buddy(Modifier.size(64.dp), BuddyMood.HAPPY, BuddyAnim.WAVE, openingMotion()) }
        Tiles(listOf(
            Stat(R.drawable.ic_flame, vm.displayedStreak.toString(), stringResource(R.string.me_day_streak), live = vm.practicedToday && vm.displayedStreak > 0),
            Stat(R.drawable.ic_bolt, vm.totalXp.toString(), stringResource(R.string.me_total_xp)),
            Stat(R.drawable.ic_book, stats.wordsLearned.toString(), stringResource(R.string.me_words_learned)),
        ))
        SoftCard(gap = 0.dp, padding = Spacing.m) {
            LinkRow(stringResource(R.string.me_progress), stringResource(R.string.me_progress_body), { go(Routes.PROGRESS) })
            // Needs a server: without one there are no other learners to show, and none are invented.
            if (vm.account.configured) {
                HorizontalDivider(color = c.line)
                LinkRow(stringResource(R.string.board_title), stringResource(R.string.board_body), { go(Routes.LEADERBOARD) })
            }
            HorizontalDivider(color = c.line)
            LinkRow(stringResource(R.string.me_profile), stringResource(R.string.me_profile_body), { go(Routes.PROFILE) })
            HorizontalDivider(color = c.line)
            LinkRow(stringResource(R.string.settings_title), stringResource(R.string.me_settings_body), { go(Routes.SETTINGS) })
            if (com.multilingo.app.BuildConfig.QA) { HorizontalDivider(color = c.line); com.multilingo.app.ui.qa.QaLink(go) }
        }
    }
}

private class Stat(val icon: Int, val value: String, val label: String, val live: Boolean = false)

/** Figures in rows of three, equally high; with large text one per line. */
@Composable
private fun Tiles(all: List<Stat>) {
    val c = LocalSoft.current
    if (largeText()) SoftCard(gap = Spacing.s) {
        all.forEach { s -> SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
            Icon(painterResource(s.icon), null, Modifier.size(22.dp).flicker(s.live), tint = c.warm); Text(s.value, style = SoftType.title, color = c.text); WholeWords(s.label, SoftType.small, Modifier.weight(1f), c.muted)
        } }
    } else FitWords(all.map { it.label }, SoftType.label, 16.dp, columns = 3, gap = Spacing.s) { fit, height ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) { all.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) { row.forEach { s ->
            Column(Modifier.weight(1f).raised(16.dp, 3.dp).semantics(mergeDescendants = true) {}.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(s.icon), null, Modifier.size(22.dp).flicker(s.live), tint = c.warm)
                Text(s.value, style = SoftType.title, color = c.text)
                Text(s.label, Modifier.heightIn(min = height), style = fit, color = c.muted, textAlign = TextAlign.Center)
            }
        } } } }
    }
}

@Composable
fun ProgressScreen(vm: AppViewModel, onBack: () -> Unit) {
    val a = vm.active ?: return
    val stats = vm.stats()
    val streak = vm.streakState
    val unlocked = vm.unlockedAchievements()
    val new = rememberSaveable { vm.newAchievements() } // marked "New" this once; opening the list celebrates nothing again
    LaunchedEffect(Unit) { vm.achievementsViewed(new) }
    ScreenScaffold(stringResource(R.string.progress_title), onBack = onBack) {
        Tiles(listOf(
            Stat(R.drawable.ic_flame, vm.displayedStreak.toString(), stringResource(R.string.stat_current_streak)),
            Stat(R.drawable.ic_star, streak.longest.toString(), stringResource(R.string.stat_longest_streak)),
            Stat(R.drawable.ic_snowflake, streak.freezes.toString(), stringResource(R.string.stat_freezes)),
            Stat(R.drawable.ic_book, stats.lessonsCompleted.toString(), stringResource(R.string.stat_lessons)),
            Stat(R.drawable.ic_check, stats.levelsPassed.toString(), stringResource(R.string.stat_levels)),
            Stat(R.drawable.ic_speaker, stats.scenariosCompleted.toString(), stringResource(R.string.stat_conversations)),
        ))
        SectionCard(stringResource(R.string.progress_week)) {
            // XP per day; the goal is practice time now, so it is a line of text, not a line on this chart.
            WeekChart(vm.xpByDay(), 0)
            if (vm.goalPlan.chosen) Muted(stringResource(R.string.progress_goal_line, vm.timeGoal.target))
        }
        SectionCard(stringResource(R.string.progress_cefr)) {
            val prog = vm.progression
            val state = vm.courseState()
            val classified = a.levels.filter { it.coverage.isNotEmpty() } // no grammar data = no CEFR claim
            if (classified.isEmpty()) Muted(stringResource(R.string.progress_cefr_unavailable))
            classified.groupBy { it.cefr.substringBefore('.') }.forEach { (band, levels) ->
                val done = levels.count { prog?.levelCompleted(it.ordinal, state) == true }
                Text(plural(R.plurals.progress_band, levels.size, band, done, levels.size), style = SoftType.strong)
                SoftProgress(done.toFloat() / levels.size, color = LocalSoft.current.done)
            }
            if (classified.isNotEmpty()) Muted(stringResource(R.string.progress_cefr_note))
        }
        SectionCard(stringResource(R.string.progress_achievements, unlocked.size, Achievements.all.size)) {
            Achievements.all.forEach { ach ->
                val st = Achievements.state(ach, stats, unlocked, new)
                val got = st == AchievementState.UNLOCKED || st == AchievementState.NEW
                val c = LocalSoft.current
                val state = stringResource(if (got) R.string.a11y_achieved else R.string.a11y_not_yet)
                val (name, how) = achievementText(ach.id)
                SoftRow(Modifier.heightIn(min = 48.dp).semantics(mergeDescendants = true) { stateDescription = state }) {
                    AchievementBadge(ach.id, got, size = 36.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(name, style = SoftType.strong, color = if (got) c.text else c.muted)
                        how?.let { Muted(it) }
                        if (st == AchievementState.IN_PROGRESS) SoftProgress(ach.progress(stats).toFloat() / ach.target, height = 6.dp)
                    }
                    when (st) {
                        AchievementState.NEW -> SoftTag(stringResource(R.string.ach_new), Tone.DONE)
                        AchievementState.UNLOCKED -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp), tint = c.done)
                        else -> Column(horizontalAlignment = Alignment.End) { // what it pays, and how far along it is
                            SoftTag(stringResource(R.string.sparks_amount, Sparks.achievement(ach.tier)), Tone.GUIDE)
                            if (st == AchievementState.IN_PROGRESS) Muted("${ach.progress(stats)}/${ach.target}")
                        }
                    }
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
        if (goal > 0) {
            val y = size.height - size.height * goal / max
            drawLine(goalColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 3f)
        }
    }
    Row(Modifier.fillMaxWidth()) {
        days.forEach { d -> Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center) }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    val langs = vm.profile.languages
    ScreenScaffold(stringResource(R.string.profile_title), onBack = onBack) {
        SectionCard(stringResource(R.string.profile_you)) {
            OutlinedTextField(name, { name = it.take(40); vm.setName(name) }, label = { Text(stringResource(R.string.profile_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            var asking by remember { mutableStateOf(false) }
            if (asking) com.multilingo.app.ui.home.ReasonDialog(vm) { asking = false }
            LinkRow(stringResource(R.string.why_title), com.multilingo.app.domain.Reason.of(vm.profile.why)?.let { stringResource(com.multilingo.app.ui.home.reasonText(it)) }, { asking = true })
        }
        SectionCard(stringResource(R.string.profile_languages)) {
            Muted(stringResource(R.string.profile_languages_body))
            LangPicker(vm, stringResource(R.string.lang_native), langs.native) { c -> vm.updateLanguages { it.copy(native = c) } }
            LangPicker(vm, stringResource(R.string.lang_ui), langs.ui, extra = AppLocale.pseudo,
                note = stringResource(R.string.lang_ui_note, AppLocale.translated.joinToString(stringResource(R.string.list_separator)) { vm.registry[it]?.nativeName ?: it })) { c ->
                vm.updateLanguages { it.copy(ui = c) } // interface only: course, progress and learning language are unchanged
            }
            LangPicker(vm, stringResource(R.string.lang_translation), langs.translationLang) { c -> vm.updateLanguages { it.copy(translation = c) } }
            LangPicker(vm, stringResource(R.string.lang_pronunciation), langs.pronunciationLang) { c -> vm.updateLanguages { it.copy(pronunciation = c) } }
            vm.active?.let { a -> Text(stringResource(R.string.profile_explained_in, vm.registry[a.explain]?.displayName(langs.ui) ?: a.explain), style = SoftType.strong) }
        }
        SectionCard(stringResource(R.string.profile_courses)) {
            vm.courses.forEach { c ->
                val current = vm.active?.course?.id == c.id
                val name = vm.registry[c.target]?.displayName(langs.ui) ?: c.target
                if (current) SoftRow(Modifier.heightIn(min = 48.dp)) { Text(name, Modifier.weight(1f), style = SoftType.strong); SoftTag(stringResource(R.string.profile_current_tag), Tone.DONE) }
                else SoftRow(Modifier.heightIn(min = 48.dp)) { Text(name, Modifier.weight(1f), style = SoftType.strong); QuietButton(stringResource(R.string.action_switch), { vm.switchCourse(c.id) }) }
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
        HorizontalDivider(color = LocalSoft.current.line)
        LinkRow(label, vm.registry[value]?.let { optionText.format(it.nativeName, it.displayName(vm.profile.languages.ui)) } ?: value, { open = true })
        note?.let { Muted(it) }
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
