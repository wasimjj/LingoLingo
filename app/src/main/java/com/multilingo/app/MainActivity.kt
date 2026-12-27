package com.multilingo.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.multilingo.app.i18n.AppLocale
import com.multilingo.app.ui.AppRoot
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.LoadState
import com.multilingo.app.ui.components.MessageState
import com.multilingo.app.ui.theme.LocalDarkTheme
import com.multilingo.app.ui.theme.SoftTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private val updates get() = (application as MultiLingoApp).container.updates

    /** Applies the saved interface language before any view or string is created. */
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(AppLocale.wrap(newBase))

    /** A new day changes what is due, today's XP and the streak. */
    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    override fun onStart() {
        super.onStart()
        updates.opened()
    }

    /** Nothing goes on talking after the app has left the screen. Turning the phone is not leaving. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) { vm.stopAudio(); updates.left() }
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
                    if (updates.needed) Box(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                        MessageState("⬆️", stringResource(R.string.update_title), stringResource(R.string.update_body),
                            action = stringResource(R.string.update_action), onAction = { updates.install(this@MainActivity) })
                    } else AppRoot(vm)
                }
            }
        }
    }
}
