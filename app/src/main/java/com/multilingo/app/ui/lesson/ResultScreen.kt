package com.multilingo.app.ui.lesson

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
import com.multilingo.app.ui.me.achievementTitle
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
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.components.Confetti
import com.multilingo.app.ui.components.GrowingFlame

/**
 * The pages after a session, one message each: the result, then only what just happened. A finished level is the big
 * moment and gets its own short sequence instead of the result: the level, its XP, its Sparks, then the whole course.
 */
enum class RewardPage { RESULT, UNIT, LEVEL, XP, SPARKS, COURSE, GOAL, MILESTONES }

fun rewardPages(s: ResultSummary, levels: List<LevelPack>): List<RewardPage> = buildList {
    when (if (s.partial) null else CourseMap.news(levels, s.before, s.after)) {
        is PathNews.LevelDone -> {
            add(RewardPage.LEVEL); add(RewardPage.XP)
            if (s.sparks > 0) add(RewardPage.SPARKS)
            add(RewardPage.COURSE)
        }
        is PathNews.UnitDone -> { add(RewardPage.RESULT); add(RewardPage.UNIT) }
        null -> add(RewardPage.RESULT)
    }
    if (s.goalJustReached) add(RewardPage.GOAL)
    if (s.streakExtended || s.achievements.isNotEmpty()) add(RewardPage.MILESTONES)
}

/**
 * Shown once everything is saved. It only displays [summary]: no page awards, records or waits for anything, and Continue
 * works at once on every page. Back leaves straight away.
 */
@Composable
fun ResultScreen(vm: AppViewModel, summary: ResultSummary, onContinue: () -> Unit, onPractise: () -> Unit, onNextPart: () -> Unit) = SoftLayer(vm.profile.settings) {
    val c = LocalSoft.current
    val levels = vm.active?.levels.orEmpty()
    val pages = remember(summary) { rewardPages(summary, levels) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    val offer = if (summary.practised == null) summary.result.questionsToPractise else 0
    val page = pages[at.coerceIn(pages.indices)]
    val reduce = LocalReduceMotion.current
    BackHandler { onContinue() }
    val nextLesson = remember(summary) { summary.lessonId?.takeIf { !summary.partial && summary.testLevel == null }?.let(vm::nextInUnit) }
    // After a part, the next one starts by itself unless the learner touches the screen, leaves, or uses TalkBack.
    val context = LocalContext.current
    var auto by rememberSaveable(summary) { mutableStateOf(summary.partial &&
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
            RewardPage.LEVEL -> if (summary.levelTestPassed == true) vm.cue(Cue.LEVEL)
            RewardPage.MILESTONES -> if (summary.streakExtended) vm.cue(Cue.STREAK)
            else -> {}
        }
        burst = at
    }
    if (auto && page == RewardPage.RESULT) LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { // paused while the app is away
            while (left > 0) { delay(1000); left-- }
            auto = false; onNextPart()
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); auto = false } }.drawBehind { drawRect(c.ground, Offset(0f, -size.height), Size(size.width, size.height * 3)) }.safeDrawingPadding()) {
        MainAndActions(null, { m -> Centered(m) {
            AnimatedContent(page, transitionSpec = {
                if (reduce) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith fadeOut(tween(220))
            }) { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
                ) {
                    when (shown) {
                        RewardPage.RESULT -> ResultPage(summary, vm.active?.course, vm.totalXp)
                        RewardPage.UNIT, RewardPage.LEVEL -> ProgressPage(summary, levels)
                        RewardPage.XP -> { Title(stringResource(R.string.reward_xp_title)); XpEarned(summary, vm.totalXp) }
                        RewardPage.SPARKS -> SparksPage(summary, vm.sparks)
                        RewardPage.COURSE -> CoursePage(summary, levels)
                        RewardPage.GOAL -> GoalPage(summary)
                        RewardPage.MILESTONES -> MilestonePage(summary)
                    }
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
                if (page == RewardPage.RESULT && offer > 0) QuietButton(plural(R.plurals.result_practise, offer, offer), onPractise, Modifier.fillMaxWidth())
                if (next || onward) QuietButton(stringResource(R.string.part_later), onContinue, Modifier.fillMaxWidth())
                // The level sequence can be skipped to its last page, where the next step is.
                val last = pages.indexOf(RewardPage.COURSE)
                if (at < last) QuietButton(stringResource(R.string.reward_skip), { at = last }, Modifier.fillMaxWidth())
            }
        }
        }
    }
    if (burst == at) Confetti(confetti(summary, page), key = at)
    }
}

/** How many pieces of confetti a page throws: more for a perfect lesson and a passed level, none for a part or a weak result. */
internal fun confetti(s: ResultSummary, page: RewardPage): Int = when {
    page == RewardPage.LEVEL -> if (s.levelTestPassed == true) 140 else 0
    page == RewardPage.XP || page == RewardPage.SPARKS || page == RewardPage.COURSE -> 0
    page == RewardPage.UNIT -> 60
    page != RewardPage.RESULT || s.partial || s.levelTestPassed == false -> 0
    s.result.accuracy >= 100 -> 110
    s.result.accuracy >= 70 -> 50
    else -> 0
}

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
    if (s.sparks > 0) Text(stringResource(R.string.result_sparks, s.sparks), style = SoftType.strong, color = c.accent)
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
            Figure(formatDuration(r.durationMillis), stringResource(R.string.result_time), c.accent, Modifier.weight(1f))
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

/** A unit or a level just finished: it fills up, then says what comes next. Nothing else. */
@Composable
private fun ProgressPage(s: ResultSummary, levels: List<LevelPack>) {
    val c = LocalSoft.current
    val news = remember(s) { CourseMap.news(levels, s.before, s.after) } ?: return
    val level = when (news) { is PathNews.LevelDone -> news.level; is PathNews.UnitDone -> news.level }
    val shown = arrived()
    val st = if (shown) s.after else s.before
    fun done(i: Int) = level.units[i].lessons.count { it.id in st.completedLessons }
    Buddy(Modifier.size(120.dp), anim = BuddyAnim.CHEER, playing = greeting())
    Title(newsTitle(news))
    // "Level 1 is complete" already names the level: only its title follows.
    Text(if (news is PathNews.LevelDone) level.title else stringResource(R.string.reward_level, level.ordinal, level.title), style = SoftType.strong, color = c.muted, textAlign = TextAlign.Center)
    if (news is PathNews.LevelDone && s.testLevel != null) Muted(stringResource(R.string.reward_test_score, s.result.accuracy))
    val share = level.units.indices.map { i -> done(i).toFloat() / level.units[i].lessons.size.coerceAtLeast(1) }
    val percent = (share.zip(level.units) { f, u -> f * u.lessons.size }.sum() * 100 / level.units.sumOf { it.lessons.size }.coerceAtLeast(1)).toInt()
    UnitSegments(share, level.units.map { it.lessons.size }, plural(R.plurals.a11y_progress_percent, percent, percent))
    SoftRow {
        // A passed test opens the next level: its lock turns into its number.
        (news as? PathNews.LevelDone)?.opened?.let { (if (shown) StepStatus.OPEN else StepStatus.LOCKED).Marker(it.ordinal, 0f, 36.dp) }
        Text(newsNext(news), Modifier.weight(1f), style = SoftType.strong, color = c.accent, textAlign = TextAlign.Center)
    }
}

/** One big number: what the session earned, counting up, and where that leaves the total. A repeat earns nothing, and says so. */
@Composable
private fun XpEarned(s: ResultSummary, totalXp: Int) {
    val c = LocalSoft.current
    // Back from mistake practice: nothing was earned, so nothing counts up again.
    val shown = arrived() || s.practised != null
    val xp by animateIntAsState(if (shown) s.xp else 0, if (LocalReduceMotion.current) snap() else tween(700), label = "xp")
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

/** Level sequence: the Sparks the level earned count up, and the balance with them. Shown only when some were earned. */
@Composable
private fun SparksPage(s: ResultSummary, balance: Int) {
    val c = LocalSoft.current
    val shown = arrived()
    val motion = if (LocalReduceMotion.current) snap<Int>() else tween(700)
    val earned by animateIntAsState(if (shown) s.sparks else 0, motion, label = "sparks")
    val now by animateIntAsState(if (shown) balance else balance - s.sparks, motion, label = "balance")
    Title(stringResource(R.string.reward_sparks_title))
    val spoken = stringResource(R.string.result_sparks, s.sparks) + ". " + stringResource(R.string.reward_sparks_balance, balance)
    Column(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.result_sparks, earned), style = SoftType.learn, color = c.accent)
        Muted(stringResource(R.string.reward_sparks_balance, now))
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

/** Today's goal was reached by this session. */
@Composable
private fun GoalPage(s: ResultSummary) {
    val c = LocalSoft.current
    SoftRing(if (arrived()) 1f else 0.8f, size = 132.dp.withText(), stroke = 10.dp, color = c.done) {
        Text(stringResource(R.string.result_percent_value, 100), style = SoftType.learn, color = c.done)
    }
    Title(stringResource(R.string.goal_done_title))
    Muted(stringResource(R.string.goal_min_today, s.minutesToday))
    // The reward for the goal: a 3× boost for 2 hours (saved for later if another one runs) and Sparks.
    if ("goal|" in s.boostsEarned.joinToString()) Text(stringResource(if (s.boostWaits) R.string.result_goal_boost_saved else R.string.result_goal_boost),
        style = SoftType.strong, color = c.warm, textAlign = TextAlign.Center)
    if (s.goalSparks > 0) Text(stringResource(R.string.result_sparks, s.goalSparks), style = SoftType.strong, color = c.accent)
}

@Composable
private fun MilestonePage(s: ResultSummary) {
    val c = LocalSoft.current
    Buddy(Modifier.size(120.dp), anim = BuddyAnim.WAVE, playing = greeting())
    Title(stringResource(R.string.reward_milestones))
    if (s.streakExtended) SoftCard {
        SoftRow {
            GrowingFlame(c.warm, Modifier.size(56.dp))
            Column(Modifier.weight(1f)) {
                // Yesterday's count turns into today's once the flame has grown; read only as today's.
                val days by animateIntAsState(if (arrived()) s.streak else (s.streak - 1).coerceAtLeast(0),
                    if (LocalReduceMotion.current) snap() else tween(500, delayMillis = 450))
                val final = plural(R.plurals.result_streak, s.streak, s.streak)
                Text(plural(R.plurals.result_streak, days, days), Modifier.clearAndSetSemantics { contentDescription = final }, style = SoftType.heading, color = c.text)
                if (s.freezesUsed > 0) Muted(plural(R.plurals.result_freezes_used, s.freezesUsed, s.freezesUsed))
                Muted(stringResource(if (s.freezeEarned) R.string.result_freeze_earned else R.string.result_come_back))
            }
        }
    }
    if (s.achievements.isNotEmpty()) SoftCard {
        Muted(plural(R.plurals.result_new_achievements, s.achievements.size))
        s.achievements.forEach {
            SoftRow {
                Icon(painterResource(R.drawable.ic_star), null, Modifier.size(24.dp), tint = c.guide)
                Text(stringResource(achievementTitle(it)), Modifier.weight(1f), style = SoftType.strong, color = c.text)
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
