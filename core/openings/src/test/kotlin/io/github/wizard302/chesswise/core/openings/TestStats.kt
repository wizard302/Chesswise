package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.parseSan
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Plays SAN moves from the start, e.g. "e4 e5 Nf3". */
fun movesOf(sans: String, start: Position = Position.START): List<Move> {
    var position = start
    return sans.split(' ').filter { it.isNotEmpty() }.map { san ->
        val move = checkNotNull(position.parseSan(san)) { "Illegal $san" }
        position = position.play(move)
        move
    }
}

fun positionAfter(sans: String): Position = movesOf(sans).fold(Position.START) { position, move -> position.play(move) }

/**
 * Statistics built from lines of "moves: games" such as "e4 e5: 100" meaning that, after "e4",
 * "e5" was played in 100 games (all won by White, which tests do not care about).
 */
fun statsOf(vararg lines: Pair<String, Int>): OpeningStats {
    val byPosition = HashMap<Long, MutableList<MoveStats>>()
    for ((sans, games) in lines) {
        val moves = movesOf(sans)
        val before = moves.dropLast(1).fold(Position.START) { position, move -> position.play(move) }
        byPosition.getOrPut(before.hash) { ArrayList() } += MoveStats(moves.last(), games, 0, 0)
    }
    val out = ByteArrayOutputStream()
    OpeningStats.write(out, 1000) { position -> byPosition[position.hash].orEmpty().sortedByDescending { it.games } }
    return OpeningStats.read(ByteArrayInputStream(out.toByteArray()))
}
