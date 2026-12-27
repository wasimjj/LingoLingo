package com.multilingo.app.data

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.multilingo.app.BuildConfig

/** Usage statistics (Firebase). Collects nothing until the learner says yes; absent in builds without google-services.json. */
class Analytics(context: Context) {
    val available = BuildConfig.ANALYTICS
    private val firebase by lazy { if (available) FirebaseAnalytics.getInstance(context) else null }
    @Volatile private var allowed = false

    fun allow(yes: Boolean) {
        if (allowed && !yes) firebase?.resetAnalyticsData() // the answer was taken back: forget this phone's statistics id too
        allowed = yes
        firebase?.setAnalyticsCollectionEnabled(yes)
    }

    /** Only content ids and numbers: never a name, an email address or anything the learner typed or said. */
    fun send(event: String, data: Map<String, Any>) {
        if (allowed) firebase?.logEvent(event, Bundle().apply { data.forEach { (k, v) -> if (v is Number) putLong(k, v.toLong()) else putString(k, v.toString()) } })
    }
}
