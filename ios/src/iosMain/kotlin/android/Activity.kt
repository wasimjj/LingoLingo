package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResult
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.multilingo.app.Permissions
import kotlin.math.abs

/** What going back does on the open screens, the newest last. Each answers whether it did something. */
internal val backs = mutableListOf<() -> Boolean>()

internal fun goBack(): Boolean = backs.toList().asReversed().any { it() }

/** iPhones have no back button: [swipesBack] calls this. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val on by rememberUpdatedState(enabled)
    val run by rememberUpdatedState(onBack)
    DisposableEffect(Unit) {
        val back = { if (on) run(); on }
        backs += back
        onDispose { backs -= back }
    }
}

/**
 * Going back by swiping in from the edge where a line begins: the left, or the right in Urdu, Arabic and Persian.
 * shortcut: the screen slides once the swipe is long enough instead of following the finger; the navigation library can do that from 2.9.
 */
internal fun Modifier.swipesBack(rtl: Boolean) = pointerInput(rtl) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val edge = if (rtl) size.width - down.position.x else down.position.x
        if (edge > 24.dp.toPx()) return@awaitEachGesture
        var ours = false
        var done = false
        while (true) {
            val now = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            val moved = now.position - down.position
            val inward = if (rtl) -moved.x else moved.x
            if (!ours && moved.getDistance() > viewConfiguration.touchSlop) {
                if (inward <= abs(moved.y)) break // scrolling
                ours = true
            }
            if (ours) now.consume() // nothing under the finger is tapped or dragged
            if (!now.pressed) break
            if (ours && !done && inward > 56.dp.toPx()) { done = true; goBack() }
        }
    }
}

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
