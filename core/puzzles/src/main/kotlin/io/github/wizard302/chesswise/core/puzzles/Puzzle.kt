package io.github.wizard302.chesswise.core.puzzles

import io.github.wizard302.chesswise.core.chess.InvalidFenException
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.parseUci

/**
 * A puzzle. From [start], the [setupMove] (the opponent's move that sets the puzzle, when there is
 * one) gives the [position] the solver faces. The [solution] alternates the solver's moves and the
 * replies, and ends with a move of the solver.
 */
class Puzzle(
    val id: String,
    val start: Position,
    val setupMove: Move?,
    val solution: List<Move>,
    /** The puzzle's own rating, for the bundled puzzles and imported ones that give it. */
    val rating: Int? = null,
    /** Lichess theme names, such as "fork" or "mateIn2". */
    val themes: List<String> = emptyList(),
    /** For a puzzle made from a mistake in one's game: the move played there, never an answer. */
    val gameMove: Move? = null,
    /**
     * For a puzzle made from one's game, the solver's winning chances (percent) with the best move.
     * Other moves than [solution] may then be just as good, and an engine judges them.
     */
    val bestWinPercent: Double? = null,
) {
    init {
        require(solution.isNotEmpty() && solution.size % 2 == 1) { "The solution must end with a move of the solver" }
    }

    /** The position the solver faces. */
    val position: Position = setupMove?.let(start::play) ?: start

    val solver: Side get() = position.sideToMove

    /** How many moves the solver has to find. */
    val solverMoves: Int get() = (solution.size + 1) / 2

    /** Other moves than the solution can be right: an engine has to judge them. */
    val judgedByEngine: Boolean get() = bestWinPercent != null

    /** All the moves from [start]: the setup move, if any, then the solution. */
    val allMoves: List<Move> get() = listOfNotNull(setupMove) + solution

    companion object {
        /**
         * A puzzle in the Lichess database's form: [fen] before the opponent's move, then the UCI
         * [moves] starting with that move. Null if the position or a move does not read.
         */
        fun fromLichess(id: String, fen: String, moves: String, rating: Int? = null, themes: List<String> = emptyList()): Puzzle? {
            val start = parseFen(fen) ?: return null
            val line = parseLine(start, moves) ?: return null
            if (line.size < 2 || line.size % 2 != 0) return null
            return Puzzle(id, start, line.first(), line.drop(1), rating, themes)
        }

        /** A puzzle where the side to move in [fen] solves at once, with no setup move. */
        fun fromSolution(id: String, fen: String, moves: String, rating: Int? = null): Puzzle? {
            val start = parseFen(fen) ?: return null
            val line = parseLine(start, moves) ?: return null
            if (line.isEmpty()) return null
            return Puzzle(id, start, null, if (line.size % 2 == 0) line.dropLast(1) else line, rating)
        }

        private fun parseFen(fen: String): Position? = try {
            Position.fromFen(fen.trim())
        } catch (_: InvalidFenException) {
            null
        }

        /** The UCI [moves] played one after another from [start]; null if one is not legal. */
        fun parseLine(start: Position, moves: String): List<Move>? {
            var position = start
            val line = ArrayList<Move>()
            for (word in moves.trim().split(' ')) {
                if (word.isEmpty()) continue
                val move = position.parseUci(word) ?: return null
                line += move
                position = position.play(move)
            }
            return line
        }
    }
}

/** UCI moves separated by spaces, as stored. */
fun List<Move>.toUciLine(): String = joinToString(" ") { it.toUci() }
