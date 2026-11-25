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
fun ResultScreen(vm: AppViewModel, summary: ResultSummary) {
    val r = summary.result
    val app = LocalAppColors.current
    BackHandler { vm.closeResult() }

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
                        summary.courseCompleted -> "Course complete!"
                        r.kind == SessionKind.LESSON -> "Lesson complete!"
                        r.kind == SessionKind.MISTAKES -> "Review complete!"
                        else -> "Practice complete!"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ResultStat("Total XP", "+${r.xp}", app.xp, Modifier.weight(1f))
                    ResultStat("Accuracy", "${r.accuracy}%", app.success, Modifier.weight(1f))
                    ResultStat("Time", formatDuration(r.durationMillis), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                }
                if (r.bestCombo >= 3) Text("Best combo: ${r.bestCombo} in a row 🔥", style = MaterialTheme.typography.titleMedium)
                if (summary.streakExtended) {
                    Card(colors = CardDefaults.cardColors(containerColor = app.streak.copy(alpha = 0.15f)), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_flame), null, tint = app.streak, modifier = Modifier.size(40.dp))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text("${summary.streak} day streak!", style = MaterialTheme.typography.titleLarge, color = app.streak)
                                val extra = buildList {
                                    if (summary.freezesUsed > 0) add("${summary.freezesUsed} streak freeze${if (summary.freezesUsed > 1) "s" else ""} saved your streak.")
                                    if (summary.freezeEarned) add("You earned a streak freeze! ❄️")
                                    if (isEmpty()) add("Come back tomorrow to keep it going.")
                                }
                                extra.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                }
                if (summary.goalJustReached) {
                    Text("Daily goal reached! 🎯", style = MaterialTheme.typography.titleMedium, color = app.success)
                }
                if (r.missed.isNotEmpty()) {
                    Text(
                        "${r.missed.size} item${if (r.missed.size > 1) "s" else ""} added to your Review list.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Centered {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChunkyButton("Continue", { vm.closeResult() }, Modifier.fillMaxWidth())
                if (r.missed.isNotEmpty()) {
                    ChunkyButton("Review mistakes now", { vm.closeResult(reviewMistakes = true) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
                }
            }
        }
    }
}

@Composable
private fun ResultStat(label: String, value: String, color: Color, modifier: Modifier) {
    Card(
        modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value" },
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
