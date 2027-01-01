package com.multilingo.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import com.multilingo.app.ui.theme.LocalHapticsEnabled
import com.multilingo.app.ui.theme.LocalReduceMotion
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.time.TimeSource

/** One short pulse: how strong (0..1) and how long after the pulse before it, in ms. */
class Pulse(val strength: Float, val gap: Int = 0) {
    /** Many phones cannot vary the strength, so a stronger pulse is also a longer one. */
    val ms: Long get() = (10 + 20 * strength).toLong()
}

/** The moments that are felt, and how: choices and answers barely, rewards clearly. Never longer than a third of a second. */
enum class Buzz(vararg val pulses: Pulse) {
    /** A row going by while scrolling. */
    SCROLL(Pulse(.2f)),
    /** A detent: another tab, segment, switch or slider step, the end of a list. */
    TICK(Pulse(.24f)),
    /** An answer or option picked. */
    SELECT(Pulse(.28f)),
    /** An answer checked: right rises, wrong falls. */
    RIGHT(Pulse(.3f), Pulse(.45f, 50)),
    WRONG(Pulse(.5f), Pulse(.25f, 110)),
    /** Held long enough: a [HoldButton] went through. */
    HELD(Pulse(.85f)),
    /** Sparks landing, a lesson finished, the day's streak. */
    REWARD(Pulse(.35f)),
    ITEM(Pulse(.35f), Pulse(.6f, 90)),
    ACHIEVEMENT(Pulse(.4f), Pulse(.8f, 100)),
    BOOST(Pulse(.3f), Pulse(.5f, 60), Pulse(.8f, 60)),
    LEVEL(Pulse(.6f), Pulse(.6f, 90), Pulse(1f, 120)),
    /** A perfect lesson, the daily goal, a streak milestone. */
    MILESTONE(Pulse(.6f), Pulse(.9f, 130)),
    RANK_UP(Pulse(.5f), Pulse(.5f, 70)),
    RANK_DOWN(Pulse(.3f));

    /** With reduced motion: one pulse, the strongest. */
    fun single(): List<Pulse> = listOf(Pulse(pulses.maxOf { it.strength }))
}

/** Pause, pulse, pause, pulse… as Android's VibrationEffect.createWaveform wants it. */
internal fun List<Pulse>.timings(): LongArray = flatMap { listOf(it.gap.toLong(), it.ms) }.toLongArray()
internal fun List<Pulse>.amplitudes(): IntArray = flatMap { listOf(0, (it.strength * 255).toInt().coerceIn(1, 255)) }.toIntArray()

@Composable
fun rememberHaptics(): HapticFeedbackManager {
    val context = LocalContext.current
    val on = LocalHapticsEnabled.current
    val calm = LocalReduceMotion.current
    return remember(context, on, calm) { HapticFeedbackManager(context, on, calm) }
}

/** Scrolling is felt: a light tick for about every row that passes, a firmer one where the list ends. Only what a finger set going; the app's own scrolling is silent. */
@Composable
fun Modifier.feltScroll(): Modifier {
    val haptics = rememberHaptics()
    val row = with(LocalDensity.current) { 56.dp.toPx() }
    return nestedScroll(remember(haptics, row) { object : NestedScrollConnection {
        private var gone = 0f
        private var ended = true // a page too short to scroll has no end to feel
        private var last = TimeSource.Monotonic.markNow()
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val moved = abs(consumed.x) + abs(consumed.y)
            if (moved > 0f) {
                ended = false
                gone += moved
                // A fast fling passes rows quicker than a phone can tick: then it is a steady purr, not a buzz.
                if (gone >= row) { gone %= row; if (last.elapsedNow().inWholeMilliseconds >= 50) { last = TimeSource.Monotonic.markNow(); haptics.play(Buzz.SCROLL) } }
            } else if (!ended && available != Offset.Zero) { ended = true; haptics.play(Buzz.TICK) }
            return Offset.Zero
        }
    } })
}
