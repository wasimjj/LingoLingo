package com.multilingo.app.ui.me

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.domain.AchievementTier
import com.multilingo.app.domain.Achievements
import com.multilingo.app.ui.components.popIn
import com.multilingo.app.ui.theme.LocalReduceMotion
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.Motion

/** Tier colours, light to deep. Decoration only (the title says what was earned), the same in every theme. */
internal fun tierColors(t: AchievementTier?): List<Color> = when (t) {
    AchievementTier.GOLD -> listOf(Color(0xFFFFD970), Color(0xFFD99A0B))
    AchievementTier.SILVER -> listOf(Color(0xFFC9D1DA), Color(0xFF6F7C8A))
    AchievementTier.BRONZE, null -> listOf(Color(0xFFF0B98A), Color(0xFFB5652B))
}

/** What an achievement counts, as an icon. */
@Composable
private fun badgeIcon(id: String): Painter = when {
    id.startsWith("perfect") -> painterResource(R.drawable.ic_star)
    id.startsWith("checkpoint") -> rememberVectorPainter(Icons.Filled.CheckCircle)
    id.startsWith("level") -> painterResource(R.drawable.ic_chart)
    id.startsWith("streak") -> painterResource(R.drawable.ic_flame)
    id.startsWith("words") -> rememberVectorPainter(Icons.Filled.List)
    id.startsWith("xp") -> painterResource(R.drawable.ic_bolt)
    id.startsWith("scenario") -> rememberVectorPainter(Icons.Filled.Person)
    id.startsWith("tutor") -> rememberVectorPainter(Icons.Filled.Face)
    id.startsWith("speaker") -> painterResource(R.drawable.ic_speaker)
    else -> painterResource(R.drawable.ic_book) // lessons
}

/**
 * An achievement's badge: its icon on a disc in its tier's colours, or greyed out while not earned. [reveal]: just earned, so it pops
 * in and a light shine crosses it once (neither with reduced motion). Decoration for TalkBack: the row next to it says it all.
 */
@Composable
fun AchievementBadge(id: String, earned: Boolean, modifier: Modifier = Modifier, size: Dp = 40.dp, reveal: Boolean = false) {
    val c = LocalSoft.current
    val tier = remember(id) { Achievements.all.firstOrNull { it.id == id }?.tier }
    val reduce = LocalReduceMotion.current
    val shine = remember { Animatable(if (reveal && !reduce) 0f else 1f) }
    if (reveal && !reduce) LaunchedEffect(Unit) { shine.animateTo(1f, tween(Motion.REWARD, Motion.EMPHASIS, Motion.Enter)) }
    val colors = tierColors(tier)
    Box(
        (if (reveal) modifier.popIn() else modifier).size(size).clip(CircleShape)
            .background(if (earned) Brush.linearGradient(colors) else Brush.linearGradient(listOf(c.inset, c.inset)))
            .border(2.dp, if (earned) colors.last() else c.line, CircleShape)
            .drawWithContent {
                drawContent()
                val p = shine.value
                if (p in 0.001f..0.999f) { // a light band sweeping across, once
                    val x = -size.toPx() + p * 3 * size.toPx()
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .55f), Color.Transparent),
                        Offset(x, 0f), Offset(x + this.size.width * .6f, this.size.height)))
                }
            },
        contentAlignment = Alignment.Center,
    ) { Icon(badgeIcon(id), null, Modifier.size(size * .5f), tint = if (earned) Color.White else c.muted) }
}
