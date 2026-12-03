package com.multilingo.app.ui.lesson

import com.multilingo.app.domain.LearnerStats
import com.multilingo.app.domain.Achievements
import com.multilingo.app.ui.characters.Look
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Cast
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
import androidx.compose.material3.HorizontalDivider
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
import com.multilingo.app.data.Course
import com.multilingo.app.data.LevelPack
import com.multilingo.app.data.Sentence
import com.multilingo.app.data.Word
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.domain.CourseMap
import com.multilingo.app.domain.CourseState
import com.multilingo.app.domain.PathNews
import com.multilingo.app.domain.StepStatus
import com.multilingo.app.domain.Progression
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
import com.multilingo.app.ui.soft.SoftProgress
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

/** The pages after a session: the result always, then only what there is something to say about. */
enum class RewardPage { RESULT, LEVEL, MILESTONES }

fun rewardPages(s: ResultSummary): List<RewardPage> = buildList {
    add(RewardPage.RESULT)
    if (!s.partial && s.level != null && s.levelTestPassed != false) add(RewardPage.LEVEL)
    if (s.streakExtended || s.achievements.isNotEmpty()) add(RewardPage.MILESTONES)
}

/**
 * Shown once everything is saved. It only displays [summary]: no page awards, records or waits for anything, and Continue
 * works at once on every page. Back leaves straight away.
 */
@Composable
fun ResultScreen(vm: AppViewModel, summary: ResultSummary, onContinue: () -> Unit, onPractise: () -> Unit, onNextPart: () -> Unit) = SoftLayer(vm.profile.settings) {
    val c = LocalSoft.current
    val pages = remember(summary) { rewardPages(summary) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    val offer = if (summary.practised == null) summary.result.questionsToPractise else 0
    val page = pages[at.coerceIn(pages.indices)]
    val reduce = LocalReduceMotion.current
    BackHandler { onContinue() }
    // The person whose voice the lesson used cheers along with Kami.
    val guest = remember(summary) { summary.lessonId?.let { vm.active?.course?.lesson(it) }?.sentences?.firstOrNull()?.target?.let(vm.voices::narrator)?.let(Cast::byId) }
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
            RewardPage.RESULT -> {}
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
        Centered(Modifier.weight(1f)) {
            AnimatedContent(page, transitionSpec = {
                if (reduce) EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(220)) togetherWith fadeOut(tween(220))
            }) { shown ->
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.l, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
                ) {
                    when (shown) {
                        RewardPage.RESULT -> ResultPage(summary, vm.active?.course, vm.totalXp, guest)
                        RewardPage.LEVEL -> vm.active?.levels?.let { all -> all.firstOrNull { it.ordinal == summary.level }?.let { l -> LevelPage(summary, all, l, vm.progression, vm.stats()) } }
                        RewardPage.MILESTONES -> MilestonePage(summary)
                    }
                }
            }
        }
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
            }
        }
    }
    if (burst == at) Confetti(confetti(summary, page), key = at)
    }
}

/** How many pieces of confetti a page throws: more for a perfect lesson and a passed level, none for a part or a weak result. */
internal fun confetti(s: ResultSummary, page: RewardPage): Int = when {
    page == RewardPage.LEVEL -> if (s.levelTestPassed == true) 140 else 0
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
private fun ResultPage(s: ResultSummary, course: Course?, totalXp: Int, guest: Look?) {
    val c = LocalSoft.current
    val r = s.result
    val good = r.accuracy >= 70
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Buddy(Modifier.size(if (guest != null && !s.partial) 128.dp else 150.dp), if (good) BuddyMood.HAPPY else BuddyMood.ENCOURAGING, if (good) BuddyAnim.CHEER else BuddyAnim.IDLE, greeting())
        if (guest != null && !s.partial) CharacterAvatar(guest, size = 72.dp, expression = if (good) Expression.HAPPY else Expression.NEUTRAL, ring = c.line, background = c.inset)
    }
    Title(
        when {
            s.levelTestPassed == true -> stringResource(R.string.result_test_passed)
            s.levelTestPassed == false -> stringResource(R.string.result_test_failed)
            s.courseCompleted -> stringResource(R.string.result_course_complete)
            s.partial -> stringResource(R.string.part_complete, s.part, s.parts)
            r.kind == SessionKind.LESSON -> stringResource(R.string.result_lesson_complete)
            r.kind == SessionKind.MISTAKES -> stringResource(R.string.result_review_complete)
            else -> stringResource(R.string.result_practice_complete)
        },
    )
    (s.testLevel?.let { stringResource(R.string.home_level_test, it) } ?: s.title)?.let { Muted(it) }
    Text(
        when {
            s.levelTestPassed == false -> stringResource(R.string.result_pass_mark, s.passMark ?: 0)
            r.accuracy == 100 -> stringResource(R.string.reward_perfect)
            good -> stringResource(R.string.reward_good)
            else -> stringResource(R.string.reward_keep_going)
        },
        style = SoftType.body, color = c.muted, textAlign = TextAlign.Center,
    )
    // Back from mistake practice: nothing was earned, so nothing counts up again.
    val shown = arrived() || s.practised != null
    val xp by animateIntAsState(if (shown) s.xp else 0, if (LocalReduceMotion.current) snap() else tween(700), label = "xp")
    // One big number: what this lesson earned, and where that leaves the total. A repeat earns nothing, and says so.
    if (!s.partial && (s.xp > 0 || r.kind == SessionKind.LESSON)) {
        // Read once, with the final number: the count-up would otherwise be read from +0.
        val spoken = (if (s.xp > 0) stringResource(R.string.result_xp_big, s.xp) + "." else stringResource(R.string.result_xp_already)) + " " +
            stringResource(R.string.result_xp_total, totalXp)
        Column(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally) {
            if (s.xp > 0) Text(stringResource(R.string.result_xp_big, xp), style = SoftType.learn, color = c.warm)
            else Text(stringResource(R.string.result_xp_already), style = SoftType.strong, color = c.muted, textAlign = TextAlign.Center)
            Muted(stringResource(R.string.result_xp_total, totalXp))
        }
    }
    SoftCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Figure(stringResource(R.string.result_percent_value, r.accuracy), stringResource(R.string.result_accuracy), c.done, Modifier.weight(1f))
            Figure(formatDuration(r.durationMillis), stringResource(R.string.result_time), c.accent, Modifier.weight(1f))
        }
        if (s.parts > 1) PartSteps(s.parts, (0 until s.part).toSet(), if (s.partial) s.part else null)
        if (s.partial) Muted(stringResource(R.string.part_xp_later))
        if (s.goalXp > 0 && !s.partial) {
            val before = (s.todayXp - s.xp).toFloat() / s.goalXp
            SoftProgress(if (shown) s.todayXp.toFloat() / s.goalXp else before, color = c.warm)
            Text(stringResource(if (s.goalJustReached) R.string.home_goal_reached else R.string.reward_today, s.todayXp, s.goalXp), style = SoftType.label,
                color = if (s.goalJustReached) c.done else c.muted)
        }
    }
    if (r.bestCombo >= 3) Muted(stringResource(R.string.result_combo, r.bestCombo))
    if (r.mistakes.isNotEmpty() && course != null) SoftCard(gap = Spacing.s) {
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
        HorizontalDivider(color = c.line)
        val p = s.practised
        Text(if (p == null) stringResource(R.string.result_practise_question) else plural(R.plurals.result_practised, p.second, p.second, p.first, r.accuracy),
            style = SoftType.strong, color = if (p == null) c.text else c.accent)
        if (r.missed.isNotEmpty()) Muted(plural(R.plurals.result_missed, r.missed.size, r.missed.size))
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

@Composable
private fun LevelPage(s: ResultSummary, levels: List<LevelPack>, level: LevelPack, prog: Progression?, stats: LearnerStats) {
    val c = LocalSoft.current
    val shown = arrived()
    val st = if (shown) s.after else s.before
    fun done(i: Int, of: CourseState) = level.units[i].lessons.count { it.id in of.completedLessons }
    val lessons = level.units.flatMap { it.lessons }
    val unit = level.units.indices.firstOrNull { i -> done(i, s.before) != done(i, s.after) }
    val part = prog?.levelProgress(level.ordinal, st) ?: 0f
    val news = remember(s) { CourseMap.news(levels, s.before, s.after) }
    val levelDone = news as? PathNews.LevelDone
    if (levelDone != null) Buddy(Modifier.size(120.dp), anim = BuddyAnim.CHEER, playing = greeting())
    Title(if (levelDone != null) newsTitle(levelDone) else stringResource(R.string.reward_level_heading))
    SoftRing(part, size = (if (levelDone != null) 96.dp else 132.dp).withText(), stroke = 10.dp, color = if (part >= 1f) c.done else c.accent) {
        Text(stringResource(R.string.result_percent_value, (part * 100).toInt()), style = SoftType.learn, color = c.text)
    }
    SoftCard {
        Text(stringResource(R.string.reward_level, level.ordinal, level.title), style = SoftType.heading, color = c.text)
        val label = plural(R.plurals.a11y_progress_percent, (part * 100).toInt(), (part * 100).toInt())
        UnitSegments(level.units.indices.map { i -> done(i, st).toFloat() / level.units[i].lessons.size.coerceAtLeast(1) }, level.units.map { it.lessons.size }, label)
        unit?.let { i ->
            val n = done(i, s.after)
            val total = level.units[i].lessons.size
            SoftRow {
                // The unit fills, then becomes a check.
                val unitNow = done(i, st)
                (if (unitNow == total) StepStatus.DONE else StepStatus.CURRENT).Marker(i + 1, unitNow.toFloat() / total.coerceAtLeast(1), 36.dp)
                Text(if (n == total) stringResource(R.string.reward_unit_complete, level.units[i].title) else stringResource(R.string.reward_unit_progress, level.units[i].title, n, total, n * 100 / total),
                    Modifier.weight(1f), style = SoftType.strong, color = if (n == total) c.done else c.text)
            }
        }
        val left = lessons.count { it.id !in s.after.completedLessons }
        val tested = level.ordinal in s.after.passedLevelTests
        if (left > 0) {
            lessons.first { it.id !in s.after.completedLessons }.title?.let { Text(stringResource(R.string.reward_next, it), style = SoftType.body, color = c.accent) }
            if (!tested) Muted(plural(R.plurals.reward_lessons_left, left, left))
        } else if (!tested) Text(stringResource(R.string.reward_next_test), style = SoftType.body, color = c.accent)
        // What finishing this level opens: the next level, still locked, and exactly what it takes.
        if (!tested) levels.firstOrNull { it.ordinal == level.ordinal + 1 }?.let { nextLevel ->
            HorizontalDivider(color = c.line)
            SoftRow {
                StepStatus.LOCKED.Marker(nextLevel.ordinal, 0f, 36.dp)
                Text(if (left > 0) plural(R.plurals.reward_unlock_after, left, nextLevel.ordinal, nextLevel.title, left)
                    else stringResource(R.string.reward_unlock_test, nextLevel.ordinal, nextLevel.title), Modifier.weight(1f), style = SoftType.body, color = c.text)
            }
        }
        // A passed test opens the next level: its lock turns into its number.
        if (levelDone != null) SoftRow {
            levelDone.opened?.let { (if (shown) StepStatus.OPEN else StepStatus.LOCKED).Marker(it.ordinal, 0f, 36.dp) }
            Text(newsNext(levelDone), Modifier.weight(1f), style = SoftType.strong, color = c.accent)
        }
    }
    Achievements.next(stats)?.let { a -> SoftCard(gap = Spacing.s) {
        SoftRow {
            Icon(painterResource(R.drawable.ic_star), null, Modifier.size(24.dp), tint = c.guide)
            Text(stringResource(R.string.reward_next_achievement, stringResource(achievementTitle(a.id))), Modifier.weight(1f), style = SoftType.strong, color = c.text)
        }
        SoftProgress(a.progress(stats).toFloat() / a.target, color = c.guide)
        Muted(stringResource(R.string.reward_achievement_progress, a.progress(stats), a.target))
    } }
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
