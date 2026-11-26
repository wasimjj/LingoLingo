package com.multilingo.app.ui.onboarding

import com.multilingo.app.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.GoalOptions
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.components.ProgressBar

private enum class Step { WELCOME, LEARN, NATIVE, LEVEL, GOAL }

/**
 * Welcome → learning language → native language → starting level → daily goal.
 * Every course/explanation-language combination comes from the content index, so new languages
 * appear here without code changes.
 */
@Composable
fun OnboardingFlow(vm: AppViewModel) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var courseId by rememberSaveable { mutableStateOf(vm.courses.firstOrNull { it.id == "fr" }?.id ?: vm.courses.first().id) }
    var native by rememberSaveable { mutableStateOf(vm.profile.languages.native) }
    var startLevel by rememberSaveable { mutableIntStateOf(1) }
    var goal by rememberSaveable { mutableIntStateOf(vm.profile.settings.dailyGoalXp) }
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    val course = vm.courses.first { it.id == courseId }
    val back = { step = Step.entries[maxOf(0, step.ordinal - 1)] }
    BackHandler(enabled = step != Step.WELCOME) { back() }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        if (step != Step.WELCOME) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
                ProgressBar(step.ordinal / (Step.entries.size - 1f), Modifier.weight(1f).padding(end = 16.dp))
            }
        }
        Centered(Modifier.weight(1f)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    Step.WELCOME -> {
                        Spacer(Modifier.height(48.dp))
                        Text("💬", style = MaterialTheme.typography.displayLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.CenterHorizontally).semantics { heading() })
                        Text(stringResource(R.string.onb_pitch),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Step.LEARN -> {
                        Heading(stringResource(R.string.onb_learn_title))
                        vm.courses.forEach { c ->
                            val lang = vm.registry[c.target]
                            OptionCard(if (c.id == courseId) OptionState.SELECTED else OptionState.IDLE, { courseId = c.id }) {
                                Column {
                                    Text(lang?.displayName(vm.profile.languages.ui) ?: c.target, style = MaterialTheme.typography.titleLarge)
                                    Text(plural(R.plurals.onb_levels, c.levels.size, lang?.nativeName ?: "", c.levels.size),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Step.NATIVE -> {
                        Heading(stringResource(R.string.onb_native_title))
                        Text(stringResource(R.string.onb_native_body),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        vm.registry.all.filter { it.code != course.target }.forEach { lang ->
                            val explained = lang.code in course.explainLangs
                            OptionCard(if (lang.code == native) OptionState.SELECTED else OptionState.IDLE, { native = lang.code }) {
                                Column {
                                    Text(lang.nativeName, style = MaterialTheme.typography.titleLarge)
                                    Text(stringResource(if (explained) R.string.onb_explained else R.string.onb_later, lang.displayName(vm.profile.languages.ui)),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    Step.LEVEL -> {
                        Heading(stringResource(R.string.onb_level_title))
                        Text(stringResource(R.string.onb_level_body),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        course.levels.forEach { n ->
                            val label = if (n == 1) stringResource(R.string.onb_new) else stringResource(R.string.onb_start_at, n)
                            val sub = stringResource(if (n == 1) R.string.onb_new_sub else R.string.onb_start_at_sub)
                            OptionCard(if (n == startLevel) OptionState.SELECTED else OptionState.IDLE, { startLevel = n }) {
                                Column { Text(label, style = MaterialTheme.typography.titleLarge); Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                    Step.GOAL -> {
                        Heading(stringResource(R.string.onb_goal_title))
                        GoalOptions.forEach { (xp, label, sub) ->
                            OptionCard(if (xp == goal) OptionState.SELECTED else OptionState.IDLE, { goal = xp }) {
                                Column { Text(stringResource(R.string.goal_option, stringResource(label), xp), style = MaterialTheme.typography.titleLarge); Text(stringResource(sub), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                        OutlinedTextField(name, { name = it.take(40) }, label = { Text(stringResource(R.string.onb_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        Centered {
            ChunkyButton(
                stringResource(when (step) { Step.WELCOME -> R.string.onb_get_started; Step.GOAL -> R.string.onb_start_learning; else -> R.string.action_continue }),
                onClick = {
                    if (step == Step.GOAL) vm.completeOnboarding(courseId, native, startLevel, goal, name)
                    else step = Step.entries[step.ordinal + 1]
                },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
