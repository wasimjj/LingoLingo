package com.multilingo.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.multilingo.app.ui.components.LoadingState
import com.multilingo.app.ui.components.MessageState
import com.multilingo.app.ui.home.HomeScreen
import com.multilingo.app.ui.lesson.LessonScreen
import com.multilingo.app.ui.lesson.ResultScreen
import com.multilingo.app.ui.onboarding.OnboardingScreen
import com.multilingo.app.ui.theme.LocalReduceMotion

@Composable
fun AppRoot(vm: AppViewModel) {
    when (val state = vm.loadState) {
        LoadState.Loading -> LoadingState()
        is LoadState.Error -> Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            MessageState(
                emoji = "📦",
                title = "Lessons couldn't load",
                body = state.message,
                action = "Try again",
                onAction = vm::load,
            )
        }
        LoadState.Ready -> {
            val reduce = LocalReduceMotion.current
            // Animate between top-level destinations by route type only, so lesson turns don't re-trigger it.
            AnimatedContent(
                targetState = vm.route,
                contentKey = { it::class },
                transitionSpec = { if (reduce) fadeIn(snapSpec()) togetherWith fadeOut(snapSpec()) else fadeIn() togetherWith fadeOut() },
                label = "route",
            ) { route ->
                when (route) {
                    Route.Onboarding -> OnboardingScreen(vm)
                    Route.Home -> HomeScreen(vm)
                    Route.Lesson -> LessonScreen(vm)
                    is Route.Result -> ResultScreen(vm, route.summary)
                }
            }
        }
    }
}

private fun <T> snapSpec() = androidx.compose.animation.core.snap<T>()
