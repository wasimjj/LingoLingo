package com.multilingo.app

import android.app.Activity
import android.app.Application
import com.multilingo.app.data.Analytics
import com.multilingo.app.data.PackRepository
import com.multilingo.app.data.PrefsTokenStore
import com.multilingo.app.data.ProfileStore
import com.multilingo.app.data.Updates
import com.multilingo.app.data.records.CachedRecordStore
import com.multilingo.app.data.records.ProgressRepo
import com.multilingo.app.data.records.RecordSync
import com.multilingo.app.data.records.SqliteRecordStore
import com.multilingo.app.net.ApiClient
import com.multilingo.app.net.CloudTransport
import com.multilingo.app.net.HttpTransport

/** The same parts as the Android app's container. */
class AppContainer(app: Application) {
    val packs = PackRepository(app)
    val profiles = ProfileStore(app)
    val records = CachedRecordStore(SqliteRecordStore(app))
    val repo = ProgressRepo(records)
    val tokens = PrefsTokenStore(app)
    val api = ApiClient(BuildConfig.API_BASE_URL, tokens,
        BuildConfig.firebase?.let { CloudTransport(it.getString("apiKey"), it.getString("projectId")) } ?: HttpTransport())
    val analytics = Analytics()
    val updates = Updates()
    val recordSync = RecordSync(api, records)
}

class MultiLingoApp : Application() { val container by lazy { AppContainer(this) } }
class MainActivity : Activity()
