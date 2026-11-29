package com.multilingo.app.ui.lesson

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.ui.Activity
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.learn.Marker
import com.multilingo.app.ui.learn.word
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.LoadingState
import com.multilingo.app.ui.components.ProgressBar
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalHapticsEnabled

/** [session] may already have ended in the view model: it stays on screen, as it was, until the next page has taken its place. */
@Composable
fun LessonScreen(vm: AppViewModel, session: LessonSession, onQuit: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val tick = vm.sessionTick // subscribe to session changes
    val last = remember(session) { arrayOfNulls<Any>(1) }
    val now = session.current?.let { Shown(it, session.turn, session.lastGrade, session.isRetry) } ?: last[0] as? Shown
    if (now == null) return LoadingState(stringResource(R.string.loading_finishing))
    last[0] = now
    val (exercise, turn, grade, isRetry) = now
    val practice = session.kind == SessionKind.MISTAKES && vm.lastResult != null
    var begun by rememberSaveable(session.lessonId, (vm.activity as? Activity.Lesson)?.part?.index) { mutableStateOf(false) }
    if (session.kind == SessionKind.LESSON && turn == 0 && !begun) return Intro(vm, session, onStart = { begun = true }, onQuit = onQuit)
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
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = Spacing.l, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { confirmQuit = true }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_quit_lesson)) }
                ProgressBar(session.progress, Modifier.weight(1f))
            }
        }
        // Below the bar, not next to it: the combo used to take width from the bar, so the filled part jumped back and forth.
        Centered {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.l), verticalAlignment = Alignment.CenterVertically) {
                val act = vm.activity as? Activity.Lesson
                val part = if (act != null && act.parts > 1) stringResource(R.string.part_of, act.part.index + 1, act.parts) + " · " else ""
                Text(part + plural(R.plurals.lesson_steps_left, session.stepsLeft, session.stepsLeft), Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                if (session.combo >= 3) Text(stringResource(R.string.lesson_combo, session.combo), color = app.streak, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        Centered(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (practice) Text(stringResource(R.string.practice_session), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                if (isRetry) {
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
            title = { Text(stringResource(if (practice) R.string.practice_quit_title else R.string.lesson_quit_title)) },
            text = { Text(stringResource(if (practice) R.string.practice_quit_body else R.string.lesson_quit_body)) },
            confirmButton = { TextButton(onClick = { confirmQuit = false; onQuit() }) { Text(stringResource(if (practice) R.string.practice_quit else R.string.lesson_quit), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text(stringResource(R.string.lesson_keep_learning)) } },
        )
    }
}

private data class Shown(val exercise: Exercise, val turn: Int, val grade: Grade?, val isRetry: Boolean)

/** Before the first question: what this lesson is about and how long it is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Intro(vm: AppViewModel, session: LessonSession, onStart: () -> Unit, onQuit: () -> Unit) {
    val course = vm.active?.course ?: return
    val lesson = session.lessonId?.let(course::lesson) ?: return onStart()
    val act = vm.activity as? Activity.Lesson
    val (words, sentences) = (act?.part?.items(lesson.id) ?: session.items).partition { it.kind == ItemKind.WORD }
    BackHandler(onBack = onQuit)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp)) { IconButton(onClick = onQuit) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_quit_lesson)) } }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                Text(lesson.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                if (act != null && act.parts > 1) SoftCard(gap = Spacing.s) {
                    PartSteps(act.parts, vm.progress.openParts[lesson.id to act.parts].orEmpty(), act.part.index)
                    Muted(stringResource(R.string.part_xp_later))
                }
                SoftCard {
                    SoftHeading(stringResource(if (LessonParts.teaches(lesson.kind)) R.string.lesson_intro_learn else R.string.lesson_intro_repeat))
                    Muted(listOfNotNull(
                        words.size.takeIf { it > 0 }?.let { plural(R.plurals.lesson_words, it, it) },
                        sentences.size.takeIf { it > 0 }?.let { plural(R.plurals.lesson_sentences, it, it) },
                        plural(R.plurals.lesson_steps, session.size, session.size),
                    ).joinToString(" · "))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                        words.forEach { ref -> (course.resolve(ref) as? Word)?.let { SoftTag(it.target, Tone.ACCENT) } }
                    }
                    sentences.forEach { ref -> (course.resolve(ref) as? Sentence)?.let { Text(it.target, style = SoftType.body, color = LocalSoft.current.text) } }
                }
            }
        }
        Centered { SoftButton(stringResource(R.string.lesson_begin), onStart, Modifier.fillMaxWidth().padding(Spacing.l)) }
    }
}

/** The parts of a lesson in order: done, now and later, each with its word. */
@Composable
internal fun PartSteps(parts: Int, done: Set<Int>, now: Int?) {
    val c = LocalSoft.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        repeat(parts) { i ->
            val st = when { i in done -> StepStatus.DONE; i == now -> StepStatus.CURRENT; else -> StepStatus.NEXT }
            SoftRow(Modifier.semantics(mergeDescendants = true) {}, Spacing.s) {
                (if (st == StepStatus.NEXT) StepStatus.LOCKED else st).Marker(i + 1, 0f, 28.dp)
                Text(stringResource(R.string.part_number, i + 1), Modifier.weight(1f), style = SoftType.strong, color = if (st == StepStatus.NEXT) c.muted else c.text)
                Text(st.word(), style = SoftType.label, color = when (st) { StepStatus.DONE -> c.done; StepStatus.CURRENT -> c.accent; else -> c.muted })
            }
        }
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
