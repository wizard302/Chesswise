package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.toSan
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseBuilderTest {
    private val stats = statsOf(
        "e4" to 1000,
        "e4 e5" to 500, "e4 c5" to 400, "e4 a6" to 50, "e4 h5" to 50,
        "e4 e5 Qh5" to 300, "e4 e5 Nf3" to 200,
        "e4 e5 Nf3 Nc6" to 180,
        "e4 e5 Nf3 Nc6 Bb5" to 150,
        "e4 c5 Nf3" to 390,
        "e4 c5 Nf3 d6" to 200, "e4 c5 Nf3 Nc6" to 150,
        "e4 c5 Nf3 d6 d4" to 190,
        "e4 a6 d4" to 49,
    )

    /** Dislikes 2. Qh5, likes everything else equally. */
    private val judge = object : MoveJudge {
        override fun bestScore(position: Position): Int = 0

        override fun scoreAfter(position: Position, move: Move): Int = if (position.toSan(move) == "Qh5") -80 else -10
    }

    @Test
    fun ourMoveIsThePopularSoundOneAndRepliesBranch() {
        val game = buildCourse(stats, Side.WHITE, movesOf("e4"), judge, CourseShape(minGames = 40, minLineShare = 0.2))
        assertEquals(
            // 1...a6 and 1...h5 are too rare; 2...Nc6 3. Bb5 is followed; 2...Nc6 in the Sicilian is under 0.2 of the line.
            "1. e4 e5 (1... c5 2. Nf3 d6 3. d4) 2. Nf3 Nc6 3. Bb5 *",
            Pgn.write(game).substringAfter("\n\n").trim(),
        )
    }

    @Test
    fun linesEndOnOurMove() {
        // With 2. Nf3 not trusted, 1...e5 would be an opponent's move without an answer.
        val game = buildCourse(stats, Side.WHITE, movesOf("e4"), judge, CourseShape(minGames = 450, minLineShare = 0.01))
        assertEquals("1. e4 *", Pgn.write(game).substringAfter("\n\n").trim())
    }

    @Test
    fun booksFollowTheirLineAndTheStatistics() {
        val repertoire = Repertoire("c:test", Side.BLACK, Pgn.parse("1. e4 (1. d4 d5) 1... c5 2. Nf3 d6 *").single().game)
        val book = RepertoireBook(repertoire, stats)
        // As White, the bot picks one of the covered first moves: by popularity, so 1. d4, which
        // has no games in these statistics, is all but never played; without statistics, either.
        assertEquals(setOf(movesOf("e4").single()), (0 until 50).map { book.pick(Position.START, Random(it)) }.toSet())
        val unweighted = RepertoireBook(repertoire, OpeningStats.EMPTY)
        val random = Random(1)
        val firsts = (0 until 50).map { unweighted.pick(Position.START, random) }.toSet()
        assertEquals(setOf(movesOf("e4").single(), movesOf("d4").single()), firsts)
        // As Black it answers from the repertoire.
        assertEquals(movesOf("e4 c5").last(), book.pick(positionAfter("e4"), Random(0)))
        assertNull(book.pick(positionAfter("e4 e5"), Random(0)))

        val variety = StatsBook(stats, maxPly = 2, minShare = 0.1, minGames = 40)
        val replies = (0 until 200).mapNotNull { variety.pick(positionAfter("e4"), random) }.map { positionAfter("e4").toSan(it) }
        assertEquals(setOf("e5", "c5"), replies.toSet())
        assertNull(variety.pick(positionAfter("e4 e5"), Random(0)))

        val line = LineBook(movesOf("d4 d5 c4"))
        assertEquals(movesOf("d4 d5 c4").last(), (line then variety).pick(positionAfter("d4 d5"), Random(0)))
        assertEquals(movesOf("d4").single(), (line then variety).pick(Position.START, Random(0)))
    }
}
