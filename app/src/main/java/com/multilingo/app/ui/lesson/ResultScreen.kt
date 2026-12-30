package com.multilingo.app.ui.lesson

import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.multilingo.app.domain.Sparks
import com.multilingo.app.domain.Achievements
import com.multilingo.app.ui.Unlock
import com.multilingo.app.ui.UnlockStage
import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.Reveal
import com.multilingo.app.ui.components.RevealStage
import com.multilingo.app.ui.components.RevealState
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.rememberReveal
import com.multilingo.app.ui.components.stillMotion
import com.multilingo.app.ui.home.RateCard
import com.multilingo.app.ui.me.RankUpCard
import com.multilingo.app.ui.soft.SoftProgress
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.lerp
import com.multilingo.app.ui.components.MainAndActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.data.Course
import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.PathNews
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.SessionKind
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.ResultSummary
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.learn.Marker
import com.multilingo.app.ui.learn.newsNext
import com.multilingo.app.ui.learn.newsTitle
import com.multilingo.app.ui.me.achievementText
import com.multilingo.app.ui.me.AchievementBadge
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRing
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.UnitSegments
import com.multilingo.app.ui.soft.withText
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftLayer
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.channels.Channel
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import com.multilingo.app.ui.home.SparksCollect
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.components.Confetti
import com.multilingo.app.ui.components.countUp
import com.multilingo.app.ui.components.popIn
import com.multilingo.app.data.Lesson
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.components.GrowingFlame

/**
 * The pages after a session, one message each: the result, then only what just happened. A finished level is the big
 * moment and gets its own short sequence instead of the result: the level, its XP, its Sparks, then the whole course.
 * A boost and new achievements each get one unlock page; the goal reached and the next lesson share the last one ([RewardPage.FINISH]).
 */
enum class RewardPage { RESULT, UNIT, LEVEL, XP, SPARKS, COURSE, FIRE, STREAK, BOOST, ACHIEVEMENT, FINISH }

/**
 * [hasNext]: a next lesson follows. Its card goes on the last page; a Sparks or streak page cannot carry it, so then it gets the
 * last page of its own.
 */
fun rewardPages(s: ResultSummary, levels: List<LevelPack>, hasNext: Boolean = false): List<RewardPage> = buildList {
    when (if (s.partial) null else CourseMap.news(levels, s.before, s.after)) {
        is PathNews.LevelDone -> {
            add(RewardPage.LEVEL); add(RewardPage.XP)
            if (s.sparks > 0) add(RewardPage.SPARKS)
            add(RewardPage.COURSE)
        }
        is PathNews.UnitDone -> { add(RewardPage.RESULT); add(RewardPage.UNIT) }
        null -> add(RewardPage.RESULT)
    }
    // Every reward of Sparks gets the page where they fly into the balance; the level sequence already has it.
    if (s.sparks > 0 && RewardPage.SPARKS !in this) add(RewardPage.SPARKS)
    // The first whole lesson of the day: the streak gets its own moment, once a day. The fire first, then the days.
    if (s.streakExtended) { add(RewardPage.FIRE); add(RewardPage.STREAK) }
    if (s.boostsEarned.isNotEmpty()) add(RewardPage.BOOST)
    if (s.achievements.isNotEmpty()) add(RewardPage.ACHIEVEMENT)
    if (s.goalJustReached || hasNext && last() in setOf(RewardPage.SPARKS, RewardPage.STREAK)) add(RewardPage.FINISH)
}

/**
 * Shown once everything is saved. It only displays [summary]: no page awards, records or waits for anything, and Continue
 * works at once on every page. Back leaves straight away.
 */
@Composable
fun ResultScreen(vm: AppViewModel, summary: ResultSummary, onContinue: () -> Unit, onNextPart: () -> Unit) = SoftLayer(vm.profile.settings) {
    val c = LocalSoft.current
    val levels = vm.active?.levels.orEmpty()
    val nextLesson = remember(summary) { summary.lessonId?.takeIf { !summary.partial && summary.testLevel == null }?.let(vm::nextInUnit) }
    val pages = remember(summary) { rewardPages(summary, levels, nextLesson != null) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    val page = pages[at.coerceIn(pages.indices)]
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    // The unlock on the open page: it darkens the surroundings while it opens, and the next lesson's card waits for it.
    val stage = remember { mutableStateOf<RevealState?>(null) }
    BackHandler { onContinue() }
    // After a part, the next one starts by itself unless the learner touches the screen, leaves, or uses TalkBack.
    val context = LocalContext.current
    var auto by rememberSaveable(summary) { mutableStateOf(summary.partial && vm.rating == null &&
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true) }
    var left by rememberSaveable(summary) { mutableIntStateOf(AUTO_SECONDS) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Each page celebrates once, the first time it opens (not again after turning the phone).
    var celebrated by rememberSaveable(summary) { mutableIntStateOf(0) }
    var burst by remember(summary) { mutableIntStateOf(-1) }
    LaunchedEffect(at) {
        if (celebrated and (1 shl at) != 0) return@LaunchedEffect
        celebrated = celebrated or (1 shl at)
        when (page) {
            RewardPage.LEVEL -> if (summary.levelTestPassed == true) vm.cue(Cue.LEVEL) // felt as the level gets its check mark
            RewardPage.FIRE -> { vm.cue(Cue.STREAK); haptics.play(Buzz.REWARD) }
            // Shown here, so Home only lets these Sparks fly to the balance instead of announcing them again.
            RewardPage.SPARKS -> haptics.play(Buzz.REWARD)
            RewardPage.FINISH -> if (summary.goalJustReached) haptics.play(Buzz.MILESTONE)
            // A whole lesson done, or a bonus run with answers right: a lesson part or a weak run stays quiet.
            RewardPage.RESULT -> if ((!summary.partial && summary.result.kind == SessionKind.LESSON && summary.levelTestPassed != false) ||
                (summary.bonusCorrect ?: 0) > 0 && summary.bonusRewarded) haptics.play(if (summary.result.accuracy >= 100) Buzz.MILESTONE else Buzz.REWARD)
            else -> {}
        }
        burst = at
        if (page == RewardPage.STREAK) { delay(STREAK_FILL_MS.toLong() + 150); haptics.play(if (summary.streak in Sparks.STREAKS) Buzz.MILESTONE else Buzz.REWARD) } // as today's day fills
    }
    // Taps anywhere on the Sparks page hurry the Sparks along; [landed] keeps them from flying twice after rotation.
    val taps = remember(summary) { Channel<Unit>(Channel.CONFLATED) }
    val landed = rememberSaveable(summary) { mutableStateOf(false) }
    val onSparks by rememberUpdatedState(page == RewardPage.SPARKS) // the tap that opens the page is not a skip
    // With TalkBack the fire stays at its peak until Continue, so it can be read.
    val fireAuto = remember { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled != true }
    // Once the Sparks have landed the sequence moves on by itself (not with TalkBack, which reads the page first).
    LaunchedEffect(at, landed.value) {
        if (page == RewardPage.SPARKS && landed.value && at < pages.lastIndex && fireAuto) { delay(SPARKS_ONWARD_MS); at++ }
    }
    if (auto && page == RewardPage.RESULT) LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { // paused while the app is away
            while (left > 0) { delay(1000); left-- }
            auto = false; onNextPart()
        }
    }

    Box(Modifier.fillMaxSize().drawBehind {
        val dim = stage.value?.pose?.dim ?: 0f
        drawRect(if (dim > 0f) lerp(c.ground, Color.Black, .55f * dim) else c.ground, Offset(0f, -size.height), Size(size.width, size.height * 3))
    }) {
    // Behind the pages, so it never covers the text or the buttons.
    if (burst == at) Confetti(confetti(summary, page), key = at)
    Column(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); auto = false; if (onSparks) taps.trySend(Unit) } }.safeDrawingPadding()) {
        MainAndActions(null, { m -> Centered(m) {
            AnimatedContent(page, transitionSpec = {
                if (reduce) EnterTransition.None togetherWith ExitTransition.None
                // The fire is already gone: the streak days slide up into the clean screen.
                else if (targetState == RewardPage.STREAK && initialState == RewardPage.FIRE)
                    (slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(320))) togetherWith fadeOut(tween(120))
                else fadeIn(tween(Motion.STANDARD)) togetherWith fadeOut(tween(Motion.QUICK))
            }) { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
                ) {
                    when (shown) {
                        RewardPage.RESULT -> ResultPage(summary, vm.active?.course, vm.totalXp)
                        RewardPage.UNIT, RewardPage.LEVEL -> ProgressPage(summary, levels)
                        RewardPage.BOOST -> UnlockPage(stage, remember(summary) { vm.boostersOf(summary) }, vm::cue)
                        RewardPage.ACHIEVEMENT -> UnlockPage(stage, remember(summary) { summary.achievements.sortedByDescending { Achievements.byId(it)?.tier }.map { Unlock.Badge(it) } })
                        RewardPage.FINISH -> FinishPage(vm, summary, nextLesson)
                        RewardPage.XP -> { Title(stringResource(R.string.reward_xp_title)); XpEarned(summary, vm.totalXp) }
                        RewardPage.SPARKS -> {} // drawn over the whole screen below, so the balance sits where Home has it
                        RewardPage.COURSE -> CoursePage(summary, levels)
                        RewardPage.FIRE -> FirePage(summary, fireAuto) { if (pages.getOrNull(at) == RewardPage.FIRE) at++ }
                        RewardPage.STREAK -> StreakPage(summary)
                    }
                    if (shown == (if (RewardPage.RESULT in pages) RewardPage.RESULT else pages.last())) RateCard(vm)
                    // The last page carries the next lesson, in the middle of the screen.
                    if (nextLesson != null && shown == pages.last() && shown != RewardPage.FINISH) {
                        val waits = shown == RewardPage.BOOST || shown == RewardPage.ACHIEVEMENT
                        Box(if (waits) Modifier.graphicsLayer { alpha = stage.value?.pose?.text ?: 0f } else Modifier) { NextCard(vm, nextLesson) }
                    }
                    if (shown == pages.last()) vm.rankUp?.let { (from, to) -> RankUpCard(from, to) }
                }
            }
        } }) {
        Centered {
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m), horizontalAlignment = Alignment.CenterHorizontally) {
                val next = page == RewardPage.RESULT && summary.partial
                val onward = nextLesson != null && at == pages.lastIndex
                if (next && auto) Muted(stringResource(R.string.part_auto, summary.part + 1, left), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                SoftButton(when {
                    next -> stringResource(R.string.part_continue, summary.part + 1)
                    onward -> stringResource(R.string.lesson_next, nextLesson!!.title)
                    else -> stringResource(R.string.action_continue)
                }, {
                    if (next) onNextPart() else if (at < pages.lastIndex) at++ else if (onward) vm.startLesson(nextLesson!!.id) {} else onContinue() }, Modifier.fillMaxWidth())
                if (next || onward) QuietButton(stringResource(R.string.part_later), onContinue, Modifier.fillMaxWidth())
                // The level sequence can be skipped to its last page, where the next step is.
                val last = pages.indexOf(RewardPage.COURSE)
                if (at < last) QuietButton(stringResource(R.string.reward_skip), { at = last }, Modifier.fillMaxWidth())
            }
        }
        }
    }
    if (page == RewardPage.SPARKS) SparksCollect(summary.sparks, vm.sparks, taps, landed)
    }
}

/** How many pieces of confetti a page throws: more for a perfect lesson and a passed level, none for a part or a weak result. */
internal fun confetti(s: ResultSummary, page: RewardPage): Int = when {
    page == RewardPage.LEVEL -> if (s.levelTestPassed == true) 140 else 0
    page == RewardPage.STREAK -> if (s.streak in Sparks.STREAKS || s.streak % 7 == 0) 120 else 45 // more for a week, a month, 100 days
    page == RewardPage.XP || page == RewardPage.SPARKS || page == RewardPage.COURSE -> 0
    page == RewardPage.BOOST || page == RewardPage.ACHIEVEMENT -> 0 // the unlock throws its own few sparks
    page == RewardPage.UNIT -> 60
    page == RewardPage.FINISH -> if (s.goalJustReached) 40 else 0
    page != RewardPage.RESULT || s.partial || s.levelTestPassed == false -> 0
    s.result.accuracy >= 100 -> 110
    s.result.accuracy >= 70 -> 50
    else -> 0
}

/** How long the landed Sparks stay before the next page. */
private const val SPARKS_ONWARD_MS = 900L

/** Seconds before the next part starts by itself. */
private const val AUTO_SECONDS = 5

/** True for a short moment after a page opens; never with reduced motion. */
@Composable
private fun greeting(): Boolean {
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { delay(2400); on = false }
    return on && !LocalReduceMotion.current
}

/** False on the first frame, then true: progress starts from where it was and glides to where it is now. */
@Composable
private fun arrived(): Boolean {
    var on by rememberSaveable { mutableStateOf(false) } // turning the phone does not start it again
    LaunchedEffect(Unit) { delay(250); on = true }
    return on || LocalReduceMotion.current
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = SoftType.title,
    color = LocalSoft.current.text, textAlign = TextAlign.Center)

@Composable
private fun ResultPage(s: ResultSummary, course: Course?, totalXp: Int) {
    val c = LocalSoft.current
    val r = s.result
    val good = r.accuracy >= 70
    Buddy(Modifier.size(120.dp), if (good) BuddyMood.HAPPY else BuddyMood.ENCOURAGING, if (good) BuddyAnim.CHEER else BuddyAnim.IDLE, greeting())
    Title(
        when {
            s.levelTestPassed == true && s.testLevel == null -> stringResource(R.string.lesson_test_passed)
            s.levelTestPassed == true -> stringResource(R.string.result_test_passed)
            s.levelTestPassed == false -> stringResource(R.string.result_test_failed)
            s.courseCompleted -> stringResource(R.string.result_course_complete)
            s.partial -> stringResource(R.string.part_complete, s.part, s.parts)
            s.bonusCorrect != null -> plural(R.plurals.result_bonus_title, s.bonusCorrect, s.bonusCorrect)
            r.kind == SessionKind.LESSON -> stringResource(R.string.result_lesson_complete)
            r.kind == SessionKind.MISTAKES -> stringResource(R.string.result_review_complete)
            else -> stringResource(R.string.result_practice_complete)
        },
    )
    (s.testLevel?.let { stringResource(R.string.home_level_test, it) } ?: s.title)?.let { Muted(it) }
    if (s.levelTestPassed == false) Text(stringResource(R.string.result_pass_mark, s.passMark ?: 0), style = SoftType.body, color = c.muted, textAlign = TextAlign.Center)
    if (!s.partial && (s.xp > 0 || r.kind == SessionKind.LESSON)) XpEarned(s, totalXp)
    if (!s.bonusRewarded) Muted(stringResource(R.string.bonus_no_rewards))
    // Perfect lessons in a row: dots for the run, and plain words when it starts again.
    s.perfect?.let { n ->
        val dots = if (s.perfectDone) 3 else n
        Column(Modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("●".repeat(dots) + "○".repeat(3 - dots), style = SoftType.heading, color = c.warm)
            Text(when {
                s.perfectDone -> stringResource(R.string.result_perfect_done)
                n == 0 -> stringResource(R.string.result_perfect_reset)
                else -> stringResource(R.string.result_perfect_count, n)
            }, style = SoftType.small, color = c.muted, textAlign = TextAlign.Center)
        }
    }
    SoftCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Figure(stringResource(R.string.result_percent_value, r.accuracy), stringResource(R.string.result_accuracy), c.done, Modifier.weight(1f))
        }
        if (s.parts > 1) PartSteps(s.parts, (0 until s.part).toSet(), if (s.partial) s.part else null, arriving = s.part - 1)
        if (s.partial) Muted(stringResource(R.string.part_xp_later))
    }
    // The mistakes are there when wanted, folded away otherwise.
    if (r.mistakes.isNotEmpty() && course != null) {
        var open by rememberSaveable { mutableStateOf(false) }
        QuietButton(if (open) stringResource(R.string.result_hide_mistakes) else plural(R.plurals.result_show_mistakes, r.mistakes.size, r.mistakes.size),
            { open = !open }, Modifier.fillMaxWidth())
        if (open) SoftCard(gap = Spacing.s) {
            SoftHeading(stringResource(R.string.result_mistakes))
            r.mistakes.forEach { m ->
                val refs = (m.answer as? UserAnswer.MatchResult)?.mismatchedRefs ?: m.exercise.items
                refs.forEach { ref ->
                    val (target, native) = when (val item = course.resolve(ref)) { is Word -> item.target to item.native; is Sentence -> item.target to item.native; else -> return@forEach }
                    Column(Modifier.fillMaxWidth()) {
                        Text(target, style = SoftType.strong, color = c.text)
                        Muted(native)
                        answerText(m.exercise, m.answer)?.let { Muted(stringResource(R.string.result_you_answered, it)) }
                    }
                }
            }
        }
        s.practised?.let { p -> Text(plural(R.plurals.result_practised, p.second, p.second, p.first, r.accuracy), style = SoftType.strong, color = c.accent, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun Figure(value: String, label: String, color: Color, modifier: Modifier, spoken: String = value) {
    val a11y = stringResource(R.string.a11y_stat, label, spoken)
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = a11y }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = SoftType.title, color = color)
        Text(label, style = SoftType.label, color = LocalSoft.current.muted, textAlign = TextAlign.Center)
    }
}

/** The biggest of [all] gets the reveal; the rest follow below it, so one page (and one tap) covers them. [stage]: see [ResultScreen]. */
@Composable
private fun UnlockPage(stage: MutableState<RevealState?>, all: List<Unlock>, onCue: (Cue) -> Unit = {}) {
    val first = all.firstOrNull() ?: return
    val state = rememberReveal(first.reveal, first)
    DisposableEffect(state) { stage.value = state; onDispose { if (stage.value === state) stage.value = null } }
    UnlockStage(first, state, onCue)
    if (all.size > 1 && (state.open || stillMotion())) SoftCard(Modifier.popIn()) {
        all.drop(1).forEach { u ->
            SoftRow(Modifier.semantics(mergeDescendants = true) {}) {
                if (u is Unlock.Badge) AchievementBadge(u.id, earned = true, reveal = true)
                Text(when (u) { is Unlock.Badge -> achievementText(u.id).first; is Unlock.Booster -> stringResource(R.string.offer_title, u.mult, u.minutes); else -> "" },
                    Modifier.weight(1f), style = SoftType.strong, color = LocalSoft.current.text)
                (u as? Unlock.Badge)?.let { b -> Achievements.byId(b.id) }?.let { SoftTag(stringResource(R.string.result_sparks, Sparks.achievement(it.tier)), Tone.GUIDE) }
            }
        }
    }
}

/**
 * A level passed, as two connected cards: the finished level fills up and gets its check mark, the line runs down to the next level,
 * and its lock opens. The next level says what it is about; starting it stays the learner's choice.
 */
@Composable
private fun LevelPage(s: ResultSummary, news: PathNews.LevelDone) {
    val c = LocalSoft.current
    val still = stillMotion()
    val haptics = rememberHaptics()
    var step by rememberSaveable { mutableIntStateOf(0) } // 1 fills up, 2 its check mark, 3 the next level opens
    LaunchedEffect(Unit) {
        while (step < 3) {
            if (!still) delay(when (step) { 0 -> 250L; 1 -> Motion.REWARD + 100L; else -> 350L })
            step++
            if (step == 2) haptics.play(Buzz.LEVEL)
        }
    }
    val level = news.level
    val lessons = level.units.sumOf { it.lessons.size }
    Buddy(Modifier.size(96.dp), anim = BuddyAnim.DANCE, playing = greeting()) // a whole level: the one place Kami dances
    Title(newsTitle(news))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val share = if (step >= 1) 1f else lessons / (lessons + 1f) // the test was the last step
        SoftCard(border = if (step >= 2) c.done else null) {
            SoftRow {
                (if (step >= 2) StepStatus.DONE else StepStatus.CURRENT).Marker(level.ordinal, share, 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.reward_level, level.ordinal, level.title), style = SoftType.heading, color = c.text)
                    Text(if (step >= 2) stringResource(R.string.path_completed) else stringResource(R.string.path_now), style = SoftType.label, color = if (step >= 2) c.done else c.accent)
                }
            }
            SoftProgress(share, color = c.done)
            if (s.testLevel != null) Muted(stringResource(R.string.reward_test_score, s.result.accuracy))
        }
        val next = news.opened
        if (next == null) Text(newsNext(news), Modifier.padding(top = Spacing.l), style = SoftType.strong, color = c.accent, textAlign = TextAlign.Center)
        else {
            val line = animateFloatAsState(if (step >= 3) 1f else 0f, if (still) snap() else tween(Motion.EMPHASIS), label = "line")
            Box(Modifier.size(4.dp, 28.dp).drawBehind { drawRect(c.line); drawRect(c.done, size = Size(size.width, size.height * line.value)) })
            val lock = rememberReveal(Reveal.LEVEL, next.id, go = step >= 3)
            SoftCard(border = if (lock.open) c.accent else null) {
                SoftRow(gap = Spacing.s) {
                    RevealStage(lock, c.accent, size = 48.dp.withText()) { open -> (if (open) StepStatus.OPEN else StepStatus.LOCKED).Marker(next.ordinal, 0f, 48.dp) }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.reward_level, next.ordinal, next.title), style = SoftType.heading, color = if (lock.open) c.text else c.muted)
                        Text(stringResource(if (lock.open) R.string.path_open else R.string.path_next), style = SoftType.label, color = if (lock.open) c.accent else c.muted)
                        // What it is about, from the course; a goal nobody has reviewed yet is not shown.
                        (next.outcomes.firstOrNull { it.review.approved }?.text ?: next.description)?.let { Muted(it) }
                    }
                }
            }
        }
    }
}

/** A unit just finished: it fills up, then says what comes next. Nothing else. A finished level: [LevelPage]. */
@Composable
private fun ProgressPage(s: ResultSummary, levels: List<LevelPack>) {
    val c = LocalSoft.current
    val news = remember(s) { CourseMap.news(levels, s.before, s.after) } ?: return
    if (news is PathNews.LevelDone) return LevelPage(s, news)
    val level = (news as PathNews.UnitDone).level
    val shown = arrived()
    val st = if (shown) s.after else s.before
    fun done(i: Int) = level.units[i].lessons.count { it.id in st.completedLessons }
    Buddy(Modifier.size(120.dp), anim = BuddyAnim.CHEER, playing = greeting())
    Title(newsTitle(news))
    Text(stringResource(R.string.reward_level, level.ordinal, level.title), style = SoftType.strong, color = c.muted, textAlign = TextAlign.Center)
    val share = level.units.indices.map { i -> done(i).toFloat() / level.units[i].lessons.size.coerceAtLeast(1) }
    val percent = (share.zip(level.units) { f, u -> f * u.lessons.size }.sum() * 100 / level.units.sumOf { it.lessons.size }.coerceAtLeast(1)).toInt()
    UnitSegments(share, level.units.map { it.lessons.size }, plural(R.plurals.a11y_progress_percent, percent, percent))
    Text(newsNext(news), style = SoftType.strong, color = c.accent, textAlign = TextAlign.Center)
}

/** One big number: what the session earned, counting up, and where that leaves the total. A repeat earns nothing, and says so. */
@Composable
private fun XpEarned(s: ResultSummary, totalXp: Int) {
    val c = LocalSoft.current
    // Back from mistake practice: nothing was earned, so nothing counts up again.
    val shown = arrived() || s.practised != null
    val xp by countUp(s.xp, go = shown)
    // Read once, with the final number: the count-up would otherwise be read from +0.
    val spoken = (if (s.xp > 0) stringResource(R.string.result_xp_big, s.xp) + "." else stringResource(R.string.result_xp_already)) + " " +
        stringResource(R.string.result_xp_total, totalXp)
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
        if (s.xp > 0) Text(stringResource(R.string.result_xp_big, xp), style = SoftType.learn, color = c.warm)
        else Text(stringResource(R.string.result_xp_already), style = SoftType.strong, color = c.muted, textAlign = TextAlign.Center)
        if (s.mult > 1) SoftTag(stringResource(R.string.result_boosted, s.mult, s.xp / s.mult), Tone.WARM)
        Muted(stringResource(R.string.result_xp_total, totalXp))
    }
}

/** Level sequence, last page: how much of the whole course is done, level by level, and what opens next. */
@Composable
private fun CoursePage(s: ResultSummary, levels: List<LevelPack>) {
    val c = LocalSoft.current
    val news = remember(s) { CourseMap.news(levels, s.before, s.after) } ?: return
    val st = if (arrived()) s.after else s.before
    val sizes = levels.map { l -> l.units.sumOf { it.lessons.size } }
    val share = levels.mapIndexed { i, l -> l.units.sumOf { u -> u.lessons.count { it.id in st.completedLessons } }.toFloat() / sizes[i].coerceAtLeast(1) }
    val percent = (share.zip(sizes) { f, n -> f * n }.sum() * 100 / sizes.sum().coerceAtLeast(1)).toInt()
    Buddy(Modifier.size(96.dp), anim = BuddyAnim.WAVE, playing = greeting())
    Title(stringResource(R.string.reward_course_title))
    Text(stringResource(R.string.reward_course_percent, percent), style = SoftType.heading, color = c.done, textAlign = TextAlign.Center)
    UnitSegments(share, sizes, plural(R.plurals.a11y_progress_percent, percent, percent))
    Text(newsNext(news), style = SoftType.strong, color = c.accent, textAlign = TextAlign.Center)
}

/**
 * The last page: today's goal if this session reached it, and the next lesson, each a card that pops in. Kami waves above them.
 */
@Composable
private fun FinishPage(vm: AppViewModel, s: ResultSummary, next: Lesson?) {
    val c = LocalSoft.current
    Buddy(Modifier.size(if (next != null && !s.goalJustReached) 96.dp else 120.dp), anim = BuddyAnim.WAVE, playing = greeting())
    if (s.goalJustReached) Title(stringResource(R.string.goal_done_title))
    if (s.goalJustReached) SoftCard(Modifier.popIn()) {
        SoftRow(gap = Spacing.l) {
            SoftRing(if (arrived()) 1f else 0.8f, size = 56.dp.withText(), stroke = 6.dp, color = c.done) {
                Text(stringResource(R.string.result_percent_value, 100), style = SoftType.label, color = c.done)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(stringResource(R.string.goal_done_title), style = SoftType.strong, color = c.text)
                Muted(stringResource(R.string.goal_min_today, s.minutesToday))
                // The reward for the goal: a 3× boost for 2 hours (saved for later if another one runs) and Sparks.
                if ("goal|" in s.boostsEarned.joinToString()) Text(stringResource(if (s.boostWaits) R.string.result_goal_boost_saved else R.string.result_goal_boost),
                    style = SoftType.small, color = c.warm)
                if (s.goalSparks > 0) Text(stringResource(R.string.result_sparks, s.goalSparks), style = SoftType.small, color = c.accent)
            }
        }
    }
    if (next != null) NextCard(vm, next)
}

/** The next lesson as one card: where it is in its unit, its title, its number. The button under the page starts it. */
@Composable
private fun NextCard(vm: AppViewModel, next: Lesson) {
    val c = LocalSoft.current
    val unit = remember(next.id) { vm.active?.levels?.flatMap { it.units }?.firstOrNull { u -> u.lessons.any { it.id == next.id } } }
    val number = (unit?.lessons?.indexOfFirst { it.id == next.id } ?: -1) + 1
    SoftCard(Modifier.popIn().semantics(mergeDescendants = true) {}, border = c.accent.copy(alpha = .45f)) {
        Text(stringResource(R.string.path_next), style = SoftType.label, color = c.accent)
        SoftRow(gap = Spacing.m) {
            StepStatus.OPEN.Marker(number.coerceAtLeast(1), 0f, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(next.title ?: "", Modifier.semantics { heading() }, style = SoftType.heading, color = c.text)
                if (unit != null) Muted(stringResource(R.string.lesson_where, unit.title, number, unit.lessons.size))
            }
        }
    }
}

/** Fire colours of the streak celebration, base to tip. Decoration only, the same in every theme. */
private val FIRE = listOf(Color(0xFFE8590C), Color(0xFFFF8A1F), Color(0xFFFFB347), Color(0xFFFFD45C))

/** The fire's three stages: it grows into a large flame, holds at its peak, then shrinks and fades before the streak days. */
private const val FIRE_GROW_MS = 1100
private const val FIRE_PEAK_MS = 1000
private const val FIRE_FADE_MS = 800

/**
 * The first moment of the day's streak: a flame grows from nothing to a large living fire with its glow and embers, holds at its peak
 * (a light pulse there), then shrinks and fades until the screen is clean, and [onDone] brings in the days. A tap skips to the fade.
 * With TalkBack ([auto] false) it stays at its peak until Continue. Reduced motion: the flame stands still, then the days follow.
 * Everything is drawn without a clipped layer around the glow, so the fire has no edges.
 */
@Composable
private fun FirePage(s: ResultSummary, auto: Boolean, onDone: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val haptics = rememberHaptics()
    val time = if (reduce) 0f else rememberInfiniteTransition(label = "embers")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "t").value
    val flicker = if (reduce) .5f else rememberInfiniteTransition(label = "flame")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "flicker").value
    val flame = remember { Animatable(if (reduce) 1f else 0f) } // 0 nothing, 1 the full flame
    val peak = remember { Animatable(0f) } // the swell at the top, 0 → 1 → 0
    var skip by remember { mutableStateOf(false) }
    // Animations, not delays: they pause with the screen when the app goes away.
    LaunchedEffect(skip) {
        if (skip) { if (!reduce) flame.animateTo(0f, tween(320)); onDone(); return@LaunchedEffect }
        if (!reduce) flame.animateTo(1f, tween(FIRE_GROW_MS, easing = FastOutSlowInEasing))
        haptics.play(Buzz.REWARD)
        if (reduce) delay(FIRE_PEAK_MS.toLong()) else { // reduced motion: no swell, the still flame simply stays a moment
            peak.animateTo(1f, tween(FIRE_PEAK_MS / 2, easing = FastOutSlowInEasing))
            peak.animateTo(0f, tween(FIRE_PEAK_MS / 2, easing = FastOutSlowInEasing))
        }
        if (!auto) return@LaunchedEffect
        if (!reduce) flame.animateTo(0f, tween(FIRE_FADE_MS, easing = FastOutSlowInEasing))
        onDone()
    }
    val k = flame.value.coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(380.dp).clickable(interactionSource = null, indication = null) { skip = true }, contentAlignment = Alignment.Center) {
        // Glow and embers on the open screen: nothing clips them.
        Canvas(Modifier.fillMaxSize()) {
            val base = Offset(size.width / 2, size.height * .8f)
            val heart = Offset(size.width / 2, size.height * .58f)
            val r = size.minDimension * (.25f + .30f * k + .08f * peak.value)
            val pulse = .85f + .15f * sin(time * 2 * PI.toFloat())
            drawCircle(Brush.radialGradient(listOf(FIRE[1].copy(alpha = (.42f + .2f * peak.value) * pulse * k), FIRE[0].copy(alpha = .10f * k), Color.Transparent), heart, r), r, heart)
            if (!reduce) for (i in 0 until 22) {
                val q = (time + i / 22f) % 1f
                val sway = sin((q * 6 + i) * 1.3f) * 18.dp.toPx() + (i - 10) * 6.dp.toPx() * k
                val at = base + Offset(sway, -q * size.height * .85f * k)
                val a = (if (q < .15f) q / .15f else 1f) * (1 - q) * k
                drawCircle(FIRE[i % FIRE.size].copy(alpha = .85f * a), (3f + (i % 3) * 1.2f) * density * (1 - q * .5f), at)
            }
        }
        // The flame: a vector shape (transparent around it), painted with fire colours, rooted at its base as it grows and sways.
        Icon(painterResource(R.drawable.ic_flame), null, Modifier.size(240.dp).graphicsLayer {
            transformOrigin = TransformOrigin(.5f, .92f)
            val grow = k * (1f + .12f * peak.value)
            scaleX = grow * (1.02f - .04f * flicker)
            scaleY = grow * (.96f + .08f * flicker)
            rotationZ = (flicker - .5f) * 5f
            alpha = k
            compositingStrategy = CompositingStrategy.Offscreen
        }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(FIRE.reversed()), blendMode = BlendMode.SrcAtop) }, tint = Color.White)
    }
    Column(Modifier.graphicsLayer { alpha = (k * 2).coerceAtMost(1f) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Title(stringResource(if (s.streak <= 1) R.string.fire_title_first else R.string.fire_title))
        Muted(stringResource(R.string.fire_skip))
    }
}

/** How long today's day takes to fill on the streak page. */
private const val STREAK_FILL_MS = 650

/**
 * The first whole lesson of the day: the streak number large, yesterday's count turning into today's, and today joining the last
 * days of the run with a small glow. Shown once a day; more lessons that day do not show it again.
 */
@Composable
private fun StreakPage(s: ResultSummary) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val shown = arrived()
    GrowingFlame(FIRE[1], Modifier.size(104.dp), fill = Brush.verticalGradient(FIRE.reversed())) // the fire's own colours, right after the fire
    val days by countUp(s.streak, from = (s.streak - 1).coerceAtLeast(0), go = shown, ms = 500, delayMs = 350)
    val spoken = stringResource(R.string.streak_a11y, s.streak)
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(days.toString(), style = SoftType.learn.copy(fontSize = 64.sp, lineHeight = 70.sp), color = c.warm)
        Text(stringResource(R.string.streak_days_word), style = SoftType.strong, color = c.muted)
    }
    Text(stringResource(R.string.streak_title), Modifier.semantics { heading() }, style = SoftType.title, color = c.text, textAlign = TextAlign.Center)
    WeekRun(s.streak, shown)
    if (s.freezesUsed > 0) Muted(plural(R.plurals.result_freezes_used, s.freezesUsed, s.freezesUsed))
    Muted(stringResource(if (s.freezeEarned) R.string.result_freeze_earned else R.string.result_come_back))
}

/** The last seven days, today last: the days of the run filled, today filling with a pop once the page is open. Decoration for TalkBack. */
@Composable
private fun WeekRun(streak: Int, shown: Boolean) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val today = remember { java.time.LocalDate.now() }
    val fill by animateFloatAsState(if (shown) 1f else 0f, if (reduce) snap() else tween(STREAK_FILL_MS, delayMillis = 350, easing = FastOutSlowInEasing))
    val pop by animateFloatAsState(if (fill >= 1f) 1f else 0f, if (reduce) snap() else spring(dampingRatio = .4f, stiffness = 500f))
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        for (i in 6 downTo 0) {
            val d = today.minusDays(i.toLong())
            val inRun = i in 1 until streak
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()), style = SoftType.label,
                    color = if (i == 0) c.text else c.muted)
                Box(Modifier.size(30.dp).graphicsLayer { if (i == 0) { val k = 1f + .18f * pop * (1 - pop) * 4; scaleX = k; scaleY = k } }
                    .drawBehind {
                        val r = size.minDimension / 2
                        if (i == 0 && fill > 0f) drawCircle(Brush.radialGradient(listOf(FIRE[0].copy(alpha = .35f * fill), Color.Transparent), center, r * 1.9f), r * 1.9f)
                        drawCircle(c.inset, r)
                        if (inRun) drawCircle(FIRE[0].copy(alpha = .55f), r)
                        if (i == 0) drawCircle(FIRE[0], r * fill)
                    }, contentAlignment = Alignment.Center) {
                    if (i == 0 && fill >= 1f) Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = c.surface)
                }
            }
        }
    }
}
