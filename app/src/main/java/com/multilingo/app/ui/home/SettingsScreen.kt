package com.multilingo.app.ui.home

import com.multilingo.app.R
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.multilingo.app.i18n.plural
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.multilingo.app.audio.SpeechStatus
import com.multilingo.app.data.ThemeMode
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.CharacterAvatar
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.components.ButtonStyle
import com.multilingo.app.ui.components.SpeakerButton
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.components.Centered
import com.multilingo.app.ui.components.ChunkyButton
import com.multilingo.app.ui.components.GoalOptions
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.components.ToggleRow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val s = vm.profile.settings
    val context = LocalContext.current
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    // Sliders update a local value while dragging and save when released.
    var textScale by remember(s.textScale) { mutableFloatStateOf(s.textScale) }
    var rate by remember(s.speechRate) { mutableFloatStateOf(s.speechRate) }

    ScreenScaffold(stringResource(R.string.settings_title), onBack = onBack) {
        run {
            Section(stringResource(R.string.settings_goal)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoalOptions.forEach { (xp, label, _) ->
                        FilterChip(selected = s.dailyGoalXp == xp, onClick = { vm.updateSettings { it.copy(dailyGoalXp = xp) } }, label = { Text(stringResource(R.string.goal_option, stringResource(label), xp)) })
                    }
                }
            }

            Section(stringResource(R.string.settings_sound)) {
                ToggleRow(stringResource(R.string.settings_sfx), null, s.sound) { v -> vm.updateSettings { it.copy(sound = v) } }
                ToggleRow(stringResource(R.string.settings_haptics), stringResource(R.string.settings_haptics_sub), s.haptics) { v -> vm.updateSettings { it.copy(haptics = v) } }
                ToggleRow(stringResource(R.string.settings_listening), stringResource(R.string.settings_listening_sub), s.listeningExercises) { v -> vm.updateSettings { it.copy(listeningExercises = v) } }
                ToggleRow(stringResource(R.string.settings_autoplay), stringResource(R.string.settings_autoplay_sub), s.autoPlayAudio) { v -> vm.updateSettings { it.copy(autoPlayAudio = v) } }
                Text(stringResource(R.string.settings_rate, "%.1f".format(rate)), style = MaterialTheme.typography.titleMedium)
                val rateA11y = stringResource(R.string.a11y_times, "%.1f".format(rate))
                Slider(
                    value = rate, onValueChange = { rate = it }, valueRange = 0.5f..1.5f, steps = 9,
                    onValueChangeFinished = { vm.updateSettings { it.copy(speechRate = rate) }; vm.speak(vm.active?.course?.lessons?.firstOrNull()?.words?.firstOrNull()?.target ?: "") },
                    modifier = Modifier.semantics { stateDescription = rateA11y },
                )
                val statusText = when (vm.speaker.status) {
                    SpeechStatus.INITIALIZING -> stringResource(R.string.tts_starting)
                    SpeechStatus.READY -> stringResource(R.string.tts_ready, vm.active?.course?.title.orEmpty())
                    SpeechStatus.LANGUAGE_MISSING -> stringResource(R.string.tts_missing, vm.active?.course?.title.orEmpty())
                    SpeechStatus.UNAVAILABLE -> stringResource(R.string.tts_unavailable)
                }
                Text(statusText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (vm.speaker.status == SpeechStatus.LANGUAGE_MISSING || vm.speaker.status == SpeechStatus.UNAVAILABLE) {
                    OutlinedButton(onClick = {
                        try {
                            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: ActivityNotFoundException) { }
                    }) { Text(stringResource(R.string.tts_install)) }
                }
            }

            val voices = vm.voices
            if (voices.demo.isNotEmpty()) Section(stringResource(R.string.settings_voices)) {
                Text(stringResource(R.string.settings_voices_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(voices.demo, style = MaterialTheme.typography.bodyMedium)
                voices.all.values.forEach { v ->
                    val look = Cast.byId(v.character)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val soft = LocalSoft.current
                        if (look != null) CharacterAvatar(look, size = 44.dp, expression = Expression.HAPPY, ring = soft.line, background = soft.inset) else Buddy(Modifier.size(44.dp))
                        Text(look?.name ?: stringResource(R.string.kami_name), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        SpeakerButton({ vm.say(v.character, voices.demo) }, label = stringResource(R.string.a11y_hear, look?.name ?: stringResource(R.string.kami_name)))
                    }
                }
                Text(stringResource(R.string.settings_voices_ai), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Section(stringResource(R.string.settings_display)) {
                Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = s.theme == mode,
                            onClick = { vm.updateSettings { it.copy(theme = mode) } },
                            label = { Text(stringResource(when (mode) { ThemeMode.SYSTEM -> R.string.theme_system; ThemeMode.LIGHT -> R.string.theme_light; ThemeMode.DARK -> R.string.theme_dark })) },
                        )
                    }
                }
                Text(stringResource(R.string.settings_text_size, (textScale * 100).toInt()), style = MaterialTheme.typography.titleMedium)
                val scaleA11y = (textScale * 100).toInt().let { plural(R.plurals.a11y_percent, it, it) }
                Slider(
                    value = textScale, onValueChange = { textScale = it }, valueRange = 0.85f..1.5f, steps = 12,
                    onValueChangeFinished = { vm.updateSettings { it.copy(textScale = textScale) } },
                    modifier = Modifier.semantics { stateDescription = scaleA11y },
                )
                ToggleRow(stringResource(R.string.settings_contrast), stringResource(R.string.settings_contrast_sub), s.highContrast) { v -> vm.updateSettings { it.copy(highContrast = v) } }
                ToggleRow(stringResource(R.string.settings_motion), stringResource(R.string.settings_motion_sub), s.reduceMotion) { v -> vm.updateSettings { it.copy(reduceMotion = v) } }
            }

            Section(stringResource(R.string.settings_about)) {
                Text(
                    stringResource(R.string.settings_about_body),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ChunkyButton(stringResource(R.string.settings_reset), { confirmReset = true }, Modifier.fillMaxWidth(), style = ButtonStyle.DANGER)
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_body)) },
            confirmButton = { TextButton(onClick = { confirmReset = false; vm.resetProgress() }) { Text(stringResource(R.string.settings_reset_confirm), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel)) } },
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
