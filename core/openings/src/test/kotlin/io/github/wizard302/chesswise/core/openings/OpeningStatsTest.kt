package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.toSan
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningStatsTest {
    @Test
    fun movesAreReadBackWithTheirResults() {
        val out = ByteArrayOutputStream()
        val e4 = movesOf("e4").single()
        val d4 = movesOf("d4").single()
        OpeningStats.write(out, 42) { position ->
            if (position.hash == Position.START.hash) listOf(MoveStats(e4, 300, 200, 100), MoveStats(d4, 5, 6, 7)) else emptyList()
        }
        val stats = OpeningStats.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(42, stats.totalGames)
        assertEquals(listOf(MoveStats(e4, 300, 200, 100), MoveStats(d4, 5, 6, 7)), stats[Position.START])
        assertEquals(600, stats[Position.START][0].games)
        assertTrue(stats[Position.START.play(e4)].isEmpty())
    }

    @Test
    fun transpositionsShareOnePosition() {
        val stats = statsOf(
            "e4" to 100, "d4" to 90,
            "e4 Nf6" to 40, "d4 Nf6" to 60,
            "e4 Nf6 d4" to 20, "d4 Nf6 e4" to 10,
            // Reached by both move orders; written once.
            "e4 Nf6 d4 Nxe4" to 5,
        )
        val after = positionAfter("d4 Nf6 e4")
        assertEquals(positionAfter("e4 Nf6 d4").hash, after.hash)
        assertEquals(listOf("Nxe4"), stats[after].map { after.toSan(it.move) })
        assertEquals(6, stats.size)
    }

    @Test
    fun castlingAndPromotionCodesRoundTrip() {
        val castling = Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        for (move in castling.legalMoves) assertEquals(move, castling.moveForCode(move.code()))
        val promotion = Position.fromFen("8/P6k/8/8/8/8/8/K7 w - - 0 1")
        for (move in promotion.legalMoves) assertEquals(move, promotion.moveForCode(move.code()))
    }

    @Test(expected = IOException::class)
    fun otherFilesAreRefused() {
        OpeningStats.read(ByteArrayInputStream("ECO\tname\tmoves\n".toByteArray()))
    }
}
