package com.multilingo.app.ui.lesson

import androidx.compose.runtime.mutableIntStateOf
import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.InFront
import com.multilingo.app.ui.components.arrives
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.MainAndActions
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.Dp
import com.multilingo.app.ui.soft.UnitSegments
import kotlinx.coroutines.delay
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.domain.Exercise
import com.multilingo.app.data.Course
import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.Lesson
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.domain.LessonParts
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.i18n.plural
import com.multilingo.app.data.LessonKind
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.home.openingMotion
import com.multilingo.app.ui.soft.GuideNote
import com.multilingo.app.ui.soft.MoreBelow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import com.multilingo.app.ui.home.BoostTint
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.ui.Activity
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.learn.Marker
import com.multilingo.app.ui.learn.word
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ExerciseSwap
import com.multilingo.app.ui.components.PanelReveal
import com.multilingo.app.ui.components.popIn
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.components.LoadingState
import com.multilingo.app.ui.theme.LocalAppColors

/** [session] may already have ended in the view model: it stays on screen, as it was, until the next page has taken its place. */
@Composable
fun LessonScreen(vm: AppViewModel, session: LessonSession, onQuit: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val tick = vm.sessionTick // subscribe to session changes
    val last = remember(session) { arrayOfNulls<Any>(1) }
    val now = session.current?.let { Shown(it, session.turn, session.lastGrade, session.isRetry) } ?: last[0] as? Shown
    last[0] = now
    var begun by rememberSaveable(session.lessonId, (vm.activity as? Activity.Lesson)?.part?.index) { mutableStateOf(false) }
    // One of three pages, each a composable of its own.
    when {
        now == null -> LoadingState(stringResource(R.string.loading_finishing))
        session.kind == SessionKind.LESSON && now.turn == 0 && !begun -> Intro(vm, session, onStart = { begun = true }, onQuit = onQuit)
        else -> Question(vm, session, now, onQuit)
    }
}

@Composable
private fun Question(vm: AppViewModel, session: LessonSession, now: Shown, onQuit: () -> Unit) {
    val turn = now.turn
    val practice = session.kind == SessionKind.MISTAKES && vm.lastResult != null
    var pending by remember(turn) { mutableStateOf<UserAnswer?>(null) }
    var confirmQuit by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmQuit = true }
    // Felt once per answer, as its sound plays; not again after turning the phone. A skipped one is no mistake.
    val haptics = rememberHaptics()
    var felt by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(turn, now.grade) {
        val g = now.grade ?: return@LaunchedEffect
        if (felt != turn) { felt = turn; if (g.note != GradeNote.SKIPPED) haptics.play(if (g.correct) Buzz.RIGHT else Buzz.WRONG) }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Centered {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = Spacing.l, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { confirmQuit = true }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_quit_lesson)) }
                val act = vm.activity as? Activity.Lesson
                Box(Modifier.weight(1f)) {
                    BoostTint(vm, Modifier.fillMaxWidth()) {
                        if (act != null && act.parts > 1) {
                            PartSegments(act.parts, vm.progress.openParts[act.lessonId to act.parts].orEmpty() - act.part.index, act.part.index, session.progress,
                                stringResource(R.string.part_of, act.part.index + 1, act.parts), Modifier.fillMaxWidth())
                        } else SoftProgress(session.progress)
                    }
                }
            }
        }
        // A bonus run is timed; the run ends with the answers given when the time is up.
        if (vm.activity is Activity.Bonus) Centered { Box(Modifier.padding(horizontal = Spacing.l)) { com.multilingo.app.ui.home.BonusTimer(vm) { vm.endBonus() } } }
        val scroll = rememberScrollState()
        val question = @Composable { m: Modifier ->
            Centered(m) {
                LaunchedEffect(turn) { scroll.scrollTo(0) } // every question starts at its top
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.l, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (practice) Text(stringResource(R.string.practice_session), color = LocalSoft.current.accent, style = SoftType.label)
                    ExerciseSwap(now, key = { it.turn }) { s, live ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            // The combo stands here, not next to the bar: there it took width, so the filled part jumped back and forth.
                            SoftRow {
                                SoftHeading(instructionText(s.exercise), Modifier.weight(1f))
                                if (live && session.combo >= 3) Text(stringResource(R.string.lesson_combo, session.combo), color = LocalSoft.current.warm, style = SoftType.label,
                                    modifier = Modifier.popIn(session.combo).semantics { liveRegion = LiveRegionMode.Polite })
                            }
                            ExerciseContent(
                                vm = vm,
                                exercise = s.exercise,
                                turn = s.turn,
                                grade = s.grade,
                                onAnswerChange = { if (live) pending = it },
                                onSubmitNow = { if (live) vm.submit(it) },
                            )
                            if (s.isRetry) GuideNote(stringResource(R.string.lesson_retry_hint)) { Buddy(Modifier.size(44.dp), BuddyMood.CURIOUS, BuddyAnim.THINK, openingMotion()) }
                        }
                    }
                }
            }
        }
        val actions = @Composable {
          PanelReveal(now, key = { it.turn to (it.grade != null) }, rising = { it.grade != null }) { s, live ->
            val ex = s.exercise
            if (s.grade == null) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val check = @Composable { m: Modifier -> SoftButton(stringResource(R.string.lesson_check), { if (live) pending?.let { vm.submit(it) } }, m, enabled = live && pending != null) }
                    val skip = @Composable { m: Modifier -> QuietButton(stringResource(if (ex is Exercise.Speak) R.string.lesson_cant_speak else R.string.lesson_cant_listen),
                        { if (live) vm.submit(if (ex is Exercise.Speak) pending ?: UserAnswer.Skip else UserAnswer.Skip) }, m) }
                    when {
                        ex is Exercise.Speak -> skip(Modifier.fillMaxWidth())
                        ex is Exercise.MatchPairs -> {}
                        // Side by side: the row saved leaves room for the word tiles.
                        ex is Exercise.ListenTap && !largeText() -> SoftRow { skip(Modifier.weight(1f)); check(Modifier.weight(1f)) }
                        else -> { if (ex is Exercise.ListenTap) skip(Modifier.fillMaxWidth()); check(Modifier.fillMaxWidth()) }
                    }
                }
            } else {
                FeedbackPanel(vm, s.grade, ex, onContinue = { if (live) vm.continueSession() }, cheer = session.combo in CHEER_AT && s.grade.correct)
            }
          }
        }
        // A phone on its side: question on the left, buttons and feedback on the right, so neither is squeezed.
        MainAndActions(scroll, question) { Centered { actions() } }
    }

    if (confirmQuit) {
        InFront()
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
@Composable
private fun Intro(vm: AppViewModel, session: LessonSession, onStart: () -> Unit, onQuit: () -> Unit) {
    val course = vm.active?.course
    val lesson = session.lessonId?.let { course?.lesson(it) }
    if (course == null || lesson == null) LaunchedEffect(Unit) { onStart() } else IntroPage(vm, session, course, lesson, onStart, onQuit)
}

@Composable
private fun IntroPage(vm: AppViewModel, session: LessonSession, course: Course, lesson: Lesson, onStart: () -> Unit, onQuit: () -> Unit) {
    val act = vm.activity as? Activity.Lesson
    val (words, sentences) = (act?.part?.items(lesson.id) ?: session.items).partition { it.kind == ItemKind.WORD }
    BackHandler(onBack = onQuit)
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp)) { IconButton(onClick = onQuit) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.a11y_quit_lesson)) } }
        val scroll = rememberScrollState()
        MainAndActions(scroll, { m -> Centered(m) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.l, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                Column {
                    vm.active?.levels?.flatMap { it.units }?.firstOrNull { u -> u.lessons.any { it.id == lesson.id } }?.let { u ->
                        Muted(stringResource(R.string.lesson_where, u.title, u.lessons.indexOfFirst { it.id == lesson.id } + 1, u.lessons.size))
                    }
                    Text(lesson.title, Modifier.arrives("lesson-${lesson.id}").semantics { heading() }, style = SoftType.title, color = LocalSoft.current.text)
                }
                GuideNote(stringResource(if (LessonParts.teaches(lesson.kind)) R.string.lesson_before_learn else if (lesson.kind == LessonKind.CHECKPOINT) R.string.lesson_before_test else R.string.lesson_before_repeat),
                    title = stringResource(R.string.lesson_before)) { Buddy(Modifier.size(72.dp), BuddyMood.ENCOURAGING, BuddyAnim.IDLE, openingMotion()) }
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
                    ).joinToString(stringResource(R.string.dot_separator)))
                    words.forEach { ref -> (course.resolve(ref) as? Word)?.let { HearRow(vm, it.emoji, it.target, it.native) } }
                    sentences.forEach { ref -> (course.resolve(ref) as? Sentence)?.let { HearRow(vm, null, it.target, it.native) } }
                }
            }
        } }) { Centered { SoftButton(stringResource(R.string.lesson_begin), onStart, Modifier.fillMaxWidth().padding(Spacing.l)) } }
    }
}

/** One thing to learn: picture, text, meaning, its sound (a word slower, a sentence at normal speed). */
@Composable
private fun HearRow(vm: AppViewModel, emoji: String?, target: String, native: String) {
    val c = LocalSoft.current
    HorizontalDivider(color = c.line)
    SoftRow(Modifier.heightIn(min = 56.dp)) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) { if (emoji != null) Text(emoji, style = SoftType.title) else Narrator(vm, target) }
        Column(Modifier.weight(1f)) {
            WholeWords(target, SoftType.strong)
            Muted(native)
        }
        if (vm.canSay(target)) SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_hear, target), { vm.speak(target) })
    }
}

/**
 * The parts of a lesson as one bar: finished parts full, the current one marked, the rest empty, and a line saying where the
 * learner is. [arriving]: a part just finished, which fills in on screen (instantly with reduced motion).
 */
@Composable
internal fun PartSteps(parts: Int, done: Set<Int>, now: Int?, arriving: Int? = null) {
    var shown by remember { mutableStateOf(arriving == null) }
    if (!shown) LaunchedEffect(Unit) { delay(250); shown = true }
    val label = listOfNotNull(now?.let { stringResource(R.string.part_of, it + 1, parts) }, stringResource(R.string.part_of_done, done.size, parts)).joinToString(stringResource(R.string.dot_separator))
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        PartSegments(parts, if (shown) done else done - arriving!!, now, label = label)
        Text(label, style = SoftType.label, color = LocalSoft.current.muted)
    }
}

/** One segment per part; [nowProgress] fills the current one as its questions are answered. The current one always shows a sliver. */
@Composable
internal fun PartSegments(parts: Int, done: Set<Int>, now: Int?, nowProgress: Float = 0f, label: String, modifier: Modifier = Modifier, height: Dp = 12.dp) =
    UnitSegments(List(parts) { i -> when { i in done -> 1f; i == now -> nowProgress.coerceIn(.12f, .99f); else -> 0f } }, List(parts) { 1 }, label, modifier, height)

/** Right answers in a row that bring Kami in. */
private val CHEER_AT = setOf(5, 10)

private val PRAISE = listOf(R.string.feedback_nice, R.string.feedback_great, R.string.feedback_correct, R.string.feedback_excellent)

@Composable
private fun FeedbackPanel(vm: AppViewModel, grade: Grade, exercise: Exercise, onContinue: () -> Unit, cheer: Boolean = false) {
    val c = LocalSoft.current
    val skipped = grade.note == GradeNote.SKIPPED
    // Said in full on a later try: the first try is still the one scored, but this is not a failure.
    val later = vm.speakSaidOnTry.takeIf { exercise is Exercise.Speak && !grade.correct && it > 1 }
    // Every pair was matched in the end, with a slip on the way: done, so no failure colours; the note says what to practise.
    val pairsDone = exercise is Exercise.MatchPairs && !grade.correct
    val (bg, fg) = when {
        skipped -> c.inset to c.muted
        later != null || pairsDone -> c.warmSoft to c.onWarmSoft
        grade.correct -> c.doneSoft to c.onDoneSoft
        else -> LocalAppColors.current.dangerContainer to c.danger
    }
    Column(Modifier.fillMaxWidth().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Column(
            Modifier.fillMaxWidth().raised(color = bg).padding(Spacing.l).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            val title = when {
                skipped -> stringResource(R.string.feedback_skipped)
                later != null -> stringResource(R.string.feedback_said_on_try, later)
                exercise is Exercise.MatchPairs && grade.correct -> stringResource(R.string.feedback_pairs_perfect)
                exercise is Exercise.MatchPairs -> stringResource(R.string.feedback_pairs_done)
                grade.correct -> stringResource(PRAISE[grade.correctAnswer.length % PRAISE.size])
                else -> stringResource(R.string.feedback_not_quite)
            }
            SoftRow(gap = Spacing.s) {
                // A run of right answers: Kami joins in, small and only at 5 and 10, never on every answer.
                if (cheer) Buddy(Modifier.size(40.dp).popIn(), BuddyMood.HAPPY, BuddyAnim.CHEER, !LocalReduceMotion.current)
                if (!skipped) if (grade.correct || later != null || pairsDone) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp).popIn(), tint = fg) else Icon(Icons.Filled.Close, null, Modifier.size(22.dp), tint = fg)
                Text(title, Modifier.weight(1f), style = SoftType.heading, color = fg)
            }
            if (later != null) Text(stringResource(R.string.feedback_said_on_try_body), style = SoftType.body, color = fg)
            else if (!grade.correct && grade.correctAnswer.isNotBlank()) {
                Text(stringResource(R.string.feedback_correct_answer), style = SoftType.label, color = fg)
                SoftRow {
                    WholeWords(grade.correctAnswer, SoftType.body, Modifier.weight(1f))
                    // Only French can be heard; the answer may be a translation.
                    if (vm.voices.narrator(grade.correctAnswer) != null) SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.a11y_hear, grade.correctAnswer), { vm.speak(grade.correctAnswer) })
                }
            }
            if (!skipped) gradeNoteText(grade)?.let { Text(it, style = SoftType.small, color = c.text) }
        }
        SoftButton(stringResource(R.string.action_continue), onContinue, Modifier.fillMaxWidth())
    }
}
