package com.multilingo.app.ui.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.multilingo.app.i18n.plural
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.theme.LocalAppColors

@Composable
fun ResultScreen(vm: AppViewModel, summary: ResultSummary, onContinue: () -> Unit, onReviewMistakes: () -> Unit) {
    val r = summary.result
    val app = LocalAppColors.current
    BackHandler { onContinue() }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Centered(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(if (summary.courseCompleted) "🏆" else if (r.accuracy == 100) "🌟" else "🎉", style = MaterialTheme.typography.displayLarge)
                Text(
                    when {
                        summary.levelTestPassed == true -> stringResource(R.string.result_test_passed)
                        summary.levelTestPassed == false -> stringResource(R.string.result_test_failed)
                        summary.courseCompleted -> stringResource(R.string.result_course_complete)
                        r.kind == SessionKind.LESSON -> stringResource(R.string.result_lesson_complete)
                        r.kind == SessionKind.MISTAKES -> stringResource(R.string.result_review_complete)
                        else -> stringResource(R.string.result_practice_complete)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ResultStat(stringResource(R.string.result_total_xp), stringResource(R.string.result_xp_value, r.xp), app.xp, Modifier.weight(1f))
                    ResultStat(stringResource(R.string.result_accuracy), stringResource(R.string.result_percent_value, r.accuracy), app.success, Modifier.weight(1f))
                    ResultStat(stringResource(R.string.result_time), formatDuration(r.durationMillis), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                if (r.bestCombo >= 3) Text(stringResource(R.string.result_combo, r.bestCombo), style = MaterialTheme.typography.titleMedium)
                if (summary.streakExtended) {
                    Card(colors = CardDefaults.cardColors(containerColor = app.streak.copy(alpha = 0.15f)), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_flame), null, tint = app.streak, modifier = Modifier.size(40.dp))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(plural(R.plurals.result_streak, summary.streak, summary.streak), style = MaterialTheme.typography.titleLarge, color = app.streak)
                                val used = plural(R.plurals.result_freezes_used, summary.freezesUsed, summary.freezesUsed)
                                val earned = stringResource(R.string.result_freeze_earned)
                                val comeBack = stringResource(R.string.result_come_back)
                                val extra = buildList {
                                    if (summary.freezesUsed > 0) add(used)
                                    if (summary.freezeEarned) add(earned)
                                    if (isEmpty()) add(comeBack)
                                }
                                extra.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                }
                if (summary.goalJustReached) {
                    Text(stringResource(R.string.home_goal_reached), style = MaterialTheme.typography.titleMedium, color = app.success)
                }
                if (r.missed.isNotEmpty()) {
                    Text(
                        plural(R.plurals.result_missed, r.missed.size, r.missed.size),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Centered {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (summary.levelTestPassed == false) {
                    Text(stringResource(R.string.result_pass_mark, summary.passMark ?: 0),
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                (summary.testLevel?.let { stringResource(R.string.home_level_test, it) } ?: summary.title)?.let { Text(it, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
                if (summary.achievements.isNotEmpty()) {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(plural(R.plurals.result_new_achievements, summary.achievements.size), style = MaterialTheme.typography.titleMedium)
                            summary.achievements.forEach { Text(stringResource(com.multilingo.app.ui.me.achievementTitle(it))) }
                        }
                    }
                }
                ChunkyButton(stringResource(R.string.action_continue), onContinue, Modifier.fillMaxWidth())
                if (r.missed.isNotEmpty()) {
                    ChunkyButton(stringResource(R.string.result_review_mistakes), { onReviewMistakes() }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
                }
            }
        }
    }
}

@Composable
private fun ResultStat(label: String, value: String, color: Color, modifier: Modifier) {
    val a11y = stringResource(R.string.a11y_stat, label, value)
    Card(
        modifier.semantics(mergeDescendants = true) { contentDescription = a11y },
        colors = CardDefaults.cardColors(containerColor = color),
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Color.White)
            Card(Modifier.fillMaxWidth().padding(3.dp)) {
                Text(value, style = MaterialTheme.typography.titleLarge, color = color, modifier = Modifier.fillMaxWidth().padding(10.dp), textAlign = TextAlign.Center)
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
