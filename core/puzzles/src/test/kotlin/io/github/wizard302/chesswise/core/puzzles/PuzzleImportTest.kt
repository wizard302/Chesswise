package io.github.wizard302.chesswise.core.puzzles

import io.github.wizard302.chesswise.core.chess.Side
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PuzzleImportTest {
    @Test
    fun readsTheLichessCsvWithItsHeader() {
        val csv = """
            PuzzleId,FEN,Moves,Rating,RatingDeviation,Popularity,NbPlays,Themes,GameUrl,OpeningTags
            0000D,5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27,d3d6 f8d8 d6d8 f6d8,1460,75,96,37953,advantage endgame short,https://lichess.org/F8M8OS71#53,
            bad,5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27,e2e4 f8d8,1460,75,96,37953,short,,
        """.trimIndent()
        val read = PuzzleImport.read(StringReader(csv))
        assertEquals(1, read.puzzles.size)
        assertEquals(1, read.skipped)
        val puzzle = read.puzzles.single()
        assertEquals("0000D", puzzle.id)
        assertEquals(1460, puzzle.rating)
        assertEquals(listOf("advantage", "endgame", "short"), puzzle.themes)
        assertEquals(Side.BLACK, puzzle.solver)
    }

    @Test
    fun readsHeaderlessCsvInTheDatabasesOrder() {
        val csv = "x1,5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27,d3d6 f8d8 d6d8 f6d8,1460\n"
        val puzzle = PuzzleImport.read(StringReader(csv)).puzzles.single()
        assertEquals(2, puzzle.solverMoves)
    }

    @Test
    fun readsPgnWhereTheSideToMoveSolves() {
        val pgn = """
            [Event "Mate in 2"]
            [SetUp "1"]
            [FEN "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"]

            1. Ra8# 1-0

            [Event "From the start"]

            1. e4 e5 2. Qh5 Nc6 *

            [Event "Empty"]

            *
        """.trimIndent()
        val read = PuzzleImport.read(StringReader(pgn))
        assertEquals(2, read.puzzles.size)
        assertEquals(1, read.skipped)
        val mate = read.puzzles[0]
        assertNull(mate.setupMove)
        assertEquals(Side.WHITE, mate.solver)
        assertEquals(listOf("a1a8"), mate.solution.map { it.toUci() })
        // A line that ends with the opponent's move loses that move.
        assertEquals(listOf("e2e4", "e7e5", "d1h5"), read.puzzles[1].solution.map { it.toUci() })
    }
}
