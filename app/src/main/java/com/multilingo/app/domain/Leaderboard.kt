package com.multilingo.app.domain

import java.time.LocalDate

/** One learner on the weekly board. [id] is the same for the whole week and only for that week. */
data class BoardRow(val id: String, val rank: Int, val name: String, val xp: Int, val me: Boolean)

/** This week's ranking as the server sent it: the first places and the learner's neighbours. Never made up on the phone. */
data class Board(val joined: Boolean, val weekStart: LocalDate, val weekEnd: LocalDate, val toNext: Int? = null, val rows: List<BoardRow> = emptyList()) {
    val me: BoardRow? get() = rows.firstOrNull { it.me }
}

/** Where the learner stood when they last looked at the board: their movement is shown from here. */
data class BoardSeen(val id: String, val rank: Int, val xp: Int) {
    override fun toString() = "$id|$rank|$xp"

    companion object {
        fun parse(s: String?): BoardSeen? = s?.split('|')?.takeIf { it.size == 3 }?.let { (id, rank, xp) -> BoardSeen(id, rank.toIntOrNull() ?: return null, xp.toIntOrNull() ?: return null) }
    }
}

/**
 * The board from the learner's old place to the new one, one place at a time (at most [most]), ending with [rows]. Rows keep their
 * ids, so the list can move them; whoever is passed changes place, and number, with them. One entry: the place did not change.
 */
fun boardSteps(rows: List<BoardRow>, fromRank: Int, most: Int = 5): List<List<BoardRow>> {
    val end = rows.indexOfFirst { it.me }
    if (end < 0 || rows[end].rank == fromRank) return listOf(rows)
    val up = fromRank > rows[end].rank
    val start = if (up) rows.indexOfLast { it.rank <= fromRank }.coerceIn(end, end + most) else rows.indexOfFirst { it.rank >= fromRank }.coerceIn((end - most).coerceAtLeast(0), end)
    val others = rows.filterNot { it.me }
    return (if (up) start downTo end else start..end).map { at ->
        (others.take(at) + rows[end] + others.drop(at)).mapIndexed { i, r -> r.copy(rank = rows[i].rank) }
    }
}
