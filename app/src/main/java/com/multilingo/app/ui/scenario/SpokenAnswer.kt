package com.multilingo.app.ui.scenario

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multilingo.app.R
import com.multilingo.app.audio.SpeechInput
import com.multilingo.app.audio.SpeechProblem
import com.multilingo.app.audio.SpeechSupport
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.lesson.SpeakNote
import com.multilingo.app.ui.lesson.problemText
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftIconButton

/**
 * Answering by voice: the words go into the answer field as they are heard, and the learner sends them, so a word the phone misheard
 * can be corrected or said again first. [content] gets the microphone button and what the field should say while listening. Above it
 * appears what is missing (permission, the phone's offline model), only after the button was tapped.
 */
@Composable
internal fun SpokenAnswer(vm: AppViewModel, onText: (String) -> Unit, enabled: Boolean, content: @Composable (mic: @Composable () -> Unit, listening: String?) -> Unit) {
    val context = LocalContext.current
    val locale = vm.activeLocale
    val language = vm.active?.let { a -> vm.registry[a.target]?.displayName(vm.profile.languages.ui) } ?: locale
    val speech = remember { SpeechInput(context) }
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    var support by remember(locale) { mutableStateOf<SpeechSupport?>(null) }
    var checks by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf(false) } // tapped while speech was not ready: say what is missing
    var problem by remember { mutableStateOf<SpeechProblem?>(null) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { checks++; if (allowed()) refused = false }
            if (e == Lifecycle.Event.ON_STOP) speech.stop()
        }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); speech.release() }
    }
    LaunchedEffect(locale, checks) { speech.check(locale) { support = if (it == SpeechSupport.DOWNLOAD && downloading) SpeechSupport.DOWNLOADING else it } }

    fun listen() {
        vm.stopAudio() // the microphone never hears the other person
        problem = null; asked = false; ready = false; listening = true; onText("")
        speech.listen(locale, {}, ready = { ready = true }, partialText = onText) { text, p ->
            listening = false
            if (text.isNullOrBlank()) { problem = p; if (p == SpeechProblem.NO_LANGUAGE) checks++ } else onText(text)
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        // After a second refusal Android no longer asks: only its Settings can change it.
        refused = !ok && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == false
        if (ok) listen()
    }
    // Phones without an offline recognizer (Android before 13): the phone's own speech window.
    val dialog = remember(locale) {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale)
    }
    val window = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    fun tap() = when {
        listening -> speech.stop()
        support == SpeechSupport.DIALOG -> if (dialog.resolveActivity(context.packageManager) == null) asked = true else { vm.stopAudio(); window.launch(dialog) }
        support != SpeechSupport.READY -> asked = true
        allowed() -> listen()
        refused -> asked = true
        else -> permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    when {
        listening -> {}
        refused -> SpeakNote(stringResource(R.string.speak_mic_off_title), stringResource(R.string.talk_mic_off_body)) {
            SoftButton(stringResource(R.string.speak_open_settings), {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }, Modifier.fillMaxWidth())
        }
        asked && (support == SpeechSupport.DOWNLOAD || support == SpeechSupport.DOWNLOADING) -> SpeakNote(
            stringResource(R.string.speak_model_title, language),
            stringResource(if (support == SpeechSupport.DOWNLOADING) R.string.speak_model_pending else R.string.speak_model_body, language),
        ) {
            if (support == SpeechSupport.DOWNLOAD) SoftButton(stringResource(R.string.speak_model_download, language), {
                downloading = true; support = SpeechSupport.DOWNLOADING; speech.download(locale) { downloading = false; checks++ }
            }, Modifier.fillMaxWidth())
            else QuietButton(stringResource(R.string.speak_try_again), { checks++ }, Modifier.fillMaxWidth())
        }
        asked && support == SpeechSupport.DIALOG -> Muted(stringResource(R.string.talk_no_recognizer, language))
        asked && support == null -> Muted(stringResource(R.string.speak_checking))
        else -> problem?.let { Muted(stringResource(problemText(it), language), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    content({
        SoftIconButton(painterResource(if (listening) R.drawable.ic_check else R.drawable.ic_mic), stringResource(if (listening) R.string.speak_stop else R.string.call_talk),
            ::tap, size = 52.dp, filled = listening, enabled = enabled)
    }, if (!listening) null else stringResource(if (ready) R.string.speak_listening else R.string.speak_get_ready))
}
