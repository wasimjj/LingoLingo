package com.multilingo.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import kotlin.math.abs
import com.multilingo.app.ui.components.Buzz
import com.multilingo.app.ui.components.HomeSkeleton
import com.multilingo.app.ui.components.LocalPlace
import com.multilingo.app.ui.components.ScreenPlace
import com.multilingo.app.ui.components.pressScale
import com.multilingo.app.ui.components.feltScroll
import com.multilingo.app.ui.components.rememberHaptics
import com.multilingo.app.ui.components.stepsBack
import com.multilingo.app.ui.components.bounceWhen
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.scaleIn
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.multilingo.app.i18n.resolve
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.activity.compose.BackHandler
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.multilingo.app.R
import com.multilingo.app.domain.LessonSession
import com.multilingo.app.ui.components.MessageState
import com.multilingo.app.ui.home.DailyGoalScreen
import com.multilingo.app.ui.home.HomeDashboard
import com.multilingo.app.ui.home.SettingsScreen
import com.multilingo.app.ui.learn.LevelScreen
import com.multilingo.app.ui.learn.PathScreen
import com.multilingo.app.ui.lesson.WordSheet
import com.multilingo.app.ui.home.SparksScreen
import com.multilingo.app.ui.lesson.LessonScreen
import com.multilingo.app.ui.lesson.ResultScreen
import com.multilingo.app.ui.me.LeaderboardScreen
import com.multilingo.app.ui.me.MeScreen
import com.multilingo.app.ui.me.ProfileScreen
import com.multilingo.app.ui.me.ProgressScreen
import com.multilingo.app.ui.onboarding.OnboardingFlow
import com.multilingo.app.ui.scenario.ScenarioListScreen
import com.multilingo.app.ui.scenario.ScenarioScreen
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.tutor.CallScreen
import com.multilingo.app.ui.tutor.TutorScreen
import com.multilingo.app.ui.vocab.VocabScreen
import androidx.compose.foundation.background
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.graphics.Color

/** Navigation routes. Tabs share the bottom bar; everything else is pushed on top. */
object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val PATH = "path"
    const val PRACTICE = "practice"
    const val TUTOR = "tutor"
    const val CALL = "tutor/call"
    const val ME = "me"
    const val LEVEL = "level/{n}"
    const val SESSION = "session"
    const val VOCAB = "vocab/{id}"
    const val SCENARIO = "scenario/{id}"
    const val PROGRESS = "progress"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val GOAL = "goal"
    const val SPARKS = "sparks"
    const val SOUNDS = "sounds"
    const val NEWS = "news/{id}"
    const val QA = "qa"
    const val LEADERBOARD = "leaderboard"
    fun level(n: Int) = "level/$n"
    fun vocab(id: String) = "vocab/$id"
    fun scenario(id: String) = "scenario/$id"
    fun news(id: String) = "news/$id"
}

private data class Tab(val route: String, val label: Int, val icon: Int)

private val allTabs = listOf(
    Tab(Routes.HOME, R.string.tab_home, R.drawable.ic_flame),
    Tab(Routes.PATH, R.string.tab_learn, R.drawable.ic_book),
    Tab(Routes.PRACTICE, R.string.tab_practice, R.drawable.ic_bolt),
    Tab(Routes.TUTOR, R.string.tab_tutor, R.drawable.ic_speaker),
    Tab(Routes.ME, R.string.tab_me, R.drawable.ic_chart),
)

@Composable
fun AppRoot(vm: AppViewModel) {
    val reduce = LocalReduceMotion.current
    // The grey shapes melt into the real screen, which stands in the same places.
    AnimatedContent(vm.loadState, contentKey = { it::class }, transitionSpec = {
        if (reduce) EnterTransition.None togetherWith ExitTransition.None
        else fadeIn(tween(Motion.EMPHASIS)) togetherWith fadeOut(tween(Motion.EMPHASIS)) using null
    }) { s -> when (s) {
        LoadState.Loading -> HomeSkeleton()
        is LoadState.Error -> Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            MessageState("😕", stringResource(R.string.error_generic), s.message.resolve(), action = stringResource(R.string.action_try_again), onAction = { vm.load() })
        }
        LoadState.Ready -> if (!vm.onboarded) OnboardingFlow(vm) else MainNav(vm)
    } }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun MainNav(vm: AppViewModel) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val current = entry?.destination?.route
    val tabs = if (vm.account.ownServer) allTabs else allTabs.filter { it.route != Routes.TUTOR } // the tutor needs the server
    val showBar = tabs.any { it.route == current }
    LaunchedEffect(current) { current?.let { vm.screenChanged(inSession = it == Routes.SESSION) } }
    val reduce = LocalReduceMotion.current
    // Tabs push each other aside, the way they lie in the bar; anything opened on top slides in from the end side and slides back on
    // Back, while the screen behind steps back. Side by side, never over each other: two pages through each other read as doubled text.
    // The session keeps a plain fade on leaving: it stays composed while it fades out (see below).
    fun AnimatedContentTransitionScope<NavBackStackEntry>.kind(): Int {
        val from = initialState.destination.route; val to = targetState.destination.route
        return when { reduce -> 0; from == Routes.SESSION -> 1; tabs.any { it.route == from } && tabs.any { it.route == to } -> 3; else -> 2 }
    }
    fun AnimatedContentTransitionScope<NavBackStackEntry>.toTab() = tabs.map { it.route }.let {
        if (it.indexOf(targetState.destination.route) > it.indexOf(initialState.destination.route)) AnimatedContentTransitionScope.SlideDirection.Start else AnimatedContentTransitionScope.SlideDirection.End
    }
    val haptics = rememberHaptics()
    val pickTab: (String) -> Unit = { if (it != current) haptics.play(Buzz.TICK); nav.switchTab(it) }
    val slide = tween<IntOffset>(Motion.EMPHASIS, easing = Motion.Enter)
    val enterFade = fadeIn(tween(Motion.STANDARD))
    val exitFade = fadeOut(tween(Motion.QUICK))
    val go: (String) -> Unit = { nav.navigate(it) }
    // Never pops the last screen: an empty back stack is a blank page under the tab bar.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    // For the iPhone's swipe; on Android the NavHost below handles Back first. Tabs are not left by swiping.
    BackHandler(enabled = !showBar && nav.previousBackStackEntry != null, onBack = back)
    // Leaves the session screen, once. It stays composed while it fades out, so it may ask again; that must do nothing.
    val leaveSession: () -> Unit = { nav.popBackStack(Routes.SESSION, inclusive = true) }
    val startSession: (Boolean) -> Unit = { started -> if (started) nav.navigate(Routes.SESSION) { launchSingleTop = true } }

    WordSheet(vm)
    vm.unlocks.firstOrNull()?.let { u -> key(u, vm.unlocks.size) {
        UnlockDialog(u, vm::unlockSeen, (u as? Unlock.Theme)?.let { t -> { vm.unlockSeen(); vm.startBonus(t.level, startSession) } }, vm::cue)
    } }
    val rail = showBar && com.multilingo.app.ui.components.shortScreen()
    Scaffold(Modifier.stepsBack(), bottomBar = { if (showBar && !rail) TabBar(tabs, tabs.indexOfFirst { it.route == current }, pickTab)
    }) { padding ->
      androidx.compose.foundation.layout.Row(Modifier.padding(padding).consumeWindowInsets(padding)) {
        // On a short screen the tabs stand at the side, so the screens keep their height.
        if (rail) androidx.compose.material3.NavigationRail(Modifier.navigationBarsPadding()) {
            tabs.forEach { t ->
                androidx.compose.material3.NavigationRailItem(
                    selected = current == t.route,
                    onClick = { pickTab(t.route) },
                    icon = { Icon(painterResource(t.icon), contentDescription = null, Modifier.bounceWhen(current == t.route)) },
                    label = { Text(stringResource(t.label), maxLines = 1, softWrap = false) },
                )
            }
        }
        SharedTransitionLayout(Modifier.weight(1f).feltScroll()) {
        // Every screen knows where it was opened from, so what was tapped can travel to it ([travels], [arrives]).
        fun NavGraphBuilder.screen(route: String, content: @Composable (NavBackStackEntry) -> Unit) = composable(route) { e ->
            val from = remember { nav.previousBackStackEntry?.destination?.route }
            CompositionLocalProvider(LocalPlace provides remember(this) { ScreenPlace(this@SharedTransitionLayout, this, route, from) }) { content(e) }
        }
        NavHost(nav, startDestination = Routes.HOME,
            enterTransition = { when (kind()) {
                0 -> EnterTransition.None
                1 -> enterFade
                3 -> slideIntoContainer(toTab(), slide)
                else -> slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, slide)
            } },
            exitTransition = { when (kind()) { 0 -> ExitTransition.None; 1 -> exitFade; 3 -> slideOutOfContainer(toTab(), slide); else -> slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Start, slide) + scaleOut(tween(Motion.EMPHASIS, easing = Motion.Enter), BEHIND) } },
            popEnterTransition = { when (kind()) { 0 -> EnterTransition.None; 1 -> enterFade; 3 -> slideIntoContainer(toTab(), slide); else -> slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, slide) + scaleIn(tween(Motion.EMPHASIS, easing = Motion.Enter), BEHIND) } },
            popExitTransition = { when (kind()) { 0 -> ExitTransition.None; 1 -> exitFade; 3 -> slideOutOfContainer(toTab(), slide); else -> slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.End, slide) } }) {
            screen(Routes.HOME) { HomeDashboard(vm, go, startSession) }
            screen(Routes.PATH) { PathScreen(vm, onLevel = { go(Routes.level(it)) }, onSounds = { go(Routes.SOUNDS) }, startSession = startSession) }
            screen(Routes.LEVEL) { e ->
                val n = e.arguments?.getString("n")?.toIntOrNull() ?: 1
                LevelScreen(vm, n, onBack = back, onVocab = { go(Routes.vocab(it)) }, onScenario = { go(Routes.scenario(it)) }, onEpisode = { go(Routes.news(it)) },
                    onLevel = { nav.navigate(Routes.level(it)) { popUpTo(Routes.LEVEL) { inclusive = true } } }, startSession = startSession)
            }
            screen(Routes.SESSION) {
                Column(Modifier.fillMaxSize()) {
                    val session = vm.session
                    val result = vm.lastResult
                    // This screen fades out while the next one fades in, so it keeps drawing what it showed. Clearing the result or
                    // the session before leaving left an empty screen for that time.
                    val held = remember { arrayOfNulls<LessonSession>(1) }
                    if (session != null) held[0] = session
                    when {
                        session == null && result != null -> ResultScreen(vm, result, onContinue = leaveSession,
                            onNextPart = { result.lessonId?.let { id -> vm.startLesson(id) {} } })
                        else -> held[0]?.let { s ->
                            LessonScreen(vm, s, onQuit = {
                                val practice = vm.activity == Activity.MistakePractice
                                vm.quitSession()
                                if (!practice) leaveSession()
                            })
                        } ?: LaunchedEffect(Unit) { leaveSession() }
                    }
                }
            }
            screen(Routes.VOCAB) { e -> VocabScreen(vm, e.arguments?.getString("id").orEmpty(), onBack = back, onVocab = { go(Routes.vocab(it)) }) }
            screen(Routes.PRACTICE) { ScenarioListScreen(vm, onScenario = { go(Routes.scenario(it)) }, startSession = startSession) }
            screen(Routes.SCENARIO) { e -> ScenarioScreen(vm, e.arguments?.getString("id").orEmpty(), onBack = back, onVocab = { go(Routes.vocab(it)) }) }
            screen(Routes.TUTOR) { TutorScreen(vm, onAccount = { go(Routes.PROFILE) }, onCall = { go(Routes.CALL) }) }
            screen(Routes.CALL) { CallScreen(vm, onEnd = back) }
            screen(Routes.ME) { MeScreen(vm, go) }
            screen(Routes.PROGRESS) { ProgressScreen(vm, onBack = back) }
            screen(Routes.PROFILE) { ProfileScreen(vm, onBack = back) }
            screen(Routes.LEADERBOARD) { LeaderboardScreen(vm, onBack = back, go = go) }
            screen(Routes.GOAL) { DailyGoalScreen(vm, onBack = back, go = go, startSession = startSession) }
            screen(Routes.SETTINGS) { SettingsScreen(vm, onBack = back) }
            screen(Routes.SPARKS) { SparksScreen(vm, onBack = back, startSession = startSession) }
            if (com.multilingo.app.BuildConfig.QA) screen(Routes.QA) { com.multilingo.app.ui.qa.QaMenu(vm, onBack = back, startSession = startSession) }
            screen(Routes.SOUNDS) { com.multilingo.app.ui.learn.SoundsScreen(vm, onBack = back) }
            screen(Routes.NEWS) { e -> com.multilingo.app.ui.newsroom.NewsroomScreen(vm, e.arguments?.getString("id").orEmpty(), onBack = back,
                onVocab = { go(Routes.vocab(it)) }, startSession = startSession) }
        }
        }
      }
    }
}

/** How small a screen gets as another opens on top of it. */
private const val BEHIND = .94f

/** Material's own bar, with one pill that glides between the tabs, stretching with its speed. A bar of our own, without Material's ripple, made switching tabs stutter (measured: 15% slow frames against 1%). */
@Composable
private fun TabBar(tabs: List<Tab>, now: Int, onPick: (String) -> Unit) {
    val m = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val at = remember { Animatable(now.toFloat()) }
    LaunchedEffect(now) { if (reduce) at.snapTo(now.toFloat()) else at.animateTo(now.toFloat(), spring(.72f, 380f)) }
    NavigationBar(Modifier.background(m.surfaceContainer).drawBehind {
        val gap = 8.dp.toPx() // Material's space between two tabs
        val one = (size.width + gap) / tabs.size
        val x = (at.value + .5f) * one - gap / 2
        val w = 64.dp.toPx() * (1 + .35f * (abs(at.velocity) / 12f).coerceAtMost(1f))
        drawRoundRect(m.secondaryContainer, Offset((if (layoutDirection == LayoutDirection.Rtl) size.width - x else x) - w / 2, 12.dp.toPx()),
            Size(w, 32.dp.toPx()), CornerRadius(16.dp.toPx()))
    }, containerColor = Color.Transparent, contentColor = m.onSurface) {
        tabs.forEachIndexed { i, t ->
            val press = remember { MutableInteractionSource() }
            NavigationBarItem(
                selected = i == now,
                onClick = { onPick(t.route) },
                icon = { Icon(painterResource(t.icon), contentDescription = null, Modifier.pressScale(press, .88f).bounceWhen(i == now)) },
                label = {
                    // Five labels share the width: they grow with the text size only as far as a word still fits on one line.
                    val d = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.2f))) { Text(stringResource(t.label), maxLines = 1, softWrap = false) }
                },
                colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent),
                interactionSource = press,
            )
        }
    }
}

private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
