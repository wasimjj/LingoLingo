package com.multilingo.app.ui.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.multilingo.app.R
import com.multilingo.app.data.SoundSection
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.components.ScrollScreen
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftCard
import com.multilingo.app.ui.soft.SoftIconButton
import com.multilingo.app.ui.soft.SoftRow
import com.multilingo.app.ui.soft.SoftTag
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The sounds of French, before the learner is asked to say them: how each one is made, and course words to hear slowly
 * (tap the word) or at normal speed, one group after another to compare. Content still to be checked says so.
 */
@Composable
fun SoundsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val pack = vm.active?.packs?.firstOrNull() ?: return
    ScrollScreen(stringResource(R.string.sounds_title), onBack = onBack, bottom = {}) {
        Muted(stringResource(R.string.sounds_intro))
        pack.sounds.forEach { SoundCard(vm, it) }
    }
}

@Composable
private fun SoundCard(vm: AppViewModel, s: SoundSection) {
    val c = LocalSoft.current
    val pack = vm.active?.packs?.firstOrNull() ?: return
    val scope = rememberCoroutineScope()
    SoftCard {
        Text(s.title, Modifier.semantics { heading() }, style = SoftType.heading, color = c.text)
        if (s.review.startsWith("draft")) SoftTag(stringResource(R.string.vocab_draft))
        Text(s.body, style = SoftType.body, color = c.text)
        s.groups.forEach { (label, ids) ->
            val words = ids.mapNotNull { pack.vocab[it] }
            if (words.isEmpty()) return@forEach
            SoftRow {
                Text(label, Modifier.weight(1f), style = SoftType.strong, color = c.accent)
                // The whole group, slowly, one word after another: the easiest way to hear what the words share.
                QuietButton(stringResource(R.string.sounds_play_all), {
                    scope.launch { for (w in words) { vm.speak(w.text); delay(1600) } }
                })
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                words.forEach { w ->
                    SoftRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { vm.speak(w.text) }
                        .heightIn(min = 48.dp).padding(horizontal = Spacing.s)) {
                        Column(Modifier.weight(1f)) {
                            Text(w.text, style = SoftType.strong, color = c.text)
                            Muted(listOfNotNull(w.ipa?.let { "/$it/" }, w.gloss.firstOrNull()).joinToString(" · "))
                        }
                        SoftIconButton(painterResource(R.drawable.ic_speaker), stringResource(R.string.sounds_normal_speed, w.text), { vm.speak(w.text, normal = true) })
                    }
                }
            }
        }
    }
}
