package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.PieceType
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.Square
import kotlin.random.Random

/** Opening moves for a computer opponent, played before its engine is asked. */
fun interface OpeningBook {
    /** A move for [position]; null when out of book. */
    fun pick(position: Position, random: Random): Move?

    /** Tries this book, then [other]. */
    infix fun then(other: OpeningBook): OpeningBook = OpeningBook { position, random ->
        pick(position, random) ?: other.pick(position, random)
    }

    companion object {
        val NONE = OpeningBook { _, _ -> null }
    }
}

/**
 * Variety from real games: a move played in at least [minShare] of the games in this position
 * (and at least [minGames] of them), chosen in proportion to how often it was played, during
 * the first [maxPly] half-moves of a game (counted by the move number, so a game started from
 * a position in the middle of an opening counts the moves before it).
 */
class StatsBook(
    private val stats: OpeningStats,
    private val maxPly: Int,
    private val minShare: Double = 0.05,
    private val minGames: Int = 50,
) : OpeningBook {
    override fun pick(position: Position, random: Random): Move? {
        if (position.ply >= maxPly) return null
        val moves = stats[position]
        val total = moves.sumOf { it.games }
        val candidates = moves.filter { it.games >= minGames && it.games >= total * minShare }
        return weighted(candidates.map { it.move to it.games.toDouble() }, random)
    }

    companion object {
        /**
         * How long a bot of [elo] keeps to the statistics: a few moves for a beginner, who would not
         * know the theory, up to eight moves for a master.
         */
        fun pliesFor(elo: Int?): Int = if (elo == null) 16 else ((elo - 800) / 100).coerceIn(4, 16)
    }
}

/**
 * Keeps to a repertoire: plays its answers when the bot has the repertoire's side and picks
 * among the covered replies otherwise, the more popular ones more often ([stats] gives the
 * weights; without them all replies are equally likely).
 */
class RepertoireBook(private val repertoire: Repertoire, private val stats: OpeningStats) : OpeningBook {
    override fun pick(position: Position, random: Random): Move? {
        val hash = position.hash
        if (position.sideToMove == repertoire.side) return repertoire.answers[hash]?.firstOrNull()
        val tries = repertoire.tries[hash] ?: return null
        val games = stats[position].associate { it.move to it.games }
        return weighted(tries.map { it to (games[it] ?: 0).toDouble().coerceAtLeast(1.0) }, random)
    }
}

/** Plays the moves of one line, such as a named opening, while the game follows it. */
class LineBook(moves: List<Move>, start: Position = Position.START) : OpeningBook {
    private val next = HashMap<Long, Move>()

    init {
        var position = start
        for (move in moves) {
            next.putIfAbsent(position.hash, move)
            position = position.play(move)
        }
    }

    override fun pick(position: Position, random: Random): Move? = next[position.hash]
}

/**
 * Plays the moves of several lines, such as all the named lines of one opening, wherever the
 * game reaches one of their positions; where they differ, the more popular moves more often
 * ([stats] gives the weights; moves without games count as one game).
 */
class TreeBook(lines: List<List<Move>>, private val stats: OpeningStats, start: Position = Position.START) : OpeningBook {
    private val next = HashMap<Long, MutableList<Move>>()

    init {
        for (line in lines) {
            var position = start
            for (move in line) {
                val moves = next.getOrPut(position.hash) { ArrayList(1) }
                if (move !in moves) moves += move
                position = position.play(move)
            }
        }
    }

    override fun pick(position: Position, random: Random): Move? {
        val moves = next[position.hash] ?: return null
        if (moves.size == 1) return moves[0]
        val games = stats[position].associate { it.move to it.games }
        return weighted(moves.map { it to (games[it] ?: 0).toDouble().coerceAtLeast(1.0) }, random)
    }
}

/**
 * The setup an opening aims for, for when the game has left its known lines: the first move of
 * each piece and pawn in the opening's lines, such as d4, Bf4, Nf3, e3, c3, Nbd2 and Bd3 for
 * the London System. Captures are left out: what they take depends on the position.
 *
 * [candidates] are the planned moves still to be made in a position, in the order of the lines;
 * the caller decides whether one is good enough to play.
 */
class OpeningPlan private constructor(private val steps: List<Step>, private val maxPly: Int) {
    private class Step(val side: Side, val piece: PieceType, val from: Square, val to: Square, val castling: Boolean)

    /**
     * The planned moves of the side to move that it can still make: its piece is still where
     * it started and the move is legal. Empty after [maxPly] half-moves of the game.
     */
    fun candidates(position: Position): List<Move> {
        if (position.ply >= maxPly) return emptyList()
        val side = position.sideToMove
        val result = ArrayList<Move>()
        for (step in steps) {
            if (step.side != side) continue
            val piece = position.pieceAt(step.from) ?: continue
            if (piece.side != side || piece.type != step.piece) continue
            val move = position.legalMovesFrom(step.from).firstOrNull { it.to == step.to && it.isCastling == step.castling && it.promotion == null }
            if (move != null) result += move
        }
        return result
    }

    val isEmpty: Boolean get() = steps.isEmpty()

    companion object {
        val NONE = OpeningPlan(emptyList(), 0)

        /** Long enough for an opening setup, short of the middlegame. */
        const val MAX_PLY = 24

        /** The plan of [lines], the first ones first; each piece's first move counts once. */
        fun of(lines: List<List<Move>>, start: Position = Position.START, maxPly: Int = MAX_PLY): OpeningPlan {
            val steps = ArrayList<Step>()
            val planned = HashSet<Pair<Side, Square>>()
            for (line in lines) {
                var position = start
                // Squares of pieces that have moved: a piece moving again is not a first move.
                val moved = HashSet<Square>()
                for (move in line) {
                    val piece = position.pieceAt(move.from) ?: break
                    val capture = move.isEnPassant || (!move.isCastling && position.pieceAt(move.to) != null)
                    if (move.from !in moved && !capture && move.promotion == null && planned.add(piece.side to move.from)) {
                        steps += Step(piece.side, piece.type, move.from, move.to, move.isCastling)
                    }
                    moved -= move.from
                    moved += move.to
                    move.castlingRookFrom?.let { moved -= it }
                    move.castlingRookTo?.let { moved += it }
                    position = position.play(move)
                }
            }
            return OpeningPlan(steps, maxPly)
        }
    }
}

/**
 * What a computer opponent knows of its opening: [book] moves to play as they are, the [plan] to
 * keep to once the game leaves them (each planned move to be checked by an engine), and the
 * [variety] of real games after that.
 */
class BotBook(
    val book: OpeningBook = OpeningBook.NONE,
    val plan: OpeningPlan = OpeningPlan.NONE,
    val variety: OpeningBook = OpeningBook.NONE,
) {
    companion object {
        val NONE = BotBook()
    }
}

private val Position.ply: Int get() = (fullmoveNumber - 1) * 2 + if (sideToMove == Side.BLACK) 1 else 0

private fun weighted(choices: List<Pair<Move, Double>>, random: Random): Move? {
    if (choices.isEmpty()) return null
    var roll = random.nextDouble() * choices.sumOf { it.second }
    for ((move, weight) in choices) {
        roll -= weight
        if (roll < 0) return move
    }
    return choices.last().first
}
