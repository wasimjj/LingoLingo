package com.multilingo.app.ui.components

import com.multilingo.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.multilingo.app.ui.soft.MoreBelow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.WholeWords
import com.multilingo.app.ui.soft.largeText
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.soft.raised
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale used across screens. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

/** Daily goal choices: XP, label and hint as string resources. */
val GoalOptions = listOf(
    Triple(10, R.string.goal_casual, R.string.goal_casual_hint),
    Triple(20, R.string.goal_regular, R.string.goal_regular_hint),
    Triple(30, R.string.goal_serious, R.string.goal_serious_hint),
    Triple(50, R.string.goal_intense, R.string.goal_intense_hint),
)

/** A full screen with a top bar (title + optional back) and a scrollable, width-limited body. */
@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, scroll: Boolean = true, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    ScreenFrame(title, onBack, actions) {
        Column(
            (if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()).padding(horizontal = Space.l, vertical = Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.m), content = content,
        )
    }

/** Like [ScreenScaffold] with something that stays in view below the scrolling part. */
@Composable
fun ScrollScreen(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}, bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ScreenFrame(title, onBack, actions) {
        Column(Modifier.fillMaxSize()) {
            val scroll = rememberScrollState()
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = Space.l, vertical = Space.s), verticalArrangement = Arrangement.spacedBy(Space.m), content = content)
            MoreBelow(scroll)
            Column(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s), content = bottom)
        }
    }

/** Like [ScreenScaffold] for long screens: only the visible items are composed. */
@Composable
fun LazyScreen(title: String, onBack: (() -> Unit)?, state: LazyListState = rememberLazyListState(), gap: Dp = Space.m,
               bottom: (@Composable ColumnScope.() -> Unit)? = null, content: LazyListScope.() -> Unit) =
    ScreenFrame(title, onBack) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.s),
                    verticalArrangement = Arrangement.spacedBy(gap), content = content)
            }
            if (bottom != null) MoreBelow(state)
            // Always in view, however long the list or large the text.
            if (bottom != null) Column(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s), content = bottom)
        }
    }

@Composable
private fun ScreenFrame(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}, body: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Space.s, vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back)) }
            else Spacer(Modifier.width(Space.s)) // with the bar's own padding: the margin of the content below
            WholeWords(title, MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), Modifier.weight(1f), on = Modifier.semantics { heading() })
            if (!largeText()) actions()
        }
        if (largeText()) Row(Modifier.fillMaxWidth().padding(horizontal = Space.s), horizontalArrangement = Arrangement.End) { actions() }
        Centered(Modifier.weight(1f)) { body() }
    }
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, container: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    // A soft raised surface; tinted containers stay flat, because tint already sets them apart.
    Column(
        modifier.fillMaxWidth().raised(depth = if (container == null) 4.dp else 0.dp, color = container ?: MaterialTheme.colorScheme.surface, border = container)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        if (title != null) SoftHeading(title)
        content()
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier, emoji: String? = null) {
    Box(modifier.raised(16.dp, 3.dp)) {
        Column(Modifier.padding(Space.m).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (emoji != null) Text(emoji, Modifier.clearAndSetSemantics {}, style = SoftType.title)
            Text(value, style = SoftType.title)
            WholeWords(label, SoftType.label, color = LocalSoft.current.muted)
        }
    }
}

/** A round badge with a number or emoji (levels, scenario stars). */
@Composable
fun Badge(text: String, color: Color, onColor: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(text, color = onColor, fontWeight = FontWeight.Bold)
    }
}

/** A small rounded label, e.g. CEFR level or "AI". */
@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.secondaryContainer, onColor: Color = MaterialTheme.colorScheme.onSecondaryContainer) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = onColor,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = Space.s, vertical = 2.dp))
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is one toggle for TalkBack and has a large touch target.
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = Space.s, horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SoftType.strong, color = LocalSoft.current.text)
            if (subtitle != null) Muted(subtitle)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
