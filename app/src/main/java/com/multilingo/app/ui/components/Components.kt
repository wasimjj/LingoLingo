package com.multilingo.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.multilingo.app.ui.theme.LocalAppColors
import com.multilingo.app.ui.theme.LocalReduceMotion

enum class ButtonStyle { PRIMARY, SECONDARY, SUCCESS, DANGER, OUTLINE }

/** A raised button with a solid "lip" under it that sinks when pressed. */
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
        !enabled -> scheme.surfaceVariant to scheme.onSurfaceVariant.copy(alpha = 0.6f)
        style == ButtonStyle.PRIMARY -> scheme.primary to scheme.onPrimary
        style == ButtonStyle.SECONDARY -> scheme.secondary to scheme.onSecondary
        style == ButtonStyle.SUCCESS -> app.success to app.onSuccess
        style == ButtonStyle.DANGER -> app.danger to app.onDanger
        else -> scheme.surface to scheme.primary
    }
    val lip = if (style == ButtonStyle.OUTLINE || !enabled) app.outlineStrong else lerp(face, Color.Black, 0.28f)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val depth = 4.dp
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(lip)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        // Fills the width only when the caller asks (e.g. Modifier.fillMaxWidth()); otherwise wraps its label.
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier
                .padding(bottom = if (pressed) 0.dp else depth)
                .offset(y = if (pressed) depth else 0.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(face)
                .then(if (style == ButtonStyle.OUTLINE) Modifier.border(2.dp, app.outlineStrong, RoundedCornerShape(16.dp)) else Modifier)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text.uppercase(), color = content, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

enum class OptionState { IDLE, SELECTED, CORRECT, WRONG, DISABLED }

/** A selectable card used for multiple choice and tiles. */
@Composable
fun OptionCard(
    state: OptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.RadioButton,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val app = LocalAppColors.current
    val (border, bg) = when (state) {
        OptionState.IDLE -> app.outlineStrong to scheme.surface
        OptionState.SELECTED -> scheme.primary to scheme.primaryContainer
        OptionState.CORRECT -> app.success to app.successContainer
        OptionState.WRONG -> app.danger to app.dangerContainer
        OptionState.DISABLED -> app.outlineStrong.copy(alpha = 0.4f) to scheme.surfaceVariant
    }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = state != OptionState.DISABLED, role = role, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(2.dp, border),
    ) {
        Box(Modifier.padding(contentPadding), contentAlignment = Alignment.Center, content = content)
    }
}

/** Animated horizontal progress bar. */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, color: Color = LocalAppColors.current.success, height: Dp = 16.dp) {
    val reduce = LocalReduceMotion.current
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), if (reduce) snap() else tween(400), label = "progress")
    Box(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = "${(progress * 100).toInt()} percent complete" },
    ) {
        Box(Modifier.fillMaxWidth(p).height(height).clip(CircleShape).background(color))
    }
}

/** Round button that speaks text aloud. */
@Composable
fun SpeakerButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 56.dp, label: String = "Play audio", enabled: Boolean = true) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(16.dp))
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
        Text(value, color = tint, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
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
fun LoadingState(label: String = "Loading lessons…") {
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

/** Constrains content width on tablets/landscape, centered. */
@Composable
fun Centered(modifier: Modifier = Modifier, maxWidth: Dp = 640.dp, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = maxWidth).fillMaxWidth(), content = content)
    }
}
