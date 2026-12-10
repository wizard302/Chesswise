package io.github.wizard302.chesswise.core.puzzles

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position

/** What a move tried in a puzzle turned out to be. */
sealed interface Verdict {
    /** The right move; the opponent answers with [reply] and the puzzle goes on. */
    data class Correct(val reply: Move) : Verdict

    /** The right move, and the last one to find (or a mate other than the solution's). */
    data object Solved : Verdict

    data object Wrong : Verdict

    /** Not the solution, but perhaps as good: an engine has to say (see [Puzzle.judgedByEngine]). */
    data object Unsure : Verdict
}

/**
 * One go at a puzzle, by the rules of Lichess: the solution's move is right, and so is any move
 * that mates. The first wrong move, a hint or a look at the solution makes the attempt a failure,
 * but the solver may go on and finish the puzzle.
 */
class PuzzleAttempt(val puzzle: Puzzle) {
    /** Index in the solution of the solver's next move. */
    var ply: Int = 0
        private set

    /** The position the solver has to move in now. */
    var position: Position = puzzle.position
        private set

    /** A wrong move was played, or help was taken. */
    var failed: Boolean = false
        private set

    var solved: Boolean = false
        private set

    /** The solver's move that is due now, counting from 1, as in "move 2 of 3". */
    val moveNumber: Int get() = ply / 2 + 1

    /** The move the solution expects now. */
    val expected: Move get() = puzzle.solution[ply]

    private var unsure: Move? = null

    fun judge(move: Move): Verdict {
        check(!solved) { "The puzzle is solved" }
        unsure = null
        if (move == expected) return right()
        if (position.play(move).isCheckmate) return solveWith(move)
        if (puzzle.judgedByEngine && move != puzzle.gameMove) {
            unsure = move
            return Verdict.Unsure
        }
        failed = true
        return Verdict.Wrong
    }

    /** Settles an [Verdict.Unsure] move: the engine found it as good as the solution's. */
    fun accept(): Verdict = solveWith(checkNotNull(unsure) { "No move to accept" })

    /** Settles an [Verdict.Unsure] move: the engine found it worse. */
    fun reject(): Verdict {
        unsure = null
        failed = true
        return Verdict.Wrong
    }

    /** Help was taken: a hint, or the solution shown. */
    fun giveUp() {
        failed = true
    }

    /** Plays the expected move for the solver, as when showing the solution. */
    fun playExpected(): Verdict = right()

    private fun right(): Verdict {
        val move = expected
        if (ply + 1 >= puzzle.solution.size) return solveWith(move)
        val reply = puzzle.solution[ply + 1]
        position = position.play(move).play(reply)
        ply += 2
        return Verdict.Correct(reply)
    }

    /** Ends the puzzle with the solver's [move], which may differ from the solution's. */
    private fun solveWith(move: Move): Verdict {
        unsure = null
        position = position.play(move)
        ply = puzzle.solution.size
        solved = true
        return Verdict.Solved
    }
}
