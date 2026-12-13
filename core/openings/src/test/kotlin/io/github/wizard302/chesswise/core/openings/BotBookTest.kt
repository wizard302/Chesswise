package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.toSan
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotBookTest {
    private fun Position.sans(moves: List<io.github.wizard302.chesswise.core.chess.Move>) = moves.map { toSan(it) }

    @Test
    fun aPlanIsTheFirstMoveOfEachPieceStillToBeMade() {
        val london = movesOf("d4 d5 Nf3 Nf6 Bf4 c5 e3 Nc6 Nbd2 e6 c3 Bd6 Bg3 O-O Bd3")
        val plan = OpeningPlan.of(listOf(london))
        // After 1. d4 e6 the game has left the line, but White's setup still fits: in the line's
        // order, without Bg3 (the bishop's second move) and Bd3 (blocked by the e-pawn for now).
        val afterE6 = positionAfter("d4 e6")
        assertEquals(listOf("Nf3", "Bf4", "e3", "Nd2", "c3"), afterE6.sans(plan.candidates(afterE6)))
        // Black's moves of the line are a plan too; e6 is made already.
        val afterNf3 = positionAfter("d4 e6 Nf3")
        assertEquals(listOf("d5", "Nf6", "c5", "Nc6", "Bd6"), afterNf3.sans(plan.candidates(afterNf3)))
        // Castling (Black's, in this line) is planned too, once it is legal.
        val ready = positionAfter("d4 e6 Nf3 Nf6 e3 Bd6 b3")
        assertTrue("O-O" in ready.sans(plan.candidates(ready)))
        // A piece that has moved elsewhere is not moved again.
        val elsewhere = positionAfter("d4 e6 Bg5 h6")
        assertTrue("Bf4" !in elsewhere.sans(plan.candidates(elsewhere)))
    }

    @Test
    fun capturesAreNotPartOfAPlanAndItEnds() {
        val plan = OpeningPlan.of(listOf(movesOf("e4 d5 exd5 Qxd5 Nc3 Qa5")), maxPly = 4)
        val start = Position.START
        assertEquals(listOf("e4", "Nc3"), start.sans(plan.candidates(start)))
        val black = positionAfter("e4")
        assertEquals(listOf("d5"), black.sans(plan.candidates(black)))
        // Past the plan's length nothing more is planned.
        assertTrue(plan.candidates(positionAfter("d4 e6 Nf3 b6")).isEmpty())
        assertTrue(OpeningPlan.NONE.isEmpty)
    }

    @Test
    fun aTreeBookPlaysAnyOfItsLinesByPopularity() {
        val stats = statsOf("d4" to 1000, "d4 Nf6" to 500, "d4 Nf6 Bf4" to 10, "d4 Nf6 Nf3" to 990)
        val book = TreeBook(listOf(movesOf("d4 Nf6 Bf4"), movesOf("d4 Nf6 Nf3 g6 Bf4"), movesOf("d4 d5 Bf4")), stats)
        val afterNf6 = positionAfter("d4 Nf6")
        val random = Random(3)
        val picks = (0 until 400).map { afterNf6.toSan(book.pick(afterNf6, random)!!) }
        assertEquals(setOf("Bf4", "Nf3"), picks.toSet())
        assertTrue(picks.count { it == "Nf3" } > 300)
        assertEquals("Bf4", positionAfter("d4 d5").let { it.toSan(book.pick(it, random)!!) })
        assertNull(book.pick(positionAfter("d4 e6"), random))
    }
}
