package com.multilingo.app

import android.Manifest
import kotlin.concurrent.Volatile
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionRecordPermissionUndetermined
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Android's permission names, answered by iOS. The microphone needs two answers here: recording and speech recognition. */
object Permissions {
    /** iOS tells the state of notifications only by callback, so it is looked up whenever the app opens. */
    @Volatile private var notify = UNAuthorizationStatusNotDetermined
    private val center get() = UNUserNotificationCenter.currentNotificationCenter()
    private val mic get() = AVAudioSession.sharedInstance().recordPermission
    private val speech get() = SFSpeechRecognizer.authorizationStatus()

    fun refresh() = center.getNotificationSettingsWithCompletionHandler { s -> s?.let { notify = it.authorizationStatus } }

    fun granted(p: String) = if (p == Manifest.permission.POST_NOTIFICATIONS) notify == UNAuthorizationStatusAuthorized
        else mic == AVAudioSessionRecordPermissionGranted && speech == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized

    fun canAsk(p: String) = if (p == Manifest.permission.POST_NOTIFICATIONS) notify == UNAuthorizationStatusNotDetermined
        else mic == AVAudioSessionRecordPermissionUndetermined || mic == AVAudioSessionRecordPermissionGranted &&
            speech == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusNotDetermined

    fun ask(p: String, done: (Boolean) -> Unit) {
        fun answer(ok: Boolean) = dispatch_async(dispatch_get_main_queue()) { done(ok) }
        if (p == Manifest.permission.POST_NOTIFICATIONS) center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { ok, _ -> refresh(); answer(ok) }
        else AVAudioSession.sharedInstance().requestRecordPermission { ok ->
            if (ok) SFSpeechRecognizer.requestAuthorization { answer(granted(p)) } else answer(false)
        }
    }
}
