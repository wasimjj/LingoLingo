package com.multilingo.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.Course
import com.multilingo.app.data.LessonStatus
import com.multilingo.app.data.lessonStatus
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.HomeTab
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.components.StatPill
import com.multilingo.app.ui.theme.LocalAppColors

@Composable
fun HomeScreen(vm: AppViewModel) {
    val course = vm.activeCourse ?: return
    val snackbar = remember { SnackbarHostState() }
    var showCourses by rememberSaveable { mutableStateOf(false) }
    var showStreak by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = vm.homeTab != HomeTab.LEARN) { vm.homeTab = HomeTab.LEARN }

    Scaffold(
        topBar = { HomeTopBar(vm, course, onCourse = { showCourses = true }, onStreak = { showStreak = true }) },
        bottomBar = {
            NavigationBar {
                HomeTab.entries.forEach { tab ->
                    val (label, painter) = tabInfo(tab)
                    NavigationBarItem(
                        selected = vm.homeTab == tab,
                        onClick = { vm.homeTab = tab },
                        icon = { Icon(painter, contentDescription = null, modifier = Modifier.size(24.dp)) },
                        label = { Text(label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (vm.loadWarnings.isNotEmpty()) {
                Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Some courses could not be loaded: ${vm.loadWarnings.joinToString()}",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp),
                    )
                }
            }
            when (vm.homeTab) {
                HomeTab.LEARN -> PathTab(vm, course, snackbar)
                HomeTab.REVIEW -> ReviewTab(vm, course)
                HomeTab.PROGRESS -> ProgressTab(vm)
                HomeTab.PROFILE -> SettingsTab(vm)
            }
        }
    }

    if (showCourses) CourseSwitcher(vm, onDismiss = { showCourses = false })
    if (showStreak) StreakDialog(vm, onDismiss = { showStreak = false })
}

@Composable
private fun tabInfo(tab: HomeTab): Pair<String, Painter> = when (tab) {
    HomeTab.LEARN -> "Learn" to rememberVectorPainter(Icons.Filled.Home)
    HomeTab.REVIEW -> "Review" to rememberVectorPainter(Icons.Filled.Refresh)
    HomeTab.PROGRESS -> "Progress" to painterResource(R.drawable.ic_chart)
    HomeTab.PROFILE -> "Profile" to rememberVectorPainter(Icons.Filled.Person)
}

@Composable
private fun HomeTopBar(vm: AppViewModel, course: Course, onCourse: () -> Unit, onStreak: () -> Unit) {
    val app = LocalAppColors.current
    Surface(tonalElevation = 2.dp) {
        Column {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onCourse) {
                    Text("${course.flag}  ${course.title}", style = MaterialTheme.typography.titleMedium)
                }
                Row {
                    val streak = vm.displayedStreak
                    StatPill(
                        R.drawable.ic_flame, "$streak",
                        tint = if (vm.practicedToday) app.streak else MaterialTheme.colorScheme.onSurfaceVariant,
                        description = "$streak day streak" + if (vm.practicedToday) ", practiced today" else ", not practiced today",
                        onClick = onStreak,
                    )
                    StatPill(
                        R.drawable.ic_bolt, "${vm.todayXp}/${vm.profile.settings.dailyGoalXp}",
                        tint = app.xp,
                        description = "${vm.todayXp} of ${vm.profile.settings.dailyGoalXp} XP today",
                        onClick = { vm.homeTab = HomeTab.PROGRESS },
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun CourseSwitcher(vm: AppViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a course") },
        text = {
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.courses.forEach { c ->
                    val cp = vm.courseProgress(c)
                    val done = c.lessons.count { cp.isCompleted(it.id) }
                    OptionCard(
                        state = if (c.id == vm.activeCourse?.id) OptionState.SELECTED else OptionState.IDLE,
                        onClick = { vm.selectCourse(c.id); onDismiss() },
                        modifier = Modifier.fillMaxWidth(),
                        role = Role.RadioButton,
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.flag, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.size(12.dp))
                            Column {
                                Text(c.title, style = MaterialTheme.typography.titleMedium)
                                Text("$done of ${c.lessons.size} lessons", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun StreakDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val s = vm.profile.streak
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_flame), null, tint = LocalAppColors.current.streak, modifier = Modifier.size(40.dp)) },
        title = { Text("${vm.displayedStreak} day streak", textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (vm.practicedToday) "You've practiced today. Come back tomorrow to keep it going."
                    else "Finish any lesson or practice today to extend your streak.",
                )
                Text("Longest streak: ${s.longest} days")
                Text("Streak freezes: ${s.freezes} of 2. You earn one every 7 days of streak, and each one covers a missed day.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
    )
}

/** Helper shared by tabs. */
fun Course.completedCount(vm: AppViewModel): Int {
    val cp = vm.courseProgress(this)
    return lessons.count { lessonStatus(this, cp, it.id) == LessonStatus.COMPLETED }
}
