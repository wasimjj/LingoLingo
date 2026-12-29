package com.multilingo.app.ui.home

import androidx.compose.foundation.layout.Box
import com.multilingo.app.ui.components.breathe
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.Boosts
import com.multilingo.app.domain.GoalPlan
import com.multilingo.app.domain.Sparks
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.domain.Xp
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.components.LazyScreen
import com.multilingo.app.ui.soft.SoftSheet
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "1:42:10" or "42:10". */
internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

internal fun timeOfDay(at: Long): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

/** Ticks once a second while shown, for countdowns. */
@Composable
internal fun ticking(vm: AppViewModel): Long {
    var now by remember { mutableLongStateOf(vm.steadyNow()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = vm.steadyNow() } }
    return now
}

/** The running boost (or the ones saved for later), on the Sparks page: a tap opens what it is and lets Sparks extend it. */
@Composable
private fun BoostRow(vm: AppViewModel) {
    val now = ticking(vm)
    val s = vm.boostState(now)
    val boost = s.active
    if (boost == null && s.waiting.isEmpty()) return
    var sheet by remember { mutableStateOf(false) }
    val text = if (boost != null) stringResource(R.string.boost_chip, boost.boost.mult, clock(boost.endsAt - now)) else stringResource(R.string.boost_saved_chip)
    val label = if (boost != null) stringResource(R.string.boost_a11y, boost.boost.mult, timeOfDay(boost.endsAt)) else text
    SoftCard(onClick = { sheet = true }, modifier = Modifier.semantics { contentDescription = label }) {
        SoftRow { Text(stringResource(R.string.boost_title_short), Modifier.weight(1f), style = SoftType.strong); Box(Modifier.breathe(boost != null, LocalSoft.current.warm)) { SoftTag(text, if (boost != null) Tone.WARM else Tone.NEUTRAL) } }
    }
    if (sheet) BoostSheet(vm) { sheet = false }
}

/** The running boost, why it came, what it applies to, and the ones waiting. */
@Composable
fun BoostSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val c = LocalSoft.current
    val now = ticking(vm)
    val s = vm.boostState(now)
    SoftSheet(onDismiss) {
        val a = s.active
        if (a != null) {
            Text(stringResource(R.string.boost_title, a.boost.mult), style = SoftType.learn, color = c.warm)
            Text(stringResource(R.string.boost_left, clock(a.endsAt - now), timeOfDay(a.endsAt)), style = SoftType.strong)
            Muted(stringResource(source(a.boost.source)))
            // Optional: more time for Sparks, at most Sparks.EXTEND_MAX_MIN minutes per boost (Boosts.canExtend).
            val room = Sparks.EXTEND_MAX_MIN - a.boost.extended
            Sparks.EXTEND.filter { Boosts.canExtend(s, now, it.first) }.forEach { (m, price) ->
                ShopRow(stringResource(R.string.boost_extend, m), stringResource(R.string.boost_extend_body, timeOfDay(a.endsAt + m * 60_000L), room),
                    price, enabled = vm.sparks >= price) { vm.extendBoost(m) }
            }
        } else Text(stringResource(R.string.boost_none), style = SoftType.heading)
        Muted(stringResource(R.string.boost_counts))
        if (s.waiting.isNotEmpty()) {
            HorizontalDivider(color = c.line)
            Text(stringResource(R.string.boost_waiting), style = SoftType.strong)
            s.waiting.forEach { w ->
                Muted(stringResource(R.string.boost_waiting_line, w.boost.mult, (w.leftMs / 60_000).toInt(), timeOfDay(w.expiresAt),
                    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(w.expiresAt).atZone(ZoneId.systemDefault()))))
            }
        }
        HorizontalDivider(color = c.line)
        Muted(stringResource(R.string.boost_rules, Boosts.MAX_MULT))
    }
}

internal fun source(s: String) = when (s) { "goal" -> R.string.boost_from_goal; "perfect" -> R.string.boost_from_perfect; else -> R.string.boost_from_offer }

/** 5, 10, 15, 20, 30 or 45 minutes, or a custom value from 5 to 60. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalChooser(selected: Int, onPick: (Int) -> Unit) {
    var custom by remember { mutableIntStateOf(if (selected in GoalPlan.OPTIONS || selected == 0) 25 else selected) }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GoalPlan.OPTIONS.forEach { m ->
                OptionCard(if (m == selected) OptionState.SELECTED else OptionState.IDLE, { onPick(m) }, role = Role.RadioButton,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(stringResource(R.string.goal_minutes_option, m), style = SoftType.strong)
                }
            }
        }
        SoftRow(gap = Spacing.s) {
            Muted(stringResource(R.string.goal_custom), Modifier.weight(1f))
            QuietButton(stringResource(R.string.goal_fewer), { custom = (custom - 5).coerceAtLeast(GoalPlan.CUSTOM_MIN) })
            Text(stringResource(R.string.goal_minutes_option, custom), style = SoftType.strong)
            QuietButton(stringResource(R.string.goal_more), { custom = (custom + 5).coerceAtMost(GoalPlan.CUSTOM_MAX) })
            OptionCard(if (selected == custom && selected !in GoalPlan.OPTIONS) OptionState.SELECTED else OptionState.IDLE, { onPick(custom) }, role = Role.Button,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.goal_custom_use), style = SoftType.small)
            }
        }
        Muted(stringResource(R.string.goal_reward_rule, Sparks.goal(if (selected > 0) selected else 10)))
    }
}

/** Sparks: what you have, what you can do with them, and how they are earned. No real money anywhere. */
@Composable
fun SparksScreen(vm: AppViewModel, onBack: () -> Unit, startSession: (Boolean) -> Unit) {
    val c = LocalSoft.current
    LazyScreen(stringResource(R.string.sparks_title), onBack = onBack) {
        item {
            SoftCard {
                Text(stringResource(R.string.sparks_amount, vm.sparks), style = SoftType.learn, color = c.accent)
                Muted(stringResource(R.string.sparks_body))
            }
        }
        item { BoostRow(vm) }
        item { BonusCard(vm, startSession) }
        item { SoftHeading(stringResource(R.string.sparks_shop)) }
        item {
            val freezes = vm.streakState.freezes
            ShopRow(stringResource(R.string.shop_freeze), stringResource(R.string.shop_freeze_body, freezes, StreakCalculator.MAX_FREEZES), Sparks.FREEZE,
                enabled = vm.canBuyFreeze()) { vm.buyFreeze() }
        }
        vm.bonusLevels().forEach { lv ->
            item {
                val title = vm.active?.levels?.firstOrNull { it.ordinal == lv }?.title.orEmpty()
                if (vm.ownsTheme(lv)) SoftCard { SoftRow { Column(Modifier.weight(1f)) { Text(stringResource(R.string.shop_theme, lv, title), style = SoftType.strong); Muted(stringResource(R.string.shop_theme_owned)) }
                    QuietButton(stringResource(R.string.bonus_start_short), { vm.startBonus(lv, startSession) }) } }
                else ShopRow(stringResource(R.string.shop_theme, lv, title), stringResource(R.string.shop_theme_body), Sparks.THEME, enabled = vm.sparks >= Sparks.THEME) { vm.buyTheme(lv) }
            }
        }
        item { SoftHeading(stringResource(R.string.sparks_earn)) }
        item {
            SoftCard(gap = Spacing.xs) {
                listOf(
                    stringResource(R.string.earn_lesson, Sparks.LESSON, Sparks.PERFECT), stringResource(R.string.earn_unit, Sparks.UNIT),
                    stringResource(R.string.earn_level, Sparks.LEVEL_TEST), stringResource(R.string.earn_goal),
                    stringResource(R.string.earn_perfect, Sparks.PERFECT_RUN), stringResource(R.string.earn_achievement),
                    stringResource(R.string.earn_streak), stringResource(R.string.earn_bonus), stringResource(R.string.earn_review, Sparks.REVIEWS_PER_DAY),
                ).forEach { Text(stringResource(R.string.list_bullet, it), style = SoftType.small, color = c.text) }
                Muted(stringResource(R.string.sparks_no_money))
            }
        }
    }
}

@Composable
private fun ShopRow(title: String, body: String, price: Int, enabled: Boolean, onBuy: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    SoftCard {
        SoftRow {
            Column(Modifier.weight(1f)) { Text(title, style = SoftType.strong); Muted(body) }
            if (!confirm) { if (enabled) QuietButton(stringResource(R.string.sparks_amount, price), { confirm = true }) else Muted(stringResource(R.string.sparks_amount, price)) }
        }
        // Prices are shown before buying, with a confirmation step.
        if (confirm) SoftRow {
            QuietButton(stringResource(R.string.action_cancel), { confirm = false }, Modifier.weight(1f))
            SoftButton(stringResource(R.string.shop_buy, price), { confirm = false; onBuy() }, Modifier.weight(1f))
        }
    }
}

/** The timed bonus run: optional, never needed to move on. */
@Composable
fun BonusCard(vm: AppViewModel, startSession: (Boolean) -> Unit) {
    val open = vm.bonusLevels().isNotEmpty()
    SoftCard {
        SoftRow { SoftHeading(stringResource(R.string.bonus_title), Modifier.weight(1f)); SoftTag(stringResource(R.string.bonus_optional), Tone.GUIDE) }
        Muted(stringResource(R.string.bonus_body, vm.bonusSeconds, Xp.BONUS_MAX, 15, Sparks.EXTRA_TIME[0].second, Sparks.EXTRA_TIME[1].second))
        if (!open) Muted(stringResource(R.string.bonus_locked))
        else if (vm.bonusRunsToday >= Sparks.BONUS_RUNS_PER_DAY) Muted(stringResource(R.string.bonus_no_rewards))
        SoftButton(stringResource(R.string.bonus_start_free), { vm.startBonus(null, startSession) }, Modifier.fillMaxWidth(), enabled = open)
    }
}

/** Above a bonus run: the time left. At 10 s left it stops and offers more time for Sparks, up to Sparks.EXTRA_TIME_MAX_S in all. */
@Composable
fun BonusTimer(vm: AppViewModel, onTimeUp: () -> Unit) {
    val c = LocalSoft.current
    var left by remember { mutableLongStateOf(vm.bonusSeconds * 1000L) }
    var added by remember { mutableIntStateOf(0) } // extra seconds bought in this run
    var offering by remember { mutableStateOf(false) }
    var declined by remember { mutableStateOf(false) }
    LaunchedEffect(offering) {
        while (!offering && left > 0) {
            delay(100); left -= 100
            if (left <= 10_000 && !declined && Sparks.extraTime(added).any { vm.sparks >= it.second }) offering = true
        }
        if (left <= 0) onTimeUp()
    }
    SoftCard(padding = Spacing.m, gap = Spacing.s) {
        SoftRow {
            Text("⏱ " + clock(left + 999), style = SoftType.heading, color = if (left <= 10_000) c.danger else c.text)
            Muted(stringResource(R.string.bonus_timer_note), Modifier.weight(1f))
        }
        if (offering) {
            Text(stringResource(R.string.bonus_more_time), style = SoftType.strong)
            SoftRow {
                QuietButton(stringResource(R.string.bonus_no_thanks), { declined = true; offering = false }, Modifier.weight(1f))
                Sparks.extraTime(added).filter { vm.sparks >= it.second }.forEach { (sec, price) ->
                    SoftButton(stringResource(R.string.bonus_buy_time, sec, price), {
                        if (vm.buyBonusTime(sec, added)) { added += sec; left += sec * 1000L }
                        offering = false
                    }, Modifier.weight(1f))
                }
            }
        }
    }
}

/** A claimed-on-tap boost offer, and once (after the goal is reached) the question whether to get offers at all. */
@Composable
fun OfferCards(vm: AppViewModel) {
    val c = LocalSoft.current
    vm.pendingOffer()?.let { o ->
        SoftCard(color = c.warmSoft) {
            Text(stringResource(R.string.offer_title, o.mult, o.minutes), style = SoftType.heading, color = c.onWarmSoft)
            Text(stringResource(R.string.offer_claim_body, DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(o.at + com.multilingo.app.domain.Offers.WINDOW_MS).atZone(ZoneId.systemDefault()))), style = SoftType.small, color = c.onWarmSoft)
            SoftButton(stringResource(R.string.offer_claim), { vm.claimOffer() }, Modifier.fillMaxWidth())
        }
    }
    if (!vm.remindersAsked) {
        if (vm.streakState.lastActive == java.time.LocalDate.now()) SoftCard(color = c.warmSoft) {
            Text(stringResource(R.string.remind_ask_title), style = SoftType.strong, color = c.onWarmSoft)
            Text(stringResource(R.string.remind_rules), style = SoftType.small, color = c.onWarmSoft)
            SoftRow {
                QuietButton(stringResource(R.string.offer_no), { vm.setReminders(false) }, Modifier.weight(1f))
                SoftButton(stringResource(R.string.offer_yes), notifyPermission(vm::setReminders), Modifier.weight(1f))
            }
        }
    } else if (!vm.offersAsked && vm.timeGoal.reached) {
        val ask = notifyPermission(vm::setOffers)
        SoftCard(color = c.accentSoft) {
            Text(stringResource(R.string.offer_ask_title), style = SoftType.strong, color = c.onAccentSoft)
            Text(stringResource(R.string.offer_rules), style = SoftType.small, color = c.onAccentSoft)
            SoftRow {
                QuietButton(stringResource(R.string.offer_no), { vm.setOffers(false) }, Modifier.weight(1f))
                SoftButton(stringResource(R.string.offer_yes), ask, Modifier.weight(1f))
            }
        }
    }
}

/** Turns offers or reminders on ([set]), asking Android for permission to notify first where it needs it. Off if refused. */
@Composable
fun notifyPermission(set: (Boolean) -> Unit): () -> Unit {
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { set(it) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return {
        if (com.multilingo.app.notify.OfferWorker.allowed(ctx)) set(true)
        else launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}
