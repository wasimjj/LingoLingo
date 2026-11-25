package com.multilingo.app

import android.app.Application
import com.multilingo.app.data.ContentRepository
import com.multilingo.app.data.PrefsTokenStore
import com.multilingo.app.data.ProfileStore
import com.multilingo.app.data.ProgressSync
import com.multilingo.app.net.ApiClient

/** Manual dependency container: one instance per process, created by [MultiLingoApp]. */
class AppContainer(app: Application) {
    val content = ContentRepository(app)
    val profiles = ProfileStore(app)
    val tokens = PrefsTokenStore(app)
    val api = ApiClient(BuildConfig.API_BASE_URL, tokens)
    val sync = ProgressSync(api)
}

class MultiLingoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
