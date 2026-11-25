package com.multilingo.app.ui.home

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.multilingo.app.audio.SpeechStatus
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.onboarding.GoalOptions
import com.multilingo.app.ui.onboarding.ToggleRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(vm: AppViewModel) {
    val s = vm.profile.settings
    val context = LocalContext.current
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    // Sliders update a local value while dragging and save when released.
    var textScale by remember(s.textScale) { mutableFloatStateOf(s.textScale) }
    var rate by remember(s.speechRate) { mutableFloatStateOf(s.speechRate) }

    Centered {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Section("Profile") {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40); vm.setName(name) },
                    label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${vm.profile.totalXp} XP total · ${vm.displayedStreak} day streak",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("Account & sync") { AccountSection(vm) }

            Section("Daily goal") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalOptions.forEach { (xp, label, _) ->
                        FilterChip(selected = s.dailyGoalXp == xp, onClick = { vm.updateSettings { it.copy(dailyGoalXp = xp) } }, label = { Text("$label · $xp XP") })
                    }
                }
            }

            Section("Sound and speech") {
                ToggleRow("Sound effects", null, s.sound) { v -> vm.updateSettings { it.copy(sound = v) } }
                ToggleRow("Haptic feedback", "Vibrate on right and wrong answers", s.haptics) { v -> vm.updateSettings { it.copy(haptics = v) } }
                ToggleRow("Listening exercises", "Tap-what-you-hear exercises", s.listeningExercises) { v -> vm.updateSettings { it.copy(listeningExercises = v) } }
                ToggleRow("Play audio automatically", "Speak prompts when they appear", s.autoPlayAudio) { v -> vm.updateSettings { it.copy(autoPlayAudio = v) } }
                Text("Speech rate: ${"%.1f".format(rate)}×", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = rate, onValueChange = { rate = it }, valueRange = 0.5f..1.5f, steps = 9,
                    onValueChangeFinished = { vm.updateSettings { it.copy(speechRate = rate) }; vm.speak(vm.activeCourse?.lessons?.firstOrNull()?.words?.firstOrNull()?.target ?: "") },
                    modifier = Modifier.semantics { stateDescription = "${"%.1f".format(rate)} times" },
                )
                val statusText = when (vm.speaker.status) {
                    SpeechStatus.INITIALIZING -> "Starting the speech engine…"
                    SpeechStatus.READY -> "A voice is available for ${vm.activeCourse?.title}."
                    SpeechStatus.LANGUAGE_MISSING -> "No ${vm.activeCourse?.title} voice is installed. Listening exercises are skipped."
                    SpeechStatus.UNAVAILABLE -> "Text-to-speech isn't available on this device. Listening exercises are skipped."
                }
                Text(statusText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (vm.speaker.status == SpeechStatus.LANGUAGE_MISSING || vm.speaker.status == SpeechStatus.UNAVAILABLE) {
                    OutlinedButton(onClick = {
                        try {
                            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: ActivityNotFoundException) { }
                    }) { Text("Install voice data") }
                }
            }

            Section("Display and accessibility") {
                Text("Theme", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = s.theme == mode,
                            onClick = { vm.updateSettings { it.copy(theme = mode) } },
                            label = { Text(mode.name.lowercase().replaceFirstChar { c -> c.uppercase() }) },
                        )
                    }
                }
                Text("Text size: ${(textScale * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = textScale, onValueChange = { textScale = it }, valueRange = 0.85f..1.5f, steps = 12,
                    onValueChangeFinished = { vm.updateSettings { it.copy(textScale = textScale) } },
                    modifier = Modifier.semantics { stateDescription = "${(textScale * 100).toInt()} percent" },
                )
                ToggleRow("High contrast", "Stronger colors and outlines", s.highContrast) { v -> vm.updateSettings { it.copy(highContrast = v) } }
                ToggleRow("Reduce motion", "Turn off non-essential animation", s.reduceMotion) { v -> vm.updateSettings { it.copy(reduceMotion = v) } }
            }

            Section("About") {
                Text(
                    "All lessons and progress are kept on this device and work without an internet connection. " +
                        "An account is optional and only used to back up and sync progress. " +
                        "Audio comes from your device's text-to-speech voices.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChunkyButton("Reset all progress", { confirmReset = true }, Modifier.fillMaxWidth(), style = ButtonStyle.DANGER)
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all progress?") },
            text = { Text("This deletes your XP, streak, mistakes and lesson progress for every course. It can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmReset = false; vm.resetProgress() }) { Text("Reset", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}
