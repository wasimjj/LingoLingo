package com.multilingo.app.ui.onboarding

import com.multilingo.app.ui.components.MainAndActions
import com.multilingo.app.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.multilingo.app.i18n.plural
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.domain.Placement
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Centered
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.home.openingMotion
import com.multilingo.app.ui.soft.ChoiceRow
import com.multilingo.app.ui.soft.MoreBelow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftProgress
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

private enum class Step { WELCOME, LEARN, NATIVE, WHY, LEVEL, CHECK, GOAL }

/**
 * Welcome → learning language → native language → why → new, or five questions that find the starting level → daily goal.
 * Every course/explanation-language combination comes from the content index, so new languages
 * appear here without code changes.
 */
@Composable
fun OnboardingFlow(vm: AppViewModel) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var courseId by rememberSaveable { mutableStateOf(vm.courses.firstOrNull { it.id == "fr" }?.id ?: vm.courses.first().id) }
    var native by rememberSaveable { mutableStateOf(vm.profile.languages.native) }
    var why by rememberSaveable { mutableStateOf(vm.profile.why) }
    var knows by rememberSaveable { mutableStateOf(false) }
    var startLevel by rememberSaveable { mutableIntStateOf(1) }
    var goal by rememberSaveable { mutableIntStateOf(10) } // minutes a day
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    val course = vm.courses.first { it.id == courseId }
    val back = { step = if (step == Step.GOAL && !knows) Step.LEVEL else Step.entries[maxOf(0, step.ordinal - 1)] }
    val answer = { right: Boolean -> vm.answerPlacement(right)?.let { startLevel = it }; Unit }
    // After the app was closed in the background the questions are gone: ask them again.
    LaunchedEffect(step) { if (step == Step.CHECK && vm.placement == null) vm.preparePlacement(courseId, native) }
    val question = vm.placement?.question
    BackHandler(enabled = step != Step.WELCOME) { back() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        if (step != Step.WELCOME) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
                SoftProgress(step.ordinal / (Step.entries.size - 1f), Modifier.weight(1f).padding(end = 16.dp))
            }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(step, question) { scroll.scrollTo(0) }
        MainAndActions(scroll, { m -> Centered(m) {
            Column(Modifier.verticalScroll(scroll).padding(horizontal = Spacing.xl, vertical = Spacing.l), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    Step.WELCOME -> {
                        Buddy(Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.xl).size(168.dp), BuddyMood.HAPPY, BuddyAnim.WAVE, openingMotion())
                        Text(stringResource(R.string.app_name), style = SoftType.learn,
                            modifier = Modifier.align(Alignment.CenterHorizontally).semantics { heading() })
                        Text(stringResource(if (vm.account.ownServer) R.string.onb_pitch else R.string.onb_pitch_offline),
                            Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = SoftType.body, color = LocalSoft.current.muted)
                    }
                    Step.LEARN -> {
                        Heading(stringResource(R.string.onb_learn_title))
                        vm.courses.forEach { c ->
                            val lang = vm.registry[c.target]
                            ChoiceRow(lang?.displayName(vm.profile.languages.ui) ?: c.target, plural(R.plurals.onb_levels, c.levels.size, lang?.nativeName ?: "", c.levels.size), c.id == courseId, { courseId = c.id })
                        }
                    }
                    Step.NATIVE -> {
                        Heading(stringResource(R.string.onb_native_title))
                        Muted(stringResource(R.string.onb_native_body))
                        vm.registry.all.filter { it.code != course.target }.forEach { lang ->
                            val explained = lang.code in course.explainLangs
                            ChoiceRow(lang.nativeName, stringResource(if (explained) R.string.onb_explained else R.string.onb_later, lang.displayName(vm.profile.languages.ui)), lang.code == native, { native = lang.code })
                        }
                    }
                    Step.WHY -> {
                        Heading(stringResource(R.string.why_title))
                        Muted(stringResource(R.string.why_body))
                        com.multilingo.app.ui.home.ReasonChoices(why) { why = it }
                    }
                    Step.LEVEL -> {
                        Heading(stringResource(R.string.onb_level_title))
                        Muted(stringResource(R.string.onb_level_body))
                        ChoiceRow(stringResource(R.string.onb_new), stringResource(R.string.onb_new_sub), !knows, { knows = false })
                        if (course.levels.size > 1) ChoiceRow(stringResource(R.string.onb_start_at_sub), stringResource(R.string.onb_check_sub), knows, { knows = true })
                    }
                    Step.CHECK -> if (vm.placement == null) {
                        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.xl))
                    } else if (question != null) {
                        Text(stringResource(R.string.survey_step, vm.placement!!.asked + 1, Placement.QUESTIONS), style = SoftType.label, color = LocalSoft.current.accent)
                        Heading(stringResource(R.string.ex_meaning))
                        Text(question.prompt, style = SoftType.learn, color = LocalSoft.current.text)
                        question.options.forEachIndexed { i, o -> ChoiceRow(o, null, false, { answer(i == question.correct) }) }
                    } else {
                        Heading(stringResource(R.string.onb_level_found, vm.placement!!.start))
                        Muted(stringResource(R.string.onb_level_found_body))
                        // The suggestion first: it would be out of sight in a long course.
                        course.levels.sortedBy { it != vm.placement!!.start }.forEach { n -> ChoiceRow(stringResource(R.string.onb_start_at, n), null, n == startLevel, { startLevel = n }) }
                    }
                    Step.GOAL -> {
                        Heading(stringResource(R.string.onb_goal_title))
                        com.multilingo.app.ui.home.GoalChooser(goal) { goal = it }
                        OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.onb_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        } }) {
        Centered {
            SoftButton(
                stringResource(when (step) { Step.WELCOME -> R.string.onb_get_started; Step.CHECK -> if (question != null) R.string.onb_dont_know else R.string.action_continue; Step.GOAL -> R.string.onb_start_learning; else -> R.string.action_continue }),
                onClick = {
                    if (step == Step.GOAL) vm.completeOnboarding(courseId, native, if (knows) startLevel else 1, goal, name, why)
                    else if (question != null && step == Step.CHECK) answer(false)
                    else if (step == Step.LEVEL && !knows) step = Step.GOAL
                    else if (step == Step.LEVEL) { startLevel = 1; vm.preparePlacement(courseId, native); step = Step.CHECK }
                    else step = Step.entries[step.ordinal + 1]
                },
                enabled = step != Step.CHECK || vm.placement != null,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.semantics { heading() }, style = SoftType.title)
