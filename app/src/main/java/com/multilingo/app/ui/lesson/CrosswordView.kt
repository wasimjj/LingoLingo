package com.multilingo.app.ui.lesson

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multilingo.app.R
import com.multilingo.app.domain.AnswerChecker
import com.multilingo.app.domain.CrossEntry
import com.multilingo.app.domain.Exercise
import com.multilingo.app.domain.Grade
import com.multilingo.app.domain.UserAnswer
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.theme.LocalSoft
import com.multilingo.app.ui.theme.SoftType
import com.multilingo.app.ui.theme.Spacing

private typealias Cell = Pair<Int, Int>

/** "la ___" next to a clue: the article the word is taught with, a gender hint. */
private fun articleHint(e: CrossEntry) = e.article?.let { if (it.endsWith("'")) "${it}___" else "$it ___" }

/**
 * A small crossword: tap a word (in the grid or its clue) and type; letters go into the grid one by one, accents not
 * needed, as in French crosswords. A hint shows a letter, at most half of each word. Each word is graded on its own.
 */
@Composable
internal fun CrosswordView(vm: AppViewModel, ex: Exercise.Crossword, turn: Int, grade: Grade?, onAnswerChange: (UserAnswer?) -> Unit) {
    val c = LocalSoft.current
    val entries = ex.entries
    val cells = remember(turn) { mutableStateMapOf<Cell, Char>() }
    val given = remember(turn) { mutableStateMapOf<Cell, Boolean>() } // shown by a hint: typing skips them
    val hints = remember(turn) { mutableStateMapOf<Int, Int>() }
    var sel by remember(turn) { mutableIntStateOf(0) }
    var pos by remember(turn) { mutableIntStateOf(0) }
    val open = grade == null
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val rows = entries.maxOf { it.cells.last().first } + 1
    val cols = entries.maxOf { it.cells.last().second } + 1
    val owner = remember(entries) { entries.flatMap { e -> e.cells.map { it to e } }.groupBy({ it.first }, { it.second }) }

    var field by remember(turn) { mutableStateOf(TextFieldValue(" ", TextRange(1))) }
    fun wrong(e: CrossEntry) = e.letters.indices.any { cells[e.cell(it)] != e.letters[it] }
    fun report() {
        val full = entries.all { e -> e.cells.all { it in cells } }
        onAnswerChange(if (full) UserAnswer.MatchResult(entries.filter(::wrong).map { it.ref }.toSet()) else null)
    }
    fun select(i: Int, at: Int? = null) {
        sel = i
        val e = entries[i]
        pos = at ?: 0 // a chosen clue is typed from its first letter; a tapped cell from that cell
        field = TextFieldValue(" ", TextRange(1))
        focus.requestFocus(); keyboard?.show()
    }
    fun type(ch: Char) {
        val e = entries[sel]
        while (pos < e.letters.length && given[e.cell(pos)] == true) pos++
        if (pos >= e.letters.length) return
        cells[e.cell(pos)] = ch
        pos++
        while (pos < e.letters.length && given[e.cell(pos)] == true) pos++
        report()
    }
    fun back() {
        val e = entries[sel]
        if (pos >= e.letters.length || e.cell(pos) !in cells) pos = (pos - 1).coerceAtLeast(0)
        while (pos > 0 && given[e.cell(pos)] == true) pos--
        if (given[e.cell(pos)] != true) cells.remove(e.cell(pos))
        report()
    }
    fun hint() {
        val e = entries[sel]
        val i = e.letters.indices.firstOrNull { cells[e.cell(it)] != e.letters[it] } ?: return
        cells[e.cell(i)] = e.letters[i]; given[e.cell(i)] = true
        hints[sel] = (hints[sel] ?: 0) + 1
        report()
    }
    LaunchedEffect(open) { if (!open) keyboard?.hide() }

    // Invisible: it only carries the keyboard's letters to the grid. Each change is compared with the last one, so letters
    // typed faster than the screen redraws are neither lost nor doubled. It starts with a space so a backspace is always seen.
    BasicTextField(
        field,
        { v ->
            val old = field.text
            val keep = old.commonPrefixWith(v.text).length
            repeat(old.length - keep) { back() }
            v.text.substring(keep).forEach { ch -> AnswerChecker.stripDiacritics(ch.toString()).uppercase().firstOrNull { it in 'A'..'Z' }?.let(::type) }
            field = if (v.text.isEmpty()) TextFieldValue(" ", TextRange(1)) else v
        },
        Modifier.size(1.dp).alpha(0f).focusRequester(focus).clearAndSetSemantics {},
        enabled = open,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
    )

    // The word being typed, said by TalkBack as it fills: "1 across, twenty: V I _ _ _".
    val e = entries[sel]
    val state = e.cells.joinToString(" ") { cells[it]?.toString() ?: "_" }
    val spoken = stringResource(if (e.across) R.string.crossword_across else R.string.crossword_down, sel + 1, e.clue, state)
    // Above the grid, so it stays in sight while the keyboard is open.
    if (open) Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
        contentDescription = spoken
    }, horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
        Text((sel + 1).toString() + if (e.across) " →" else " ↓", style = SoftType.strong, color = c.muted)
        Text(e.clue + (articleHint(e)?.let { " · $it" } ?: ""), Modifier.weight(1f), style = SoftType.body, color = c.text)
        Text(state, style = SoftType.strong, color = c.accent)
    }

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = minOf(44.dp, maxWidth / cols)
        Column(Modifier.clearAndSetSemantics {}) {
            for (r in 0 until rows) Row {
                for (col in 0 until cols) {
                    val p = r to col
                    val here = owner[p]
                    if (here == null) { Spacer(Modifier.size(size)); continue }
                    val mine = entries[sel] in here
                    val cursor = open && mine && entries[sel].cell(pos) == p
                    val right = here.first().letters[here.first().cells.indexOf(p)]
                    val bg = when {
                        !open -> if (here.any(::wrong)) c.warmSoft else c.doneSoft
                        mine -> c.accentSoft
                        else -> c.surface
                    }
                    Box(
                        Modifier.size(size).padding(1.dp).clip(RoundedCornerShape(4.dp)).background(bg)
                            .border(if (cursor) 2.dp else 1.dp, if (cursor) c.accent else c.line, RoundedCornerShape(4.dp))
                            .clickable(enabled = open) {
                                val i = entries.indexOf(if (entries[sel] in here && here.size > 1) here.first { it != entries[sel] } else here.first())
                                select(i, entries[i].cells.indexOf(p))
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        entries.indexOfFirst { it.cells.first() == p }.takeIf { it >= 0 }?.let {
                            Text((it + 1).toString(), Modifier.align(Alignment.TopStart).padding(start = 2.dp), fontSize = 9.sp, color = c.muted)
                        }
                        val mineLetter = cells[p]
                        // After the answer every cell shows the right letter; a letter that was wrong is in the warm colour.
                        val letter = if (open) mineLetter else right
                        letter?.let {
                            Text(it.toString(), style = SoftType.strong, color = when {
                                open && given[p] == true -> c.muted
                                !open && mineLetter != right -> c.warm
                                else -> c.text
                            })
                        }
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        entries.forEachIndexed { i, x ->
            val chosen = open && i == sel
            val bad = !open && wrong(x)
            // Read as "1 across, two: D E _ _" (or the answer once checked), not as "1 right arrow two".
            val said = stringResource(if (x.across) R.string.crossword_across else R.string.crossword_down, i + 1, x.clue,
                if (open) x.cells.joinToString(" ") { cells[it]?.toString() ?: "_" } else x.taught)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (chosen) c.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                    // Before the answer: choose the word. After: hear it.
                    .clickable(role = Role.Button) { if (open) select(i) else vm.speak(x.taught) }
                    .heightIn(min = 48.dp).padding(horizontal = Spacing.s, vertical = Spacing.xs).clearAndSetSemantics { contentDescription = said; role = Role.Button },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text((i + 1).toString() + if (x.across) " →" else " ↓", style = SoftType.strong, color = c.muted)
                Column(Modifier.weight(1f)) {
                    Text(x.clue, style = SoftType.body, color = if (chosen) c.onAccentSoft else c.text)
                    articleHint(x)?.let { Text(it, style = SoftType.small, color = c.muted) }
                }
                if (!open) Text(x.taught, style = SoftType.strong,
                    color = if (bad) c.warm else c.done)
            }
        }
    }
    if (open) {
        val e2 = entries[sel]
        val left = e2.letters.length / 2 - (hints[sel] ?: 0)
        if (left > 0 && wrong(e2)) QuietButton(stringResource(R.string.crossword_hint, sel + 1), { hint() }, Modifier.fillMaxWidth())
    } else Text(stringResource(R.string.crossword_tap_to_hear), style = SoftType.small, color = c.muted)
}
