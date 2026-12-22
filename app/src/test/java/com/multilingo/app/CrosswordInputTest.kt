package com.multilingo.app

import com.multilingo.app.data.ItemKind
import com.multilingo.app.data.ItemRef
import com.multilingo.app.domain.CrossEntry
import com.multilingo.app.ui.lesson.CrosswordInput
import com.multilingo.app.ui.lesson.typingRows
import org.junit.Assert.assertEquals
import org.junit.Test

/** The phone case: MONSIEUR down, ET across sharing MONSIEUR's E. */
class CrosswordInputTest {
    private fun e(word: String, row: Int, col: Int, across: Boolean, i: Int) =
        CrossEntry(ItemRef("l", ItemKind.WORD, i), word, word.uppercase(), word, null, row, col, across)
    private val entries = listOf(e("monsieur", 0, 1, false, 0), e("et", 5, 1, true, 1))
    private fun CrosswordInput.word(i: Int) = entries[i].cells.joinToString("") { cells[it]?.toString() ?: "_" }
    private fun CrosswordInput.typeAll(s: String) = s.forEach(::type)

    @Test fun clueStartsAfterACrossingLetterAndNeverOverwritesIt() {
        val x = CrosswordInput(entries)
        x.select(0); x.typeAll("MONSIEUR")
        x.select(1)
        assertEquals(1, x.cursor) // the shared E is skipped
        x.typeAll("T")
        assertEquals("ET", x.word(1))
        assertEquals("MONSIEUR", x.word(0))
        x.select(1); x.typeAll("XT") // typed over the whole word: the E stays
        assertEquals("MONSIEUR", x.word(0))
    }

    @Test fun typingTheWholeWordPassesThroughTheCrossingLetter() {
        val x = CrosswordInput(entries)
        x.select(0); x.typeAll("MONSIEUR")
        x.select(1); x.typeAll("ET") // as a learner types it, E included
        assertEquals("ET", x.word(1))
        // The phone case of 2026-12-08: LUNDI down, JEUDI across sharing the U; typing "JEUDI" gave "JEUUD".
        val days = listOf(e("lundi", 0, 2, false, 0), e("jeudi", 1, 0, true, 1))
        val y = CrosswordInput(days)
        y.select(0); "LUNDI".forEach(y::type)
        y.select(1); "JEUDI".forEach(y::type)
        assertEquals("JEUDI", days[1].cells.joinToString("") { y.cells[it].toString() })
        y.select(1); "JEDI".forEach(y::type) // or typed around the U
        assertEquals("JEUDI", days[1].cells.joinToString("") { y.cells[it].toString() })
        assertEquals("LUNDI", days[0].cells.joinToString("") { y.cells[it].toString() })
    }

    @Test fun backspaceSkipsTheCrossingLetter() {
        val x = CrosswordInput(entries)
        x.select(0); x.typeAll("MONSIEUR")
        x.select(1); x.typeAll("T"); x.back(); x.back()
        assertEquals("E_", x.word(1))
    }

    @Test fun theWordThatWroteALetterCanStillChangeIt() {
        val x = CrosswordInput(entries)
        x.select(0); x.typeAll("MONSIAUR") // wrong letter where ET crosses
        x.select(0, 5); x.typeAll("E")
        assertEquals("MONSIEUR", x.word(0))
    }

    @Test fun aLetterShownFromTheStartIsLocked() {
        val x = CrosswordInput(listOf(entries[0].copy(shown = setOf(0))))
        assertEquals(1, x.cursor)
        x.typeAll("ONSIEUR")
        assertEquals("MONSIEUR", entries[0].cells.joinToString("") { x.cells[it].toString() })
    }

    @Test fun whileTypingOnlyTheRowsAroundTheWordAreShown() {
        assertEquals(3..7, typingRows(5, 10))
        assertEquals(0..4, typingRows(0, 10))
        assertEquals(5..9, typingRows(9, 10))
        assertEquals(0..2, typingRows(1, 3)) // a small grid stays whole
    }

    @Test fun anEmptyCrossingCellCanBeTypedFromEitherWord() {
        val x = CrosswordInput(entries)
        x.select(1)
        assertEquals(0, x.cursor)
        x.typeAll("ET")
        assertEquals("_____E__", x.word(0))
    }
}
