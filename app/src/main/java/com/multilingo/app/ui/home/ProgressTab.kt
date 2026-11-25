package com.multilingo.app.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.theme.LocalAppColors
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun ProgressTab(vm: AppViewModel) {
    val app = LocalAppColors.current
    val p = vm.profile
    val goal = p.settings.dailyGoalXp
    Centered {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("${vm.displayedStreak}", "Day streak", R.drawable.ic_flame, app.streak, Modifier.weight(1f))
                StatCard("${p.streak.longest}", "Longest streak", R.drawable.ic_flame, app.streak.copy(alpha = 0.7f), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("${p.totalXp}", "Total XP", R.drawable.ic_bolt, app.xp, Modifier.weight(1f))
                StatCard("${p.streak.freezes}", "Streak freezes", R.drawable.ic_snowflake, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }

            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    GoalRing(vm.todayXp / goal.toFloat(), Modifier.size(84.dp))
                    Column(Modifier.padding(start = 16.dp)) {
                        Text("Today", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text("${vm.todayXp} of $goal XP", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (vm.todayXp >= goal) "Goal reached. Great job!" else "${goal - vm.todayXp} XP to go",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Last 7 days", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    WeekChart(vm)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Courses", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                    vm.courses.forEach { c ->
                        val cp = vm.courseProgress(c)
                        val done = c.lessons.count { cp.isCompleted(it.id) }
                        val words = c.lessons.filter { cp.isCompleted(it.id) }.sumOf { it.words.size }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${c.flag}  ${c.title}", style = MaterialTheme.typography.titleMedium)
                            ProgressBar(done / c.lessons.size.toFloat(), Modifier.fillMaxWidth(), height = 12.dp)
                            Text("$done of ${c.lessons.size} lessons · $words words learned · ${p.mistakesFor(c.id).size} to review",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, icon: Int, tint: Color, modifier: Modifier) {
    Card(modifier.semantics(mergeDescendants = true) { contentDescription = "$label: $value" }) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(32.dp))
            Column(Modifier.padding(start = 10.dp)) {
                Text(value, style = MaterialTheme.typography.headlineSmall)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GoalRing(fraction: Float, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = LocalAppColors.current.xp
    val pct = (fraction.coerceIn(0f, 1f) * 100).toInt()
    Box(modifier.semantics { contentDescription = "Daily goal $pct percent" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
            drawArc(track, 0f, 360f, false, style = stroke)
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, style = stroke)
        }
        Text("$pct%", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun WeekChart(vm: AppViewModel) {
    val today = LocalDate.now()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val values = days.map { vm.profile.xpOn(it) }
    val goal = vm.profile.settings.dailyGoalXp
    val max = maxOf(goal, values.maxOrNull() ?: 0).coerceAtLeast(1)
    val bar = MaterialTheme.colorScheme.primary
    val reached = LocalAppColors.current.xp
    val goalLine = MaterialTheme.colorScheme.outline
    val summary = days.zip(values).joinToString { (d, v) -> "${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} $v XP" }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "XP per day: $summary" }) {
        Canvas(Modifier.fillMaxWidth().height(140.dp).padding(top = 12.dp)) {
            val slot = size.width / 7f
            val bw = slot * 0.55f
            val goalY = size.height * (1f - goal / max.toFloat())
            drawLine(goalLine, Offset(0f, goalY), Offset(size.width, goalY), strokeWidth = 2.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = (v / max.toFloat()) * size.height
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(
                    color = if (v >= goal) reached else bar,
                    topLeft = Offset(x, size.height - h.coerceAtLeast(2f)),
                    size = Size(bw, h.coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            days.forEachIndexed { i, d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    Text("${values[i]}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
