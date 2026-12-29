package com.multilingo.app.data

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.FirebaseAnalytics.ConsentStatus
import com.google.firebase.analytics.FirebaseAnalytics.ConsentType
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.multilingo.app.BuildConfig

/** Usage statistics and crash reports (Firebase). Collects nothing until the learner says yes; absent in builds without google-services.json. */
class Analytics(context: Context) {
    val available = BuildConfig.ANALYTICS
    private val firebase by lazy { if (available) FirebaseAnalytics.getInstance(context) else null }
    @Volatile private var allowed = false

    /** [crashes]: false for a "yes" given before the question mentioned crash reports. */
    fun allow(yes: Boolean, crashes: Boolean = yes) {
        val takenBack = allowed && !yes
        allowed = yes
        // Google asks for the answer itself in Europe: statistics yes, ads never. Not sent for a "no": denied consent makes Google
        // send anonymous signals instead of nothing, while collection switched off sends nothing.
        if (yes) firebase?.setConsent(ConsentType.entries.associateWith {
            if (it == ConsentType.ANALYTICS_STORAGE) ConsentStatus.GRANTED else ConsentStatus.DENIED
        })
        firebase?.setAnalyticsCollectionEnabled(yes)
        if (available) FirebaseCrashlytics.getInstance().run { setCrashlyticsCollectionEnabled(crashes); if (!crashes) deleteUnsentReports() }
        if (takenBack) firebase?.resetAnalyticsData() // forget this phone's statistics id too; after switching off, or it sends a last message
    }

    /** Only content ids and numbers: never a name, an email address or anything the learner typed or said. */
    fun send(event: String, data: Map<String, Any>) {
        if (allowed) firebase?.logEvent(event, Bundle().apply { data.forEach { (k, v) -> if (v is Number) putLong(k, v.toLong()) else putString(k, v.toString()) } })
    }
}
