package com.multilingo.app

import com.multilingo.app.domain.BoardRow
import com.multilingo.app.domain.BoardSeen
import com.multilingo.app.domain.boardSteps
import com.multilingo.app.net.parseBoard
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LeaderboardTest {
    private fun board(me: Int, ranks: Iterable<Int> = 1..10) = ranks.map { BoardRow("id$it", it, "n$it", 500 - 10 * it, it == me) }
    private fun places(steps: List<List<BoardRow>>) = steps.map { s -> s.first { it.me }.rank }

    @Test fun movingUpPassesOneRowAtATimeAndEndsAsTheServerSaid() {
        val rows = board(me = 6)
        val steps = boardSteps(rows, fromRank = 8)
        assertEquals(listOf(8, 7, 6), places(steps))
        assertEquals(rows, steps.last())
        steps.forEach { s ->
            assertEquals("numbers stay in order", (1..10).toList(), s.map { it.rank })
            assertEquals("nobody appears or vanishes", rows.map { it.id }.toSet(), s.map { it.id }.toSet())
        }
        // The row that was passed moves down one place.
        assertEquals(listOf(6, 7), listOf(steps[1], steps[2]).map { s -> s.first { it.id == "id7" }.rank })
    }

    @Test fun movingDownIsTheSameTheOtherWay() {
        val rows = board(me = 8)
        assertEquals(listOf(5, 6, 7, 8), places(boardSteps(rows, fromRank = 5)))
        assertEquals(rows, boardSteps(rows, fromRank = 5).last())
    }

    @Test fun noChangeNoMovement() {
        assertEquals(1, boardSteps(board(me = 4), fromRank = 4).size)
        assertEquals(1, boardSteps(board(me = 99), fromRank = 4).size) // not on the list
    }

    @Test fun aLongWayIsShortenedAndGapsInTheListAreFine() {
        assertEquals(listOf(7, 6, 5, 4, 3, 2), places(boardSteps(board(me = 2), fromRank = 10)))
        assertEquals(listOf(5, 6, 7, 8, 9, 10), places(boardSteps(board(me = 10), fromRank = 1)))
        // The first ten, then the learner's neighbours: from place 30 (not on the list) to 16.
        val rows = board(me = 16, ranks = (1..10) + (13..19))
        assertEquals(listOf(19, 18, 17, 16), places(boardSteps(rows, fromRank = 30)))
    }

    @Test fun whereTheLearnerStoodSurvivesARestart() {
        val seen = BoardSeen("ab12", 8, 140)
        assertEquals(seen, BoardSeen.parse(seen.toString()))
        assertNull(BoardSeen.parse(null)); assertNull(BoardSeen.parse("x")); assertNull(BoardSeen.parse("a|b|c"))
    }

    @Test fun readsWhatTheServerSends() {
        val b = parseBoard(JSONObject("""{"joined":true,"week_start":"2026-12-14","week_end":"2026-12-20","players":2,"to_next":21,
            "rows":[{"id":"a","rank":1,"name":"Ben","xp":60,"me":false},{"id":"b","rank":2,"name":"Ana","xp":40,"me":true}]}"""))
        assertEquals(21, b.toNext); assertEquals("Ana", b.me?.name); assertEquals(2, b.me?.rank)
        assertNull(parseBoard(JSONObject("""{"joined":false,"week_start":"2026-12-14","week_end":"2026-12-20","to_next":null,"rows":[]}""")).toNext)
    }
}
