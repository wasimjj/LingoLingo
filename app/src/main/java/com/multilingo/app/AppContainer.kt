package com.multilingo.app

import android.app.Application
import com.google.firebase.FirebaseApp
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

/** Manual dependency container: one instance per process, created by [MultiLingoApp]. */
class AppContainer(app: Application) {
    val packs = PackRepository(app)
    /** M1 profile document: read once for migration and as a backup; no longer written. */
    val profiles = ProfileStore(app)
    val records = CachedRecordStore(SqliteRecordStore(app))
    val repo = ProgressRepo(records)
    val tokens = PrefsTokenStore(app)
    val api = ApiClient(BuildConfig.API_BASE_URL, tokens,
        if (BuildConfig.API_BASE_URL == CloudTransport.BASE) FirebaseApp.getInstance().options.let { CloudTransport(it.apiKey, it.projectId!!) } else HttpTransport())
    val analytics = Analytics(app)
    val updates = Updates(app)
    val recordSync = RecordSync(api, records)
}

class MultiLingoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
