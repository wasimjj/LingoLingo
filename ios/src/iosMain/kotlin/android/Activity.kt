package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.multilingo.app.Permissions

/** iPhones have no back button; every screen has its own. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {}

class Launcher<I>(val launch: (I) -> Unit) { fun launch(input: I) = launch.invoke(input) }

@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberLauncherForActivityResult(contract: ActivityResultContracts.RequestPermission, onResult: (Boolean) -> Unit): Launcher<String> {
    val done by rememberUpdatedState(onResult)
    return remember { Launcher { p -> Permissions.ask(p) { done(it) } } }
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberLauncherForActivityResult(contract: ActivityResultContracts.StartActivityForResult, onResult: (ActivityResult) -> Unit): Launcher<android.content.Intent> {
    val done by rememberUpdatedState(onResult)
    return remember { Launcher { done(ActivityResult(null)) } }
}
