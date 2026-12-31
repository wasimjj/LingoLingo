package com.multilingo.app.ui.components

import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.draw.clipToBounds
import com.multilingo.app.ui.theme.LocalSoft
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.multilingo.app.ui.theme.Motion
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.multilingo.app.i18n.plural
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.ui.soft.raised
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalReduceMotion

enum class ButtonStyle { PRIMARY, SECONDARY, SUCCESS, DANGER, OUTLINE }

/**
 * The app's main button: softly raised, sentence case. Pressing darkens it and lets it settle into the surface.
 * (The name is kept from M2 so existing screens keep working.)
 */
@Composable
fun ChunkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ButtonStyle = ButtonStyle.PRIMARY,
) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    val (face, content) = when {
        !enabled -> scheme.surfaceVariant to scheme.onSurfaceVariant.copy(alpha = 0.7f)
        style == ButtonStyle.PRIMARY -> scheme.primary to scheme.onPrimary
        style == ButtonStyle.SECONDARY -> scheme.secondary to scheme.onSecondary
        style == ButtonStyle.SUCCESS -> app.success to app.onSuccess
        style == ButtonStyle.DANGER -> app.danger to app.onDanger
        else -> scheme.surface to scheme.primary
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg = if (pressed && enabled) lerp(face, if (style == ButtonStyle.OUTLINE) scheme.primary else Color.Black, 0.12f) else face
    Box(
        modifier
            .pressScale(interaction)
            .heightIn(min = 48.dp)
            .raised(14.dp, if (pressed || !enabled || style == ButtonStyle.OUTLINE) 0.dp else 3.dp, bg, if (style == ButtonStyle.OUTLINE) scheme.outline else bg)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
        // Fills the width only when the caller asks (e.g. Modifier.fillMaxWidth()); otherwise wraps its label.
        propagateMinConstraints = true,
    ) {
        Text(text, color = content, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

enum class OptionState { IDLE, SELECTED, CORRECT, WRONG, DISABLED }

/** A selectable card used for multiple choice and tiles. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class) // combinedClickable, stable in later Compose
@Composable
fun OptionCard(
    state: OptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    val (border, bg) = when (state) {
        OptionState.IDLE -> scheme.outline to scheme.surface
        OptionState.SELECTED -> scheme.primary to scheme.primaryContainer
        OptionState.CORRECT -> app.success to app.successContainer
        OptionState.WRONG -> app.danger to app.dangerContainer
        OptionState.DISABLED -> app.outlineStrong.copy(alpha = 0.4f) to scheme.surfaceVariant
    }
    val shape = RoundedCornerShape(14.dp)
    // Sinks a little while pressed; a wrong pick gives one gentle shake (no flash). Neither with reduced motion.
    val reduce = LocalReduceMotion.current
    val press = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state) {
        if (state == OptionState.WRONG && !reduce) for (x in listOf(-6f, 6f, -3f, 0f)) shake.animateTo(x, tween(55))
    }
    Box(
        modifier
            .pressScale(press)
            .graphicsLayer { translationX = shake.value * density }
            .heightIn(min = 48.dp)
            .then(if (state == OptionState.IDLE) Modifier.raised(14.dp, 3.dp) else Modifier.clip(shape).background(bg).border(BorderStroke(2.dp, border), shape))
            .combinedClickable(press, LocalIndication.current, enabled = state != OptionState.DISABLED, role = role, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = { haptics.play(Buzz.SELECT); onClick() })
            .padding(contentPadding),
        contentAlignment = Alignment.Center, propagateMinConstraints = true,
    ) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}

/** Animated horizontal progress bar. */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, height: Dp = 8.dp) {
    val a11y = (progress.coerceIn(0f, 1f) * 100).toInt().let { plural(R.plurals.a11y_progress_percent, it, it) }
    val reduce = LocalReduceMotion.current
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), if (reduce) snap() else tween(400), label = "progress")
    Box(
        modifier
            .fillMaxWidth() // without it an empty bar had no track at all
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .semantics { contentDescription = a11y },
    ) {
        Box(Modifier.fillMaxWidth(p).height(height).clip(CircleShape).background(color))
    }
}

/** Round button that speaks text aloud. */
@Composable
fun SpeakerButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, label: String? = null, enabled: Boolean = true) {
    val label = label ?: stringResource(R.string.action_play_audio)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_speaker), null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.5f))
    }
}

/** Icon with a bold number, used in the top bar (streak, XP). */
@Composable
fun StatPill(iconRes: Int, value: String, tint: Color, description: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClickLabel = description, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(iconRes), null, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.size(4.dp))
        Text(value, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
    }
}

/** Centered placeholder for empty, error and loading states. */
@Composable
fun MessageState(
    emoji: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(emoji, style = MaterialTheme.typography.displayMedium, modifier = Modifier.semantics { contentDescription = "" })
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            ChunkyButton(action, onAction, Modifier.widthIn(min = 200.dp))
        }
    }
}

@Composable
fun LoadingState(label: String) {
    Column(
        Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = label },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Home's own shape in grey while the course loads: top bar, goal, a level with its lessons, the button. A quick load never shows it. */
@Composable
fun HomeSkeleton() {
    val c = LocalSoft.current
    val label = stringResource(R.string.loading_lessons)
    val calm = LocalReduceMotion.current
    val show = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { show.animateTo(1f, tween(Motion.STANDARD, Motion.SHORT)) }
    @Composable fun Bone(modifier: Modifier, radius: Dp = 14.dp) =
        Box(modifier.clip(RoundedCornerShape(radius)).background(c.line.copy(alpha = .55f)).shimmer(c.surface))
    Centered(Modifier.fillMaxSize().graphicsLayer { alpha = show.value }.safeDrawingPadding().semantics(mergeDescendants = true) { contentDescription = label }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Bone(Modifier.size(180.dp, 28.dp))
            Spacer(Modifier.height(44.dp))
            Bone(Modifier.fillMaxWidth().height(80.dp), 20.dp)
            Column(Modifier.weight(1f).clipToBounds(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(7) { i ->
                    Row(Modifier.padding(start = if (i == 0) 0.dp else 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Bone(Modifier.size(if (i == 0) 44.dp else 30.dp), 22.dp)
                        Bone(Modifier.weight(1f).height(44.dp))
                    }
                }
            }
            Bone(Modifier.fillMaxWidth().height(52.dp))
        }
    }
}

/** Constrains content width on tablets/landscape, centered. */
@Composable
fun Centered(modifier: Modifier = Modifier, maxWidth: Dp = 640.dp, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth).fillMaxWidth(), content = content)
    }
}
