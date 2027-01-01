package com.multilingo.app

import androidx.activity.compose.swipesBack
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ExperimentalComposeApi
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.AccessibilitySyncOptions
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.multilingo.app.i18n.AppLocale
import com.multilingo.app.i18n.Texts
import com.multilingo.app.notify.OfferWorker
import com.multilingo.app.ui.AppRoot
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.LoadState
import com.multilingo.app.ui.components.MessageState
import com.multilingo.app.ui.theme.SoftTheme
import java.util.Locale
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

private val app by lazy { MultiLingoApp() }
private val screen by lazy { MainActivity() }
private val vm by lazy { AppViewModel(app) }

private fun apply(tag: String) { Locale.setDefault(Locale.forLanguageTag(tag)); Texts.use(tag) }

@OptIn(ExperimentalComposeApi::class)
/** The iOS counterpart of Android's MainActivity. */
fun MainViewController(): UIViewController {
    apply(AppLocale.effective(AppLocale.stored(app) ?: "en"))
    Permissions.refresh()
    // The walk-through test (ios/UITests) reads the screens as VoiceOver does; otherwise that costs time only when VoiceOver is on.
    val arguments = NSProcessInfo.processInfo.arguments.map { it.toString() }
    val walk = "-walk" in arguments
    // "-walk -lang=ur" shows the draft Urdu texts, to test right to left. Nothing is saved.
    val shown = if (walk) arguments.firstOrNull { it.startsWith("-lang=") }?.substringAfter("=") else null
    return ComposeUIViewController({ if (walk) accessibilitySyncOptions = AccessibilitySyncOptions.Always(null) }) {
        val ui = vm.profile.languages.ui
        val tag = shown ?: AppLocale.effective(if (vm.loadState is LoadState.Loading) AppLocale.stored(app) ?: "en" else ui.also { AppLocale.save(app, it) })
        apply(tag)
        val owner = LocalLifecycleOwner.current
        DisposableEffect(owner) {
            val o = LifecycleEventObserver { _, e ->
                when (e) {
                    Lifecycle.Event.ON_START -> { Permissions.refresh(); OfferWorker.opened(app, app.container); app.container.updates.opened() }
                    Lifecycle.Event.ON_RESUME -> vm.refresh()
                    Lifecycle.Event.ON_STOP -> { vm.stopAudio(); app.container.updates.left(); OfferWorker.left(app, app.container) }
                    else -> {}
                }
            }
            owner.lifecycle.addObserver(o)
            onDispose { owner.lifecycle.removeObserver(o) }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalContext provides screen,
                LocalConfiguration provides Configuration(maxWidth.value.toInt(), maxHeight.value.toInt()),
                LocalLayoutDirection provides if (tag in listOf("ur", "ar", "fa")) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                key(tag) {
                    SoftTheme(vm.profile.settings) {
                        Surface(Modifier.fillMaxSize().swipesBack(LocalLayoutDirection.current == LayoutDirection.Rtl), color = MaterialTheme.colorScheme.background) {
                            val updates = app.container.updates
                            if (updates.needed) Box(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
                                MessageState("⬆️", stringResource(R.string.update_title), stringResource(R.string.update_body),
                                    action = stringResource(R.string.update_action), onAction = { updates.install() })
                            } else AppRoot(vm)
                        }
                    }
                }
            }
        }
    }
}
