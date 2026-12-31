package com.multilingo.app.ui

import com.multilingo.app.ui.components.InFront
import com.multilingo.app.ui.components.velocityTilt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multilingo.app.R
import com.multilingo.app.audio.Cue
import com.multilingo.app.ui.components.BoostTile
import com.multilingo.app.domain.Achievements
import com.multilingo.app.domain.Sparks
import com.multilingo.app.domain.StreakCalculator
import com.multilingo.app.ui.components.BoostAmber
import com.multilingo.app.ui.components.Reveal
import com.multilingo.app.ui.components.RevealStage
import com.multilingo.app.ui.components.RevealState
import com.multilingo.app.ui.components.RevealTile
import com.multilingo.app.ui.components.rememberReveal
import com.multilingo.app.ui.me.AchievementBadge
import com.multilingo.app.ui.me.achievementText
import com.multilingo.app.ui.me.tierColors
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.soft.Tone
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.launch

/** Something the learner now has, already saved. A new kind of item needs one more case here, and nothing else moves differently. */
sealed interface Unlock {
    val reveal: Reveal get() = Reveal.ITEM

    data class Badge(val id: String) : Unlock { override val reveal get() = Reveal.ACHIEVEMENT }
    /** [waits]: saved for later, because another boost is running. */
    data class Booster(val mult: Int, val minutes: Int, val source: String, val waits: Boolean) : Unlock { override val reveal get() = Reveal.BOOST }
    data class Theme(val level: Int, val title: String) : Unlock
    data class Freeze(val have: Int) : Unlock
}

private val THEME = listOf(Color(0xFFA993EE), Color(0xFF6A52B8))
private val FREEZE = listOf(Color(0xFF8CC6F2), Color(0xFF2F74B5))

private val Unlock.tint: Color get() = when (this) {
    is Unlock.Badge -> tierColors(Achievements.byId(id)?.tier).first()
    is Unlock.Booster -> BoostAmber
    is Unlock.Theme -> THEME.first()
    is Unlock.Freeze -> FREEZE.first()
}

/**
 * The reveal with its text: what kind of thing, its name, what it does or how it was earned, and the reward that came with it.
 * A boost speaks through its animation; its only words are "3× · 120 min", and "Saved for later" when it waits. [onCue] plays its sounds.
 */
@Composable
fun UnlockStage(u: Unlock, state: RevealState, onCue: (Cue) -> Unit = {}) {
    val c = LocalSoft.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        RevealStage(state, u.tint, Modifier.velocityTilt(18f)) { open ->
            when (u) {
                is Unlock.Badge -> AchievementBadge(u.id, open, size = 132.dp)
                is Unlock.Booster -> BoostTile(state, u.mult, u.waits, onCue = onCue)
                is Unlock.Theme -> RevealTile(painterResource(R.drawable.ic_book), THEME, open, mark = u.level.toString())
                is Unlock.Freeze -> RevealTile(painterResource(R.drawable.ic_snowflake), FREEZE, open)
            }
        }
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = state.pose.text }.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            val (name, about) = when (u) {
                is Unlock.Badge -> achievementText(u.id)
                is Unlock.Booster -> stringResource(R.string.boost_chip, u.mult, stringResource(R.string.goal_minutes_option, u.minutes)) to null
                is Unlock.Theme -> stringResource(R.string.shop_theme, u.level, u.title) to stringResource(R.string.shop_theme_body)
                is Unlock.Freeze -> stringResource(R.string.shop_freeze) to stringResource(R.string.shop_freeze_body, u.have, StreakCalculator.MAX_FREEZES)
            }
            if (u !is Unlock.Booster) Text(stringResource(if (u is Unlock.Badge) R.string.unlock_achievement else R.string.unlock_item),
                style = SoftType.label, color = c.accent, textAlign = TextAlign.Center)
            Text(name, Modifier.semantics { heading() }, style = SoftType.title, color = c.text, textAlign = TextAlign.Center)
            about?.let { Text(it, style = SoftType.body, color = c.muted, textAlign = TextAlign.Center) }
            when (u) {
                is Unlock.Badge -> Achievements.byId(u.id)?.let { SoftTag(stringResource(R.string.result_sparks, Sparks.achievement(it.tier)), Tone.GUIDE) }
                is Unlock.Booster -> if (u.waits) Muted(stringResource(R.string.boost_waiting))
                else -> {}
            }
        }
    }
}

/** An unlock outside the reward pages (a conversation, the shop, a claimed offer): over the dimmed screen. The buttons work at once; a tap elsewhere skips ahead. */
@Composable
fun UnlockDialog(u: Unlock, onDone: () -> Unit, onStart: (() -> Unit)? = null, onCue: (Cue) -> Unit = {}) = Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false)) {
    InFront()
    val state = rememberReveal(u.reveal, u)
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null) { scope.launch { state.skip() } }.safeDrawingPadding().padding(Spacing.xl),
        contentAlignment = Alignment.Center) {
        SoftCard(Modifier.widthIn(max = 380.dp).verticalScroll(rememberScrollState()), padding = Spacing.xl) {
            UnlockStage(u, state, onCue)
            SoftButton(stringResource(R.string.action_continue), onDone, Modifier.fillMaxWidth())
            onStart?.let { QuietButton(stringResource(R.string.bonus_start_short), it, Modifier.fillMaxWidth()) }
        }
    }
}
