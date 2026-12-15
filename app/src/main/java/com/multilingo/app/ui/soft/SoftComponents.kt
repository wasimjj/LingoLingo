package com.multilingo.app.ui.soft

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.i18n.plural
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.theme.Sizes
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

/*
 * M4.1 components. All visible text is a parameter. Rules: raised = content you can read, inset = something selected or typed,
 * filled = the one main action of the screen. Nothing else has depth.
 */

/** A soft raised surface: one shade below, one highlight above, a hairline edge. Built once per size, not per frame. */
@Composable
fun Modifier.raised(radius: Dp = SoftShape.card, depth: Dp = 5.dp, color: Color = LocalSoft.current.surface, border: Color? = null): Modifier {
    val c = LocalSoft.current
    val shape = RoundedCornerShape(radius)
    val edge = border?.let { Brush.verticalGradient(listOf(it, it)) } ?: Brush.verticalGradient(listOf(c.edgeTop, c.edgeBottom))
    return this
        .graphicsLayer() // its own layer: scrolling moves it, and something animating nearby does not redraw its shadow
        .drawWithCache {
            // Blurred rounded rectangles are hardware-accelerated from API 28; older devices keep the edge only.
            val on = c.depth && depth > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            val d = depth.toPx()
            val r = radius.toPx()
            fun paint(col: Color) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = col.toArgb()
                if (on) maskFilter = BlurMaskFilter(d * 1.7f, BlurMaskFilter.Blur.NORMAL)
            }
            val shade = paint(c.shade)
            val light = paint(c.light)
            val highlight = c.light.alpha > .2f // the dark theme's highlight is the edge line
            onDrawBehind {
                if (on) drawIntoCanvas {
                    if (highlight) it.nativeCanvas.drawRoundRect(-d * .5f, -d * .6f, size.width - d * .5f, size.height - d * .6f, r, r, light)
                    it.nativeCanvas.drawRoundRect(d * .3f, d * .8f, size.width, size.height + d * .6f, r, r, shade)
                }
            }
        }
        .clip(shape).background(color).border(1.dp, edge, shape)
}

/** A sunk area. */
@Composable
fun Modifier.sunk(radius: Dp = SoftShape.control): Modifier {
    val c = LocalSoft.current
    val shape = RoundedCornerShape(radius)
    return this.clip(shape).background(c.inset)
        .drawBehind {
            if (c.depth) drawRect(Brush.verticalGradient(listOf(c.shade.copy(alpha = c.shade.alpha * .55f), Color.Transparent), endY = 7.dp.toPx()))
        }
        .border(1.dp, c.line, shape)
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, color: Color = LocalSoft.current.surface, depth: Dp = 5.dp,
             border: Color? = null, padding: Dp = Spacing.l, gap: Dp = Spacing.m, content: @Composable ColumnScope.() -> Unit) =
    Column(
        modifier.fillMaxWidth().raised(depth = depth, color = color, border = border)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap), content = content,
    )

/** The single main action of a screen. It settles into the surface while pressed. */
@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalSoft.current
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(
        modifier.heightIn(min = 52.dp)
            .raised(SoftShape.control, if (pressed || !enabled) 0.dp else 4.dp, if (enabled) c.accent else c.inset, if (enabled) c.accent else c.line)
            .clickable(press, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = Spacing.xl, vertical = Spacing.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = SoftType.strong, color = if (enabled) c.onAccent else c.muted, textAlign = TextAlign.Center,
            modifier = if (pressed) Modifier.padding(top = 1.dp) else Modifier)
    }
}

/** Any further action: text only, so it never competes with [SoftButton]. */
@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Painter? = null) {
    val c = LocalSoft.current
    Row(
        modifier.heightIn(min = Sizes.touch).clip(RoundedCornerShape(SoftShape.control)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
    ) {
        icon?.let { Icon(it, null, Modifier.size(20.dp), tint = c.accent) }
        Text(text, style = SoftType.strong, color = c.accent)
    }
}

@Composable
fun SoftIconButton(icon: Painter, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = Sizes.touch, filled: Boolean = false, enabled: Boolean = true) {
    val c = LocalSoft.current
    Box(
        modifier.size(size).raised(size / 2, 3.dp, if (filled) c.accent else c.surface, if (filled) c.accent else null)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * .44f), tint = if (filled) c.onAccent else if (enabled) c.accent else c.muted) }
}

enum class Tone { NEUTRAL, ACCENT, DONE, GUIDE, WARM }

/** A small status label. Always text, never colour alone. */
@Composable
fun SoftTag(text: String, tone: Tone = Tone.NEUTRAL, icon: Painter? = null) {
    val c = LocalSoft.current
    val (bg, fg) = when (tone) {
        Tone.NEUTRAL -> c.inset to c.muted
        Tone.ACCENT -> c.accentSoft to c.onAccentSoft
        Tone.DONE -> c.doneSoft to c.onDoneSoft
        Tone.GUIDE -> c.guideSoft to c.onGuideSoft
        Tone.WARM -> c.warmSoft to c.onWarmSoft
    }
    Row(Modifier.clip(RoundedCornerShape(SoftShape.small)).background(bg).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        icon?.let { Icon(it, null, Modifier.size(14.dp), tint = fg) }
        Text(text, style = SoftType.label, color = fg)
    }
}

/** A choice of 2–4 modes: a sunk groove with the chosen one raised. */
@Composable
fun SoftSegments(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalSoft.current
    FitWords(options, SoftType.label, 8.dp, modifier.sunk().padding(4.dp), options.size, 4.dp) { fit, _ -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp)
                    .then(if (on) Modifier.raised(SoftShape.small, 2.dp) else Modifier.clip(RoundedCornerShape(SoftShape.small)))
                    .selectable(on, role = Role.Tab) { onSelect(i) }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, style = fit, color = if (on) c.accent else c.muted, textAlign = TextAlign.Center) }
        }
    } }
}

// --- progress -------------------------------------------------------------------------------------

@Composable
private fun <T> motion(ms: Int = Motion.REWARD): AnimationSpec<T> = if (LocalReduceMotion.current) snap() else tween(ms, easing = Motion.Enter)

/** A bar that glides to its new value. The value is read while drawing, so the animation recomposes nothing. */
@Composable
fun SoftProgress(value: Float, modifier: Modifier = Modifier, height: Dp = 10.dp, color: Color = LocalSoft.current.accent) {
    val c = LocalSoft.current
    val v = animateFloatAsState(value.coerceIn(0f, 1f), motion(), label = "progress")
    val percent = (value.coerceIn(0f, 1f) * 100).toInt()
    val label = plural(R.plurals.a11y_progress_percent, percent, percent)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.inset).border(1.dp, c.line, CircleShape)
        .semantics { contentDescription = label }
        .drawBehind {
            val w = size.width * v.value
            if (w > 0f) drawRoundRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f),
                Size(maxOf(w, size.height), size.height), CornerRadius(size.height / 2))
        })
}

/** Progress as a ring with something in the middle. */
@Composable
fun SoftRing(value: Float, modifier: Modifier = Modifier, size: Dp = 52.dp, stroke: Dp = 5.dp, color: Color = LocalSoft.current.accent,
             content: @Composable () -> Unit = {}) {
    val c = LocalSoft.current
    val v = animateFloatAsState(value.coerceIn(0f, 1f), motion(), label = "ring")
    val percent = (value.coerceIn(0f, 1f) * 100).toInt()
    val label = plural(R.plurals.a11y_progress_percent, percent, percent)
    Box(modifier.size(size).semantics { contentDescription = label }.graphicsLayer().drawBehind {
        val w = stroke.toPx()
        val box = Size(this.size.width - w, this.size.height - w)
        drawArc(c.inset, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
        if (v.value > 0f) drawArc(color, -90f, 360f * v.value, false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
    }, contentAlignment = Alignment.Center) { content() }
}

/** A level as one segment per unit, each [done] 0..1; the length of a segment is its number of lessons ([weights]). */
@Composable
fun UnitSegments(done: List<Float>, weights: List<Int>, label: String, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val c = LocalSoft.current
    val values = done.map { animateFloatAsState(it.coerceIn(0f, 1f), motion(), label = "unit") }
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        values.forEachIndexed { i, v ->
            val color by animateColorAsState(if (done[i] >= 1f) c.done else c.accent, motion(400), label = "unit colour")
            Box(Modifier.weight(weights[i].coerceAtLeast(1).toFloat()).height(height).clip(CircleShape).background(c.inset).border(1.dp, c.line, CircleShape)
                .drawBehind {
                    val w = size.width * v.value
                    if (w > 0f) drawRoundRect(color, Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f, 0f), Size(w, size.height), CornerRadius(size.height / 2))
                })
        }
    }
}

enum class StepState { DONE, CURRENT, NEXT, LOCKED }

/** The marker in front of a level or unit. Shape, icon and label change with the state, not only the colour. */
@Composable
fun StepMarker(state: StepState, number: String, progress: Float, check: Painter, lock: Painter, size: Dp = 44.dp) {
    val c = LocalSoft.current
    val reduce = LocalReduceMotion.current
    // A new state pops in gently; progress inside the current state glides by itself.
    AnimatedContent(state, Modifier.size(size), transitionSpec = {
        if (reduce) EnterTransition.None togetherWith ExitTransition.None
        else (scaleIn(tween(Motion.EMPHASIS, easing = Motion.Enter), initialScale = .6f) + fadeIn(tween(Motion.STANDARD))) togetherWith fadeOut(tween(Motion.QUICK))
    }) { st ->
        when (st) {
            StepState.DONE -> Box(Modifier.size(size).clip(CircleShape).background(c.done), contentAlignment = Alignment.Center) {
                Icon(check, null, Modifier.size(size * .5f), tint = c.onDone)
            }
            StepState.CURRENT -> SoftRing(progress, size = size, stroke = 4.dp) { Text(number, style = SoftType.strong, color = c.accent) }
            StepState.NEXT -> Box(Modifier.size(size).border(2.dp, c.accent, CircleShape), contentAlignment = Alignment.Center) {
                Text(number, style = SoftType.strong, color = c.accent)
            }
            StepState.LOCKED -> Box(Modifier.size(size).clip(CircleShape).background(c.inset).border(1.dp, c.line, CircleShape), contentAlignment = Alignment.Center) {
                Icon(lock, null, Modifier.size(size * .38f), tint = c.muted)
            }
        }
    }
}

// --- text blocks ----------------------------------------------------------------------------------

@Composable
fun SoftHeading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = SoftType.heading, color = LocalSoft.current.text)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) = Text(text, modifier, style = SoftType.small, color = LocalSoft.current.muted)

/** Something Kami says: flat and tinted, so it reads as a voice and not as another card to press. */
@Composable
fun GuideNote(text: String, modifier: Modifier = Modifier, title: String? = null, figure: @Composable () -> Unit) {
    val c = LocalSoft.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.card)).background(c.guideSoft).padding(Spacing.m),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
        figure()
        Column(Modifier.weight(1f)) {
            title?.let { Text(it, style = SoftType.strong, color = c.onGuideSoft) }
            Text(text, style = SoftType.small, color = c.onGuideSoft)
        }
    }
}

/** One chat message. The other person is raised at the start with a portrait; the learner is tinted at the end. */
@Composable
fun SoftBubble(mine: Boolean, modifier: Modifier = Modifier, portrait: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalSoft.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s, if (mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Bottom) {
        if (!mine) portrait?.invoke()
        Column(
            Modifier.weight(1f, fill = false).widthIn(max = 300.dp)
                .then(if (mine) Modifier.clip(RoundedCornerShape(18.dp)).background(c.accentSoft) else Modifier.raised(18.dp, 3.dp))
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs), content = content,
        )
    }
}

@Composable
fun SoftRow(modifier: Modifier = Modifier, gap: Dp = Spacing.m, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap), content = content)
