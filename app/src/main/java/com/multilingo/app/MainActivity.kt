package com.multilingo.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.multilingo.app.i18n.AppLocale
import com.multilingo.app.ui.AppRoot
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.LoadState
import com.multilingo.app.ui.theme.LocalDarkTheme
import com.multilingo.app.ui.theme.SoftTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** Applies the saved interface language before any view or string is created. */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase))

    /** A new day changes what is due, today's XP and the streak. */
    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    /** Nothing goes on talking after the app has left the screen. Turning the phone is not leaving. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) vm.stopAudio()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Once the profile is loaded, mirror its interface language; recreate if the applied locale changed.
            // The view model survives recreation, so progress and the open course are untouched.
            val uiLang = vm.profile.languages.ui
            val loaded = vm.loadState !is LoadState.Loading
            LaunchedEffect(uiLang, loaded) {
                if (loaded && AppLocale.save(this@MainActivity, uiLang)) recreate()
            }
            SoftTheme(vm.profile.settings) {
                // Clock and battery follow the app's theme, which can differ from the phone's.
                val dark = LocalDarkTheme.current
                LaunchedEffect(dark) {
                    val t = android.graphics.Color.TRANSPARENT
                    val bars = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                    enableEdgeToEdge(bars, bars)
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot(vm)
                }
            }
        }
    }
}
