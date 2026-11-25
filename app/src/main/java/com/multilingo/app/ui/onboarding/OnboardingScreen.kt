package com.multilingo.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.OptionCard
import com.multilingo.app.ui.components.OptionState
import com.multilingo.app.ui.components.ProgressBar

private enum class Step { WELCOME, COURSE, LEVEL, GOAL, COMFORT, READY }

val GoalOptions = listOf(
    Triple(10, "Casual", "About 5 min a day"),
    Triple(20, "Regular", "About 10 min a day"),
    Triple(30, "Serious", "About 15 min a day"),
    Triple(50, "Intense", "About 25 min a day"),
)

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var courseId by rememberSaveable { mutableStateOf(vm.courses.first().id) }
    var startUnit by rememberSaveable { mutableIntStateOf(0) }
    var goal by rememberSaveable { mutableIntStateOf(vm.profile.settings.dailyGoalXp) }
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    var textScale by rememberSaveable { mutableFloatStateOf(vm.profile.settings.textScale) }
    var listening by rememberSaveable { mutableStateOf(vm.profile.settings.listeningExercises) }
    var sound by rememberSaveable { mutableStateOf(vm.profile.settings.sound) }
    var reduceMotion by rememberSaveable { mutableStateOf(vm.profile.settings.reduceMotion) }

    BackHandler(enabled = step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }
    val course = vm.courses.first { it.id == courseId }

    fun finish(startNow: Boolean) {
        vm.setName(name.trim())
        vm.completeOnboarding(
            courseId = courseId,
            startUnit = startUnit,
            settings = vm.profile.settings.copy(
                dailyGoalXp = goal, textScale = textScale, listeningExercises = listening, sound = sound, reduceMotion = reduceMotion,
            ),
            startNow = startNow,
        )
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        if (step != Step.WELCOME) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { step = Step.entries[step.ordinal - 1] }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                ProgressBar(step.ordinal / (Step.entries.size - 1f), Modifier.weight(1f).padding(end = 16.dp), color = MaterialTheme.colorScheme.primary)
            }
        }
        Centered(Modifier.weight(1f)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (step) {
                    Step.WELCOME -> {
                        Spacer(Modifier.height(48.dp))
                        Image(
                            painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                            modifier = Modifier.size(160.dp).clip(RoundedCornerShape(40.dp))
                                .background(MaterialTheme.colorScheme.primary).align(Alignment.CenterHorizontally),
                        )
                        Text("MultiLingo", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center)
                        Text("Short, playful lessons that work offline. Build a daily habit, one sentence at a time.",
                            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    Step.COURSE -> {
                        Heading("What do you want to learn?")
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            vm.courses.forEach { c ->
                                ChoiceRow(
                                    selected = c.id == courseId,
                                    leading = c.flag,
                                    title = c.title,
                                    subtitle = "${c.nativeTitle} · ${c.units.size} units · ${c.lessons.size} lessons",
                                ) { courseId = c.id; startUnit = 0 }
                            }
                        }
                    }
                    Step.LEVEL -> {
                        Heading("How much ${course.title} do you know?")
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ChoiceRow(startUnit == 0, "🌱", "I'm new", "Start from the very first lesson") { startUnit = 0 }
                            if (course.units.size > 1) {
                                ChoiceRow(startUnit == 1, "🌿", "I know some basics", "Open unit 2: ${course.units[1].title}. Earlier units stay open for review.") { startUnit = 1 }
                            }
                        }
                    }
                    Step.GOAL -> {
                        Heading("Pick a daily goal")
                        Text("Lessons earn about 10–15 XP each. You can change this later.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            GoalOptions.forEach { (xp, label, time) ->
                                ChoiceRow(goal == xp, "$xp", label, "$time · $xp XP") { goal = xp }
                            }
                        }
                    }
                    Step.COMFORT -> {
                        Heading("Make it comfortable")
                        Text("Text size", style = MaterialTheme.typography.titleMedium)
                        Slider(value = textScale, onValueChange = { textScale = it }, valueRange = 0.85f..1.5f, steps = 4)
                        Text("Hola, ¿cómo estás?", fontSize = MaterialTheme.typography.bodyLarge.fontSize * textScale)
                        ToggleRow("Listening exercises", "Uses your device's text-to-speech voice", listening) { listening = it }
                        ToggleRow("Sound effects", null, sound) { sound = it }
                        ToggleRow("Reduce motion", "Fewer animations", reduceMotion) { reduceMotion = it }
                        OutlinedTextField(name, { name = it.take(40) }, label = { Text("Your name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    Step.READY -> {
                        Spacer(Modifier.height(32.dp))
                        Text(course.flag, style = MaterialTheme.typography.displayLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                        Heading("You're all set!")
                        Text(
                            "Your ${course.title} path is ready. Daily goal: $goal XP. Everything is stored on this device and works without internet.",
                            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        Centered {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (step) {
                    Step.READY -> {
                        ChunkyButton("Start first lesson", { finish(startNow = true) }, Modifier.fillMaxWidth())
                        ChunkyButton("Explore first", { finish(startNow = false) }, Modifier.fillMaxWidth(), style = ButtonStyle.OUTLINE)
                    }
                    else -> ChunkyButton(if (step == Step.WELCOME) "Get started" else "Continue", { step = Step.entries[step.ordinal + 1] }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center)
}

@Composable
private fun ChoiceRow(selected: Boolean, leading: String, title: String, subtitle: String, onClick: () -> Unit) {
    OptionCard(
        state = if (selected) OptionState.SELECTED else OptionState.IDLE,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
        role = Role.RadioButton,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(leading, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(end = 16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is one toggle for TalkBack and has a large touch target.
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
