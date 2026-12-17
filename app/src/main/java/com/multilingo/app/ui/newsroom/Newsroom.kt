package com.multilingo.app.ui.newsroom

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.multilingo.app.ui.theme.LocalReduceMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilingo.app.R
import com.multilingo.app.data.EpisodeLine
import com.multilingo.app.data.EpisodePack
import com.multilingo.app.domain.Newsroom
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.KamiAvatar
import com.multilingo.app.ui.characters.Look
import com.multilingo.app.ui.characters.Pose
import com.multilingo.app.ui.characters.Stickman
import com.multilingo.app.ui.components.ScrollScreen
import com.multilingo.app.ui.components.Tag
import com.multilingo.app.ui.components.popIn
import com.multilingo.app.ui.lesson.TapWords
import com.multilingo.app.ui.soft.HearButton
import com.multilingo.app.ui.soft.LinkRow
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftHeading
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftShape
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

private val OnAir = Color(0xFFE5484D)

/**
 * Kami Newsroom (docs/NEWSROOM_PROPOSAL.md): two presenters read a short story line by line, then the learner can take its challenge.
 * The learner moves through the lines; each is said in its presenter's voice when it appears. Optional: nothing here blocks the course.
 */
@Composable
fun NewsroomScreen(vm: AppViewModel, id: String, onBack: () -> Unit, onVocab: (String) -> Unit, startSession: (Boolean) -> Unit) {
    val a = vm.active ?: return
    val ep = a.episodes[id] ?: return
    // 0 until lines.size: a line; lines.size: the end, with the challenge (and, after it, the closing line for the score).
    var at by rememberSaveable(id) { mutableIntStateOf(0) }
    val end = at >= ep.lines.size
    val result = vm.lastResult?.takeIf { it.episodeId == id }
    val outro = if (end) result?.let { ep.outro[Newsroom.outro(it.result.accuracy)] } else null
    val line = if (end) outro else ep.lines[at]
    LaunchedEffect(at, outro) { line?.let { vm.speakNews(ep.id, it.by, it.say) } }

    ScrollScreen(ep.title, onBack, bottom = {
        if (!end) SoftRow(gap = Spacing.s) {
            QuietButton(stringResource(R.string.newsroom_previous), { if (at > 0) at-- }, Modifier.weight(1f))
            SoftButton(stringResource(R.string.newsroom_next), { at++ }, Modifier.weight(1f))
        } else {
            // Small and above, so the thumb rests on the main button.
            QuietButton(stringResource(R.string.newsroom_again), { at = 0 }, Modifier.align(Alignment.CenterHorizontally))
            SoftButton(stringResource(R.string.newsroom_challenge), { vm.startEpisode(id, startSession) }, Modifier.fillMaxWidth())
        }
    }) {
        LOCATIONS[ep.id]?.let { Broadcast(vm, ep, line, at, it) } ?: Studio(vm, ep, line, at)
        line?.let { Subtitle(vm, ep, it) }
        if (!end) Muted(stringResource(R.string.newsroom_line, at + 1, ep.lines.size))
        result?.let { Text(stringResource(R.string.scenario_best_score, vm.episodeBest(id) ?: it.result.accuracy), style = SoftType.strong, color = LocalSoft.current.text) }
        if (!ep.review.approved) Tag(stringResource(R.string.outcome_draft))
        val words = ep.new.mapNotNull { a.vocab[it] }
        if (words.isNotEmpty()) {
            SoftHeading(stringResource(R.string.newsroom_new_words))
            SoftCard(gap = 0.dp, padding = Spacing.m) {
                words.forEachIndexed { i, v ->
                    if (i > 0) HorizontalDivider(color = LocalSoft.current.line)
                    LinkRow(v.text, v.gloss.firstOrNull(), { onVocab(v.id) }, end = { HearButton(stringResource(R.string.a11y_hear, v.text), { vm.speak(v.text) }) })
                }
            }
        }
    }
}

// Each French episode's location picture (flat, in the cast's style). Episodes without one fall back to the plain studio.
// shortcut: listed here by hand; move it into the episode data when a second course gets episodes.
private val LOCATIONS = mapOf(
    "fr.nw.l01" to R.drawable.news_l01, "fr.nw.l02" to R.drawable.news_l02, "fr.nw.l03" to R.drawable.news_l03, "fr.nw.l04" to R.drawable.news_l04,
    "fr.nw.l05" to R.drawable.news_l05, "fr.nw.l06" to R.drawable.news_l06, "fr.nw.l07" to R.drawable.news_l07, "fr.nw.l08" to R.drawable.news_l08,
    "fr.nw.l09" to R.drawable.news_l09, "fr.nw.l10" to R.drawable.news_l10, "fr.nw.l11" to R.drawable.news_l11, "fr.nw.l12" to R.drawable.news_l12,
    "fr.nw.l13" to R.drawable.news_l13, "fr.nw.l14" to R.drawable.news_l14, "fr.nw.l15" to R.drawable.news_l15, "fr.nw.l16" to R.drawable.news_l16,
    "fr.nw.l17" to R.drawable.news_l17, "fr.nw.l18" to R.drawable.news_l18, "fr.nw.l19" to R.drawable.news_l19, "fr.nw.l20" to R.drawable.news_l20,
)

/** Where the desk's top edge is in news_studio, as a share of the picture's height: the anchor shows only above it. */
private const val DESK_TOP = 0.64f

/**
 * Kami News as TV news (owner, 2026-12-16): the anchor's lines are shot in the studio, behind the desk; the reporter's lines
 * on location, in the episode's picture. A cut between the two, the channel's tag and LIVE, Kami as the channel's logo,
 * the speaker's name bar and the headline running on the ticker.
 */
@Composable
private fun Broadcast(vm: AppViewModel, ep: EpisodePack, line: EpisodeLine?, at: Int, location: Int) {
    val anchor = ep.cast.firstOrNull()
    val reporter = ep.cast.getOrNull(1)
    val who = line?.by ?: anchor
    fun lookOf(id: String?) = id?.let { vm.roles.castFor(ep.id, it) }?.let(Cast::byId)
    val look = lookOf(who)
    // On location the reporter stands with the guest last heard (cast after the two presenters), as in a street interview.
    val guest = ep.lines.take(at + 1).lastOrNull { it.by != anchor && it.by != reporter }?.by
    val reduce = LocalReduceMotion.current
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(SoftShape.control)).background(Color.Black)) {
        val h = maxHeight; val w = maxWidth
        Crossfade(who == anchor, animationSpec = tween(if (reduce) 0 else 350), label = "cutTransition") { studio ->
            Box(Modifier.fillMaxSize()) {
                Image(painterResource(if (studio) R.drawable.news_studio else location), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                if (look != null) {
                    if (studio) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(h * DESK_TOP).clipToBounds(), contentAlignment = Alignment.BottomCenter) {
                        Presenter(look, line, at, Modifier.offset(y = 48.dp).scale(1.4f)) // the desk hides everything below the waist
                    } else {
                        lookOf(reporter)?.let { Presenter(it, line?.takeIf { l -> l.by == reporter }, at,
                            Modifier.align(Alignment.BottomStart).padding(start = w * 0.12f).offset(y = 30.dp).scale(1.3f)) }
                        val animal = ep.guestEmoji[guest]
                        if (animal != null) Text(animal, Modifier.align(Alignment.BottomEnd).padding(end = w * 0.14f, bottom = h * 0.06f)
                            .popIn(line?.id?.takeIf { line.by == guest }).semantics { contentDescription = "" }, fontSize = 64.sp)
                        else lookOf(guest)?.let { Presenter(it, line?.takeIf { l -> l.by == guest }, at,
                            Modifier.align(Alignment.BottomEnd).padding(end = w * 0.12f).offset(y = 30.dp).scale(1.3f)) }
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.TopStart).padding(Spacing.s), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.newsroom_name), Modifier.clip(RoundedCornerShape(3.dp)).background(OnAir).padding(horizontal = 6.dp, vertical = 2.dp),
                style = SoftType.label, color = Color.White)
            Text(stringResource(R.string.newsroom_live), Modifier.clip(RoundedCornerShape(3.dp)).background(Color.Black.copy(alpha = .55f))
                .padding(horizontal = 6.dp, vertical = 2.dp), style = SoftType.label, color = Color.White)
        }
        KamiAvatar(Modifier.align(Alignment.TopEnd).padding(Spacing.s), size = 30.dp, expression = if (line?.gag == true) Expression.SURPRISED else Expression.HAPPY)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
            look?.let {
                Text(ep.roleNames[who] ?: it.name, Modifier.padding(start = Spacing.s).background(Color.White).padding(horizontal = 8.dp, vertical = 2.dp),
                    style = SoftType.label, color = Color(0xFF111111))
            }
            Text(stringResource(R.string.newsroom_ticker, ep.headline), Modifier.fillMaxWidth().background(OnAir.copy(alpha = .92f))
                .then(if (reduce) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)).padding(horizontal = Spacing.s, vertical = 3.dp),
                style = SoftType.label, color = Color.White, maxLines = 1)
        }
    }
}

/** The studio: the headline on the ticker, a picture on the wall screen, Kami on the desk and the two presenters behind it. */
@Composable
private fun Studio(vm: AppViewModel, ep: EpisodePack, line: EpisodeLine?, at: Int) {
    val c = LocalSoft.current
    // The anchor, and beside them whoever spoke last of the others: the reporter, or a guest with their own face and voice.
    val side = ep.lines.take(at + 1).lastOrNull { it.by != ep.cast.firstOrNull() }?.by ?: ep.cast.getOrNull(1)
    val shown = listOfNotNull(ep.cast.firstOrNull(), side)
    val looks = shown.map { who -> vm.roles.castFor(ep.id, who)?.let(Cast::byId) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SoftShape.control)).background(c.inset)) {
        Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = Spacing.m, vertical = Spacing.s), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(stringResource(R.string.newsroom_name), Modifier.clip(RoundedCornerShape(4.dp)).background(OnAir).padding(horizontal = 6.dp, vertical = 2.dp),
                style = SoftType.label, color = Color.White)
            Text(ep.headline, Modifier.weight(1f), style = SoftType.strong, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(220.dp)) {
            // The wall screen shows the line's picture, or the episode's.
            Box(Modifier.align(Alignment.TopCenter).padding(top = Spacing.m).size(96.dp, 64.dp).clip(RoundedCornerShape(8.dp)).background(c.surface),
                contentAlignment = Alignment.Center) {
                Text(line?.show ?: ep.emoji.orEmpty(), Modifier.popIn(line?.show).semantics { contentDescription = "" }, style = SoftType.title)
            }
            shown.forEachIndexed { i, who ->
                val look = looks.getOrNull(i) ?: return@forEachIndexed
                Presenter(look, line?.takeIf { it.by == who }, at, Modifier.align(if (i == 0) Alignment.BottomStart else Alignment.BottomEnd)
                    .padding(horizontal = maxWidth * 0.08f).offset(y = (-28).dp))
            }
            // The desk hides the presenters' legs; Kami sits on it and says nothing.
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().height(6.dp).background(c.accent))
                Box(Modifier.fillMaxWidth().height(42.dp).background(c.accentSoft))
            }
            KamiAvatar(Modifier.align(Alignment.BottomCenter).offset(y = (-24).dp), size = 44.dp,
                expression = if (line?.gag == true) Expression.SURPRISED else Expression.HAPPY)
        }
    }
}

/** A presenter: the one speaking takes the line's face and gesture (with a small pop, or still with reduced motion), the other listens. */
@Composable
private fun Presenter(look: Look, line: EpisodeLine?, at: Int, modifier: Modifier) {
    val face = line?.let { runCatching { Expression.valueOf(it.face.uppercase()) }.getOrNull() } ?: Expression.NEUTRAL
    val pose = line?.let { runCatching { Pose.valueOf(it.gesture.uppercase()) }.getOrNull() } ?: Pose.IDLE
    Box(modifier.then(if (line != null) Modifier.popIn(at) else Modifier)) {
        Stickman(look, Modifier.size(84.dp, 150.dp), face, pose)
    }
}

/** What is said, word by word tappable, who says it, and its meaning. Read out to screen readers as it changes. */
@Composable
private fun Subtitle(vm: AppViewModel, ep: EpisodePack, line: EpisodeLine) {
    val name = ep.roleNames[line.by] ?: vm.roles.castFor(ep.id, line.by)?.let(Cast::byId)?.name
    SoftCard(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        SoftRow(gap = Spacing.s) {
            name?.let { Text(it, Modifier.weight(1f), style = SoftType.label, color = LocalSoft.current.accent) }
            QuietButton(stringResource(R.string.vocab_slower), { vm.speakNews(ep.id, line.by, line.say, slow = true) })
            HearButton(stringResource(R.string.a11y_hear, line.say), { vm.speakNews(ep.id, line.by, line.say) })
        }
        TapWords(vm, line.say, SoftType.title)
        line.tr?.let { Muted(it) }
    }
}
