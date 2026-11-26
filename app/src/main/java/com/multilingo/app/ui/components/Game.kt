package com.multilingo.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.multilingo.app.i18n.plural
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Kami
import com.multilingo.app.ui.characters.KamiAvatar
import com.multilingo.app.ui.characters.KamiPose
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.Motion
import com.multilingo.app.ui.theme.Radius
import com.multilingo.app.ui.theme.Sizes
import com.multilingo.app.ui.theme.Spacing

/* WP2 game components. All visible text is passed in by the caller (localised by the screen); only
 * accessibility phrases come from string resources here. See docs/DESIGN_SYSTEM.md. */

/** 0–[max] filled stars. Decorative colour; the count is announced as text. */
@Composable
fun StarRating(stars: Int, modifier: Modifier = Modifier, max: Int = 3, size: Dp = 20.dp) {
    val app = LocalAppColors.current
    val label = plural(R.plurals.a11y_stars, max, stars.coerceIn(0, max), max)
    Row(modifier.clearAndSetSemantics { contentDescription = label }, horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        repeat(max) { i ->
            Icon(painterResource(R.drawable.ic_star), null, Modifier.size(size), tint = if (i < stars) app.star else app.locked)
        }
    }
}

/** Circular progress with an optional centre slot (level number, percent, icon). */
@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    stroke: Dp = 8.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val reduce = LocalReduceMotion.current
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), if (reduce) snap() else tween(Motion.LONG), label = "ring")
    val label = (progress.coerceIn(0f, 1f) * 100).toInt().let { plural(R.plurals.a11y_progress_percent, it, it) }
    Box(modifier.size(size).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            val inset = w / 2
            val arc = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

enum class NodeVisual { LOCKED, AVAILABLE, CURRENT, COMPLETED }

/**
 * A stop on the learning map: a round "game button" with a lip. CURRENT pulses (unless reduce
 * motion is on); COMPLETED shows earned stars under it. [label] is the lesson title for TalkBack.
 */
@Composable
fun LessonNode(
    state: NodeVisual,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stars: Int = 0,
    iconRes: Int = R.drawable.ic_book,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val app = LocalAppColors.current
    val scheme = MaterialTheme.colorScheme
    val face = when (state) {
        NodeVisual.LOCKED -> app.locked
        NodeVisual.COMPLETED -> app.success
        else -> color
    }
    val onFace = when (state) {
        NodeVisual.LOCKED -> scheme.onSurfaceVariant
        NodeVisual.COMPLETED -> app.onSuccess
        else -> scheme.onPrimary
    }
    val lip = lerp(face, Color.Black, 0.25f)
    val a11y = when (state) {
        NodeVisual.LOCKED -> stringResource(R.string.a11y_node_locked, label)
        NodeVisual.AVAILABLE -> stringResource(R.string.a11y_node_available, label)
        NodeVisual.CURRENT -> stringResource(R.string.a11y_node_current, label)
        NodeVisual.COMPLETED -> plural(R.plurals.a11y_node_completed, stars, label, stars)
    }
    val pulse = if (state == NodeVisual.CURRENT && !LocalReduceMotion.current) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, 1.18f, infiniteRepeatable(tween(Motion.PULSE), RepeatMode.Reverse), label = "pulse").value
    } else 1f
    val icon = when (state) {
        NodeVisual.LOCKED -> R.drawable.ic_lock
        NodeVisual.COMPLETED -> R.drawable.ic_check
        else -> iconRes
    }
    Column(
        modifier.clearAndSetSemantics { contentDescription = a11y },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(Sizes.node + 16.dp), contentAlignment = Alignment.Center) {
            if (state == NodeVisual.CURRENT) {
                Box(Modifier.size(Sizes.node + 8.dp).scale(pulse).border(3.dp, color.copy(alpha = 0.45f), CircleShape))
            }
            Box(Modifier.size(Sizes.node).offset(y = Sizes.lip / 2).clip(CircleShape).background(lip))
            Box(
                Modifier
                    .size(Sizes.node)
                    .offset(y = -Sizes.lip / 2)
                    .clip(CircleShape)
                    .background(face)
                    .clickable(enabled = state != NodeVisual.LOCKED, role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(icon), null, Modifier.size(32.dp), tint = onFace) }
        }
        if (state == NodeVisual.COMPLETED) StarRating(stars, size = 16.dp)
    }
}

/** Header for a level on the map: "Level 3 · A1.1", title, and a progress ring. */
@Composable
fun LevelBanner(
    levelLabel: String,
    title: String,
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    onColor: Color = MaterialTheme.colorScheme.onPrimary,
    ringCenter: String? = null,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.l)).background(color).padding(Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Column(Modifier.weight(1f)) {
            Text(levelLabel, style = MaterialTheme.typography.labelLarge, color = onColor.copy(alpha = 0.9f))
            Text(title, style = MaterialTheme.typography.titleLarge, color = onColor)
        }
        ProgressRing(progress, size = 56.dp, stroke = 6.dp, color = onColor, track = onColor.copy(alpha = 0.25f)) {
            ringCenter?.let { Text(it, color = onColor, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/**
 * Round character portrait. Uses [portrait] when the asset exists, otherwise a coloured placeholder
 * with the initial, so screens work before the character library is generated.
 */
@Composable
fun CharacterFrame(
    name: String,
    portrait: Painter?,
    modifier: Modifier = Modifier,
    size: Dp = Sizes.portraitM,
    ring: Color = MaterialTheme.colorScheme.tertiary,
    placeholder: Color = MaterialTheme.colorScheme.secondaryContainer,
) {
    val desc = stringResource(R.string.a11y_character, name)
    Box(
        modifier.size(size).clip(CircleShape).border(3.dp, ring, CircleShape).background(placeholder)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        if (portrait != null) Image(portrait, null, Modifier.size(size), contentScale = ContentScale.Crop)
        else Text(
            name.take(1).uppercase(),
            style = if (size >= Sizes.portraitM) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * Chat bubble for lessons and conversations. A character speaks from the start side with a
 * portrait; the learner speaks from the end side. Mirrors correctly in RTL (Urdu).
 */
@Composable
fun SpeechBubble(
    fromLearner: Boolean,
    modifier: Modifier = Modifier,
    speaker: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = if (fromLearner) scheme.primaryContainer else scheme.surface
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (fromLearner) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!fromLearner && speaker != null) { speaker(); Spacer(Modifier.size(Spacing.s)) }
        // Sharp corner on the speaker's side; topStart/topEnd mirror automatically in RTL.
        val shape = if (fromLearner) RoundedCornerShape(Radius.l, Radius.xs, Radius.l, Radius.l)
        else RoundedCornerShape(Radius.xs, Radius.l, Radius.l, Radius.l)
        Box(
            Modifier.widthIn(max = 320.dp)
                .border(1.dp, scheme.outline, shape)
                .clip(shape)
                .background(bg)
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides if (fromLearner) scheme.onPrimaryContainer else scheme.onSurface,
            ) { content() }
        }
    }
}

/**
 * Kami's tips, empty and error states. [stacked] = large centred layout for empty screens; otherwise a
 * compact card row (tips on the dashboard and in lessons). Muted brand-violet container in both themes.
 */
@Composable
fun KamiMessage(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    stacked: Boolean = false,
    expression: Expression = Expression.HAPPY,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(Radius.m)
    if (stacked) {
        Column(
            modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Kami(Modifier.size(112.dp), expression, KamiPose.WAVE)
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, color = scheme.onBackground)
            body?.let { Text(it, textAlign = TextAlign.Center, color = scheme.onSurfaceVariant) }
            action?.invoke()
        }
    } else {
        Row(
            modifier.fillMaxWidth().clip(shape).background(scheme.tertiaryContainer).padding(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KamiAvatar(size = 44.dp, expression = expression, background = scheme.surface)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = scheme.onTertiaryContainer)
                body?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onTertiaryContainer) }
                action?.invoke()
            }
        }
    }
}

/** Compact stat for the dashboard header: icon + bold value, e.g. streak or XP. */
@Composable
fun StatChip(iconRes: Int, value: String, tint: Color, description: String, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(Radius.pill)).background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(Radius.pill))
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(painterResource(iconRes), null, Modifier.size(20.dp), tint = tint)
        Text(value, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}
