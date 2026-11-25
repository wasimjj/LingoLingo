package com.multilingo.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.Course
import com.multilingo.app.data.CourseUnit
import com.multilingo.app.data.Lesson
import com.multilingo.app.data.LessonStatus
import com.multilingo.app.data.lessonStatus
import com.multilingo.app.data.nextLesson
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

private sealed interface PathRow {
    data object Goal : PathRow
    data class Header(val unitIndex: Int, val unit: CourseUnit) : PathRow
    data class Node(val lesson: Lesson, val unitIndex: Int, val indexInUnit: Int, val globalIndex: Int) : PathRow
    data object Finish : PathRow
}

// Zig-zag horizontal offsets that make the path wind.
private val Offsets = listOf(0, 48, 72, 48, 0, -48, -72, -48)

@Composable
fun PathTab(vm: AppViewModel, course: Course, snackbar: SnackbarHostState) {
    val progress = vm.courseProgress(course)
    val next = nextLesson(course, progress)
    val rows = buildList {
        add(PathRow.Goal)
        var g = 0
        course.units.forEachIndexed { ui, unit ->
            add(PathRow.Header(ui, unit))
            unit.lessons.forEachIndexed { li, l -> add(PathRow.Node(l, ui, li, g++)) }
        }
        add(PathRow.Finish)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var tipUnit by rememberSaveable { mutableStateOf<Int?>(null) }

    // Bring the next lesson into view when the path opens or the course changes.
    LaunchedEffect(course.id) {
        val idx = rows.indexOfFirst { it is PathRow.Node && it.lesson.id == next?.id }
        if (idx > 2) listState.scrollToItem((idx - 2).coerceAtLeast(0))
    }

    Centered {
        LazyColumn(state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows.size, key = { i ->
                when (val r = rows[i]) {
                    PathRow.Goal -> "goal"; PathRow.Finish -> "finish"
                    is PathRow.Header -> "h-${r.unit.id}"; is PathRow.Node -> "n-${r.lesson.id}"
                }
            }) { i ->
                when (val row = rows[i]) {
                    PathRow.Goal -> DailyGoalCard(vm, next, onStart = { next?.let { vm.startLesson(it.id) } })
                    is PathRow.Header -> UnitHeader(row.unitIndex, row.unit, onTips = { tipUnit = row.unitIndex })
                    is PathRow.Node -> {
                        val status = lessonStatus(course, progress, row.lesson.id)
                        LessonNode(
                            lesson = row.lesson,
                            status = status,
                            isNext = row.lesson.id == next?.id,
                            offsetDp = Offsets[row.globalIndex % Offsets.size],
                            onClick = {
                                if (status == LessonStatus.LOCKED) scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    snackbar.showSnackbar("Finish the lessons before this one to unlock “${row.lesson.title}”.")
                                } else selected = row.lesson.id
                            },
                        )
                    }
                    PathRow.Finish -> FinishCard(done = next == null || course.lessons.all { progress.isCompleted(it.id) }, course)
                }
            }
        }
    }

    selected?.let { id ->
        val lesson = course.lesson(id) ?: return@let
        val unitIdx = course.unitIndexOf(id)
        val unit = course.units[unitIdx]
        val record = progress.lessons[id]
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(lesson.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Unit ${unitIdx + 1} · Lesson ${unit.lessons.indexOf(lesson) + 1} of ${unit.lessons.size}")
                    Text("New words: " + lesson.words.joinToString { it.target }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (record != null && record.timesCompleted > 0) Text("Completed ${record.timesCompleted}× · best ${record.bestAccuracy}%")
                }
            },
            confirmButton = {
                TextButton(onClick = { selected = null; vm.startLesson(id) }) {
                    Text(if (record != null && record.timesCompleted > 0) "Practice again" else "Start lesson")
                }
            },
            dismissButton = {
                TextButton(onClick = { selected = null; tipUnit = unitIdx }) { Text("Unit tips") }
            },
        )
    }
    tipUnit?.let { i ->
        val unit = course.units[i]
        AlertDialog(
            onDismissRequest = { tipUnit = null },
            icon = { Icon(painterResource(R.drawable.ic_book), null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Unit ${i + 1}: ${unit.title}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(unit.tip.ifBlank { "No tips for this unit yet." }, style = MaterialTheme.typography.bodyLarge)
                }
            },
            confirmButton = { TextButton(onClick = { tipUnit = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun DailyGoalCard(vm: AppViewModel, next: Lesson?, onStart: () -> Unit) {
    val goal = vm.profile.settings.dailyGoalXp
    val xp = vm.todayXp
    val app = LocalAppColors.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (xp >= goal) "Daily goal reached! 🎉" else "Daily goal",
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text("$xp / $goal XP", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            ProgressBar(xp / goal.toFloat(), Modifier.fillMaxWidth(), color = app.xp)
            if (next != null) ChunkyButton("Continue: ${next.title}", onStart, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun UnitHeader(index: Int, unit: CourseUnit, onTips: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(scheme.primary).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("UNIT ${index + 1}", style = MaterialTheme.typography.labelMedium, color = scheme.onPrimary.copy(alpha = 0.8f))
            Text(unit.title, style = MaterialTheme.typography.titleLarge, color = scheme.onPrimary, modifier = Modifier.semantics { heading() })
            if (unit.description.isNotBlank()) Text(unit.description, style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimary)
        }
        OutlinedButton(onClick = onTips, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = scheme.onPrimary)) {
            Icon(painterResource(R.drawable.ic_book), null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text("Tips")
        }
    }
}

@Composable
private fun LessonNode(lesson: Lesson, status: LessonStatus, isNext: Boolean, offsetDp: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    val face = when (status) {
        LessonStatus.COMPLETED -> app.xp
        LessonStatus.AVAILABLE -> scheme.primary
        LessonStatus.LOCKED -> app.locked
    }
    val lip = lerp(face, Color.Black, 0.25f)
    val label = when (status) {
        LessonStatus.COMPLETED -> "${lesson.title}, completed"
        LessonStatus.AVAILABLE -> "${lesson.title}, " + if (isNext) "next lesson" else "available"
        LessonStatus.LOCKED -> "${lesson.title}, locked"
    }
    Column(
        Modifier.fillMaxWidth().offset(x = offsetDp.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (isNext) {
            Text(
                "START", style = MaterialTheme.typography.labelLarge, color = scheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).border(2.dp, app.outlineStrong, RoundedCornerShape(10.dp))
                    .background(scheme.surface).padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(6.dp))
        }
        Box(
            Modifier.size(76.dp, 72.dp).clip(CircleShape).background(lip)
                .clickable(role = Role.Button, onClickLabel = "Open lesson", onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = label },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.size(76.dp, 66.dp).clip(CircleShape).background(face), contentAlignment = Alignment.Center) {
                Icon(
                    when (status) {
                        LessonStatus.COMPLETED -> Icons.Filled.Check
                        LessonStatus.AVAILABLE -> Icons.Filled.Star
                        LessonStatus.LOCKED -> Icons.Filled.Lock
                    },
                    contentDescription = null,
                    tint = if (status == LessonStatus.LOCKED) scheme.onSurfaceVariant else Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Text(lesson.title, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp).widthIn(max = 140.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun FinishCard(done: Boolean, course: Course) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🏆", style = MaterialTheme.typography.displayMedium)
        Text(
            if (done) "You finished the ${course.title} course!" else "Finish every lesson to complete the course",
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
        )
        if (done) Text("Keep your skills fresh in the Review tab.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
