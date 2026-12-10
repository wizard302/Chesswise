package io.github.wizard302.chesswise.core.puzzles

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.parseUci
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleAttemptTest {
    // From the Lichess database: black's Rf8-d8?? walks into a back-rank sequence.
    private val puzzle = Puzzle.fromLichess(
        id = "0000D",
        fen = "5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27",
        moves = "d3d6 f8d8 d6d8 f6d8",
        rating = 1460,
        themes = listOf("advantage", "endgame", "short"),
    )!!

    private fun Puzzle.move(attempt: PuzzleAttempt, uci: String): Move = attempt.position.parseUci(uci)!!

    @Test
    fun readsALichessPuzzle() {
        assertEquals(Side.BLACK, puzzle.solver)
        assertEquals(2, puzzle.solverMoves)
        assertEquals("d3d6", puzzle.setupMove!!.toUci())
        assertEquals(listOf("f8d8", "d6d8", "f6d8"), puzzle.solution.map { it.toUci() })
    }

    @Test
    fun theSolutionSolvesThePuzzle() {
        val attempt = PuzzleAttempt(puzzle)
        assertEquals(1, attempt.moveNumber)
        val first = attempt.judge(puzzle.move(attempt, "f8d8"))
        assertEquals(Verdict.Correct(puzzle.solution[1]), first)
        assertEquals(2, attempt.moveNumber)
        assertEquals(Verdict.Solved, attempt.judge(puzzle.move(attempt, "f6d8")))
        assertTrue(attempt.solved)
        assertFalse(attempt.failed)
    }

    @Test
    fun aWrongMoveFailsButThePuzzleGoesOn() {
        val attempt = PuzzleAttempt(puzzle)
        assertEquals(Verdict.Wrong, attempt.judge(puzzle.move(attempt, "b6b3")))
        assertTrue(attempt.failed)
        assertEquals(puzzle.position, attempt.position)
        attempt.judge(puzzle.move(attempt, "f8d8"))
        assertEquals(Verdict.Solved, attempt.playExpected())
        assertTrue(attempt.solved)
        assertTrue(attempt.failed)
    }

    @Test
    fun anyMateSolvesThePuzzle() {
        // White mates with either rook on the back rank; the solution names only one.
        val mate = Puzzle.fromSolution("m", "6k1/5ppp/8/8/8/8/5PPP/R3R1K1 w - - 0 1", "a1a8")!!
        val attempt = PuzzleAttempt(mate)
        assertEquals(Verdict.Solved, attempt.judge(attempt.position.parseUci("e1e8")!!))
        assertFalse(attempt.failed)
        assertTrue(attempt.position.isCheckmate)
    }

    @Test
    fun anEngineJudgesOtherMovesInPuzzlesFromOnesGames() {
        val start = Position.fromFen("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3")
        val best = start.parseUci("f1b5")!!
        val played = start.parseUci("a2a3")!!
        val mistake = Puzzle("g", start, null, listOf(best), gameMove = played, bestWinPercent = 55.0)
        assertTrue(mistake.judgedByEngine)

        val wrong = PuzzleAttempt(mistake)
        assertEquals(Verdict.Wrong, wrong.judge(played))

        val other = PuzzleAttempt(mistake)
        assertEquals(Verdict.Unsure, other.judge(start.parseUci("f1c4")!!))
        assertFalse(other.failed)
        assertEquals(Verdict.Solved, other.accept())
        assertEquals(start.play(start.parseUci("f1c4")!!), other.position)

        val rejected = PuzzleAttempt(mistake)
        rejected.judge(start.parseUci("d2d3")!!)
        assertEquals(Verdict.Wrong, rejected.reject())
        assertTrue(rejected.failed)
    }

    @Test
    fun badInputGivesNoPuzzle() {
        assertNull(Puzzle.fromLichess("x", "not a fen", "e2e4 e7e5"))
        assertNull(Puzzle.fromLichess("x", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "e2e5 e7e5"))
        assertNull(Puzzle.fromLichess("x", "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "e2e4"))
    }
}
