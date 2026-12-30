package com.multilingo.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.domain.Instruction
import com.multilingo.app.domain.Reason
import com.multilingo.app.domain.Survey
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.Routes
import com.multilingo.app.ui.soft.ChoiceRow
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

internal fun reasonText(r: Reason) = when (r) {
    Reason.TRAVEL -> R.string.why_travel
    Reason.LIVING -> R.string.why_living
    Reason.WORK -> R.string.why_work
    Reason.PEOPLE -> R.string.why_people
    Reason.STUDIES -> R.string.why_studies
    Reason.FUN -> R.string.why_fun
}

@Composable
internal fun ReasonChoices(chosen: String, onPick: (String) -> Unit) =
    Reason.entries.forEach { r -> ChoiceRow(stringResource(reasonText(r)), null, r.id == chosen, { onPick(r.id) }) }

@Composable
internal fun ReasonDialog(vm: AppViewModel, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.why_title)) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.s)) { ReasonChoices(vm.profile.why) { vm.setWhy(it); onClose() } } },
    confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.action_cancel)) } },
)

/** For someone who finds it easy: a level further on, reached by passing the test before it. Their choice; "no" is remembered for this level. */
@Composable
internal fun JumpCard(vm: AppViewModel, startSession: (Boolean) -> Unit) {
    val to = vm.jumpSuggestion() ?: return
    val title = vm.active?.levels?.firstOrNull { it.ordinal == to }?.title ?: return
    val c = LocalSoft.current
    SoftCard(color = c.accentSoft) {
        Text(stringResource(R.string.jump_title), style = SoftType.heading, color = c.onAccentSoft)
        Text(stringResource(R.string.jump_body, to, title), style = SoftType.body, color = c.onAccentSoft)
        SoftButton(stringResource(R.string.jump_take, to - 1), { vm.jumpAnswered(); vm.startLevelTest(to - 1, startSession) }, Modifier.fillMaxWidth())
        QuietButton(stringResource(R.string.jump_stay), { vm.jumpAnswered() }, Modifier.fillMaxWidth())
    }
}

/** Asks once whether usage statistics may be sent. Both answers look the same, and nothing is collected before "yes". */
@Composable
internal fun UsageCard(vm: AppViewModel) {
    if (!vm.usageAvailable || vm.profile.shareUsage != null) return
    SoftCard {
        Text(stringResource(R.string.usage_title), style = SoftType.heading, color = LocalSoft.current.text)
        Text(stringResource(R.string.usage_body), style = SoftType.body, color = LocalSoft.current.muted)
        SoftButton(stringResource(R.string.usage_yes), { vm.setShareUsage(true) }, Modifier.fillMaxWidth())
        SoftButton(stringResource(R.string.usage_no), { vm.setShareUsage(false) }, Modifier.fillMaxWidth())
    }
}

private val surveyTexts = listOf(
    R.string.survey_like to listOf(R.string.survey_like_1, R.string.survey_like_2, R.string.survey_like_3, R.string.survey_like_4, R.string.survey_like_5),
    R.string.survey_hard to listOf(R.string.survey_hard_1, R.string.survey_hard_2, R.string.survey_hard_3, R.string.survey_hard_4, R.string.survey_hard_5),
    R.string.survey_tell to listOf(R.string.survey_tell_1, R.string.survey_tell_2, R.string.survey_tell_3, R.string.survey_tell_4, R.string.survey_tell_5),
)

/** Three questions about the level, one at a time. Each answer is sent at once, so stopping halfway keeps the first ones. */
@Composable
internal fun SurveyCard(vm: AppViewModel) {
    val level = vm.surveyLevel() ?: return
    var at by rememberSaveable(level) { mutableIntStateOf(0) }
    val (question, answers) = surveyTexts[at]
    SoftCard {
        Text(stringResource(R.string.survey_step, at + 1, surveyTexts.size), style = SoftType.label, color = LocalSoft.current.accent)
        Text(stringResource(question, level), style = SoftType.heading, color = LocalSoft.current.text)
        answers.forEachIndexed { i, text ->
            ChoiceRow(stringResource(text), null, false, {
                vm.surveyAnswer(level, Survey.QUESTIONS[at], i + 1)
                if (at < surveyTexts.lastIndex) at++ else vm.surveyDone(level)
            })
        }
        QuietButton(stringResource(R.string.offer_no), { vm.surveyDone(level) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun kindName(k: Instruction): String = stringResource(when (k) {
    Instruction.PICTURE_SELECT -> R.string.rate_picture
    Instruction.MEANING -> R.string.ex_meaning
    Instruction.SAY_IN_TARGET -> R.string.ex_say_in_target
    Instruction.SPEAK -> R.string.ex_speak
    Instruction.MATCH_PAIRS -> R.string.ex_match_pairs
    Instruction.TRANSLATE -> R.string.ex_translate
    Instruction.WRITE_TRANSLATION -> R.string.ex_write_translation
    Instruction.LISTEN_TAP -> R.string.ex_listen_tap
    Instruction.FILL_BLANK -> R.string.ex_fill_blank
    Instruction.CROSSWORD -> R.string.ex_crossword
    Instruction.TRUE_FALSE -> R.string.ex_true_false
    Instruction.REWRITE -> R.string.rate_rewrite
})

private val rateAnswers = listOf("😞" to R.string.rate_1, "🙁" to R.string.rate_2, "😐" to R.string.rate_3, "🙂" to R.string.rate_4, "😍" to R.string.rate_5)

/** How good was this kind of exercise? Five faces in one row, so the button to go on stays in reach. */
@Composable
internal fun RateCard(vm: AppViewModel) {
    val kind = vm.rating ?: return
    val c = LocalSoft.current
    SoftCard(gap = Spacing.s) {
        Text(stringResource(R.string.rate_title), style = SoftType.label, color = c.accent)
        Text(kindName(kind), style = SoftType.heading, color = c.text)
        Row(Modifier.fillMaxWidth()) {
            rateAnswers.forEachIndexed { i, (face, name) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(SoftShape.small)).clickable(role = Role.Button) { vm.rate(i + 1) }.heightIn(min = 64.dp).padding(vertical = Spacing.xs)
                    .semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(face, Modifier.clearAndSetSemantics {}, fontSize = 28.sp)
                    Text(stringResource(name), style = SoftType.small, color = c.muted, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The next conversations that fit why this person learns; before they have said why, the question. A locked one opens its level, where its test is. */
@Composable
internal fun TalksCard(vm: AppViewModel, go: (String) -> Unit) {
    val a = vm.active ?: return
    var asking by remember { mutableStateOf(false) }
    if (asking) ReasonDialog(vm) { asking = false }
    val reason = Reason.of(vm.profile.why)
    if (reason == null) {
        SoftCard(gap = Spacing.xs) { LinkRow(stringResource(R.string.why_title), stringResource(R.string.why_body), { asking = true }) }
        return
    }
    val played = vm.scenarioRecords().keys
    val level = vm.position?.levelNumber ?: return
    val talks = remember(a, reason, played, level) { reason.next(a.scenarios.values, played, level) }
    if (talks.isEmpty()) return
    SoftCard(gap = Spacing.xs) {
        Text(stringResource(R.string.talks_for_you), style = SoftType.label, color = LocalSoft.current.accent)
        talks.forEach { sc ->
            val open = vm.scenarioUnlocked(sc)
            LinkRow(sc.title, if (open) sc.description else stringResource(R.string.scenario_unlocks_at, sc.unlockLevel), { go(if (open) Routes.scenario(sc.id) else Routes.level(sc.unlockLevel)) })
        }
    }
}
