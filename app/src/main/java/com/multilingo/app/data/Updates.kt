package com.multilingo.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.appupdate.testing.FakeAppUpdateManager
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.multilingo.app.BuildConfig
import java.io.File

/**
 * Forced updates: once Google Play has a newer version, the app stays closed until it is installed. Play itself is asked, so no
 * server is needed. Without an answer (offline, or not installed from Play) the app opens as usual: lessons work offline.
 */
class Updates(private val context: Context) {
    var needed by mutableStateOf(false)
        private set
    private var leftAt: Long? = null

    // QA only (debug builds): when files/qa_update exists, a newer version is pretended.
    private val play = if (BuildConfig.DEBUG && File(context.filesDir, "qa_update").exists())
        FakeAppUpdateManager(context).apply { setUpdateAvailable(BuildConfig.VERSION_CODE + 1) }
    else AppUpdateManagerFactory.create(context)

    /** Asks at the start and after a longer absence, so a quick look at a message never closes a lesson. */
    fun opened() {
        if (!needed && !asksAgain(leftAt, SystemClock.elapsedRealtime())) return
        play.appUpdateInfo.addOnSuccessListener { needed = isNewer(it.updateAvailability()) }
    }

    fun left() { leftAt = SystemClock.elapsedRealtime() }

    /** Google Play's own full-screen update, or the app's store page when Play can't show that. */
    fun install(activity: Activity) {
        play.appUpdateInfo.addOnCompleteListener { t ->
            val options = AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE)
            val shown = runCatching { t.isSuccessful && t.result.isUpdateTypeAllowed(options) && play.startUpdateFlow(t.result, activity, options).let { true } }
            if (shown.getOrDefault(false)) return@addOnCompleteListener
            val page = "details?id=${context.packageName}"
            runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://$page"))) }
                .recoverCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/$page"))) }
        }
    }

    companion object {
        private const val LONG_ABSENCE_MS = 30 * 60_000L
        internal fun asksAgain(leftAt: Long?, now: Long) = leftAt == null || now - leftAt >= LONG_ABSENCE_MS
        /** An update that was started and then left counts too: it must be finished. */
        internal fun isNewer(availability: Int) =
            availability == UpdateAvailability.UPDATE_AVAILABLE || availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
    }
}
