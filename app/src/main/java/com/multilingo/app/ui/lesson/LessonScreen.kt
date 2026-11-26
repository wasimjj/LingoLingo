package com.multilingo.app.ui.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.multilingo.app.domain.GradeNote
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.LoadingState
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalHapticsEnabled

@Composable
fun LessonScreen(vm: AppViewModel, onQuit: () -> Unit) {
    val session = vm.session
    @Suppress("UNUSED_VARIABLE") val tick = vm.sessionTick // subscribe to session changes
    val exercise = session?.current
    if (session == null || exercise == null) {
        LoadingState(stringResource(R.string.loading_finishing))
        return
    }
    val turn = session.turn
    val grade = session.lastGrade
    var pending by remember(turn) { mutableStateOf<UserAnswer?>(null) }
    var confirmQuit by rememberSaveable { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val hapticsOn = LocalHapticsEnabled.current
    val app = LocalAppColors.current

    BackHandler { confirmQuit = true }

    LaunchedEffect(turn, grade) {
        if (grade != null && hapticsOn) {
            haptics.performHapticFeedback(if (grade.correct) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Centered {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { confirmQuit = true }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_quit_lesson)) }
                ProgressBar(session.progress, Modifier.weight(1f))
                if (session.combo >= 3) {
                    Text(stringResource(R.string.lesson_combo, session.combo), color = app.streak, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
                } else Spacer(Modifier.size(16.dp))
            }
        }
        Centered(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (session.isRetry) {
                    Text(stringResource(R.string.lesson_previous_mistake), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
                }
                Text(instructionText(exercise), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                ExerciseContent(
                    vm = vm,
                    exercise = exercise,
                    turn = turn,
                    grade = grade,
                    onAnswerChange = { pending = it },
                    onSubmitNow = { vm.submit(it) },
                )
            }
        }
        Centered {
            if (grade == null) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (exercise is Exercise.ListenTap || exercise is Exercise.Speak) {
                        TextButton(onClick = { vm.submit(UserAnswer.Skip) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(stringResource(if (exercise is Exercise.Speak) R.string.lesson_cant_speak else R.string.lesson_cant_listen))
                        }
                    }
                    if (exercise !is Exercise.MatchPairs && exercise !is Exercise.Speak) {
                        ChunkyButton(
                            stringResource(R.string.lesson_check),
                            onClick = { pending?.let { vm.submit(it) } },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = pending != null,
                            style = ButtonStyle.SUCCESS,
                        )
                    }
                }
            } else {
                FeedbackPanel(grade, exercise, onContinue = { vm.continueSession() })
            }
        }
    }

    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text(stringResource(R.string.lesson_quit_title)) },
            text = { Text(stringResource(R.string.lesson_quit_body)) },
            confirmButton = { TextButton(onClick = { confirmQuit = false; onQuit() }) { Text(stringResource(R.string.lesson_quit), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text(stringResource(R.string.lesson_keep_learning)) } },
        )
    }
}

private val PRAISE = listOf(R.string.feedback_nice, R.string.feedback_great, R.string.feedback_correct, R.string.feedback_excellent)

@Composable
private fun FeedbackPanel(grade: Grade, exercise: Exercise, onContinue: () -> Unit) {
    val app = LocalAppColors.current
    val skipped = grade.note == GradeNote.SKIPPED
    val bg = when {
        skipped -> MaterialTheme.colorScheme.surfaceVariant
        grade.correct -> app.successContainer
        else -> app.dangerContainer
    }
    val fg = when {
        skipped -> MaterialTheme.colorScheme.onSurfaceVariant
        grade.correct -> app.success
        else -> app.danger
    }
    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val title = when {
                skipped -> stringResource(R.string.feedback_skipped)
                exercise is Exercise.MatchPairs && grade.correct -> stringResource(R.string.feedback_pairs_perfect)
                exercise is Exercise.MatchPairs -> stringResource(R.string.feedback_pairs_done)
                grade.correct -> stringResource(PRAISE[grade.correctAnswer.length % PRAISE.size])
                else -> stringResource(R.string.feedback_not_quite)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, color = fg)
            if (!grade.correct && grade.correctAnswer.isNotBlank()) {
                Text(stringResource(R.string.feedback_correct_answer), style = MaterialTheme.typography.titleSmall, color = fg)
                Text(grade.correctAnswer, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            if (!skipped) gradeNoteText(grade)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
            ChunkyButton(
                stringResource(R.string.action_continue), onContinue, Modifier.fillMaxWidth().padding(top = 6.dp),
                style = if (grade.correct) ButtonStyle.SUCCESS else ButtonStyle.DANGER,
            )
        }
    }
}
