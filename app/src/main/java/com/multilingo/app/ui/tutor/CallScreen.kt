package com.multilingo.app.ui.tutor

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.audio.SpeechInput
import com.multilingo.app.audio.SpeechProblem
import com.multilingo.app.audio.SpeechSupport
import com.multilingo.app.i18n.resolve
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.AnimatedStickman
import com.multilingo.app.ui.characters.Buddy
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.components.ScreenScaffold
import com.multilingo.app.ui.lesson.problemText
import com.multilingo.app.ui.scenario.Trouble
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/**
 * A voice call with the AI tutor of the chosen mode: tap to talk, the phone's offline recognizer writes it down, the tutor's
 * short reply is read aloud with subtitles. The call adds to the chat, so its corrections are there after hanging up.
 * The phone's own voice speaks for now; nothing of the learner's voice leaves the phone, only the words recognized.
 */
@Composable
fun CallScreen(vm: AppViewModel, onEnd: () -> Unit) {
    val context = LocalContext.current
    val c = LocalSoft.current
    val mode = MODES.firstOrNull { it.id == vm.tutorMode } ?: MODES.first()
    val locale = vm.activeLocale
    val language = vm.active?.let { a -> vm.registry[a.target]?.displayName(vm.profile.languages.ui) } ?: locale
    val input = remember { SpeechInput(context) }
    var support by remember { mutableStateOf<SpeechSupport?>(null) }
    var checks by remember { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(micGranted(context)) }
    var listening by remember { mutableStateOf(false) }
    var soFar by remember { mutableStateOf("") }
    var said by rememberSaveable { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<SpeechProblem?>(null) }
    var subtitles by rememberSaveable { mutableStateOf(true) }
    val start = rememberSaveable { vm.tutorLines.size } // what the call adds comes after this
    val last = vm.tutorLines.drop(start).lastOrNull { !it.fromLearner }
    val talking = vm.speaker.speaking
    val thinking = vm.aiBusy

    LaunchedEffect(locale, checks) { input.check(locale) { support = it } }
    DisposableEffect(input) { onDispose { input.release(); vm.stopAudio() } }
    // Each new reply is said once, as it arrives.
    LaunchedEffect(last) { last?.takeIf { !it.error }?.let { vm.speakTutor(it.text) } }

    fun listen() {
        vm.stopAudio() // the tutor stops when the learner speaks: the microphone never hears the phone
        problem = null; soFar = ""; listening = true
        input.listen(locale, {}, partialText = { soFar = it }) { text, p ->
            listening = false; soFar = ""
            if (text.isNullOrBlank()) problem = p else { said = text; vm.sendTutor(text, spoken = true) }
        }
    }
    val askMic = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok; if (ok) listen()
    }

    ScreenScaffold(stringResource(R.string.call_title), onBack = onEnd, scroll = false) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text(mode.host?.let(Cast::byId)?.name ?: stringResource(R.string.kami_name), style = SoftType.heading, color = c.text)
                SoftTag(stringResource(R.string.tag_ai))
            }
            Caller(mode, talking, thinking)
            val state = when {
                listening -> stringResource(R.string.call_listening)
                thinking -> stringResource(R.string.call_thinking)
                talking -> stringResource(R.string.call_speaking)
                last == null -> stringResource(R.string.call_start, language)
                else -> stringResource(R.string.call_your_turn)
            }
            Text(state, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = SoftType.strong, color = if (listening) c.accent else c.muted, textAlign = TextAlign.Center)
            if (subtitles) {
                (if (listening) soFar.takeIf { it.isNotBlank() } else said)?.let { Muted(stringResource(R.string.call_you, it)) }
                last?.let { l -> if (l.error) Trouble(l.notice?.resolve() ?: l.text) else SoftCard(Modifier.fillMaxWidth()) { Text(l.text, style = SoftType.body, color = c.text) } }
            }
            problem?.let { Muted(stringResource(problemText(it), language)) }
        }
        Column(Modifier.padding(vertical = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                support == null -> Muted(stringResource(R.string.speak_checking))
                support != SpeechSupport.READY -> Muted(stringResource(R.string.call_no_recognizer, language), Modifier.fillMaxWidth())
                !granted -> SoftButton(stringResource(R.string.speak_mic_allow), { askMic.launch(android.Manifest.permission.RECORD_AUDIO) }, Modifier.fillMaxWidth())
                else -> TalkButton(listening, enabled = !thinking) { if (listening) input.stop() else listen() }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                QuietButton(stringResource(if (subtitles) R.string.call_subtitles_hide else R.string.call_subtitles_show), { subtitles = !subtitles })
                QuietButton(stringResource(R.string.call_end), onEnd)
            }
        }
    }
}

/** The person on the call: breathes while listening, wonders while the reply is coming, and a soft ring pulses while they talk. */
@Composable
private fun Caller(mode: Mode, talking: Boolean, thinking: Boolean) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    val pulse by rememberInfiniteTransition(label = "talk").animateFloat(1f, 1.06f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "ring")
    Box(Modifier.size(200.dp).scale(if (talking && !reduce) pulse else 1f).clip(CircleShape).background(c.inset)
        .border(if (talking) 4.dp else 1.dp, if (talking) c.accent else c.line, CircleShape), contentAlignment = Alignment.Center) {
        val look = mode.host?.let(Cast::byId)
        if (look == null) Buddy(Modifier.size(150.dp), if (thinking) BuddyMood.CURIOUS else BuddyMood.HAPPY, if (thinking) BuddyAnim.THINK else BuddyAnim.IDLE, playing = !reduce)
        else AnimatedStickman(look, if (thinking) Motion.THINK else Motion.IDLE, Modifier.size(130.dp, 180.dp), if (thinking) Expression.THINKING else Expression.HAPPY)
    }
}

/** The one big button: tap to talk, tap again to finish early. */
@Composable
private fun TalkButton(listening: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = LocalSoft.current
    val label = stringResource(if (listening) R.string.call_stop_talking else R.string.call_talk)
    Box(Modifier.heightIn(min = 72.dp).fillMaxWidth().clip(CircleShape).background(if (!enabled) c.inset else if (listening) c.accentSoft else c.accent)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(label, style = SoftType.strong, color = if (!enabled) c.muted else if (listening) c.onAccentSoft else c.onAccent)
    }
}

private fun micGranted(context: android.content.Context) =
    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
