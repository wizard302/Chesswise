package io.github.wizard302.chesswise.core.puzzles

import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PuzzleLibraryTest {
    private val sample = """
        #themes	endgame fork mateIn1 short
        aaaaa	5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27	d3d6 f8d8 d6d8 f6d8	900	0 3
        bbbbb	5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27	d3d6 f8d8 d6d8 f6d8	1500	1
        ccccc	5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27	d3d6 f8d8	1520	2 3
        ddddd	5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27	d3d6 f8d8 d6d8 f6d8	2100
    """.trimIndent() + "\n"

    private val library = PuzzleLibrary.read(sample.byteInputStream())

    @Test
    fun readsTheIndex() {
        assertEquals(4, library.size)
        assertEquals(listOf("endgame", "fork", "mateIn1", "short"), library.themes)
        assertEquals("ccccc", library.id(2))
        assertEquals(1520, library.rating(2))
        assertEquals(2, library.solverMoves(0))
        assertEquals(1, library.solverMoves(2))
        assertTrue(library.hasTheme(0, 3))
        assertFalse(library.hasTheme(1, 3))
        assertEquals(listOf(1, 1, 1, 2), library.themeCounts.toList())
        assertEquals(2, library.indexOf("ccccc"))
        assertNull(library.indexOf("cccc"))
        assertNull(library.indexOf("zzzzz"))
        val puzzle = library.puzzle(0)
        assertEquals("aaaaa", puzzle.id)
        assertEquals(listOf("endgame", "short"), puzzle.themes)
        assertEquals(900, puzzle.rating)
    }

    @Test
    fun picksTheClosestWindowThatHasAPuzzle() {
        val random = Random(1)
        repeat(20) { assertTrue(library.pick(1510, random) in setOf(1, 2)) }
        assertEquals(3, library.pick(2000, random))
        assertEquals(0, library.pick(1500, random, theme = 0))
        assertEquals(2, library.pick(1500, random, maxSolverMoves = 1))
        assertEquals(2, library.pick(1500, random, accept = { it != 1 }))
        assertNull(library.pick(1500, random, accept = { false }))
    }

    /** The asset that ships: every puzzle reads, and those marked as mates end in mate. */
    @Test
    fun theBundledPuzzlesAreSound() {
        val asset = File("../../app/src/main/assets/puzzles.tsv")
        assumeTrue("asset not found from ${File(".").absolutePath}", asset.exists())
        val bundled = asset.inputStream().use(PuzzleLibrary::read)
        assertTrue(bundled.size > 90_000)
        val ids = HashSet<String>()
        for (index in 0 until bundled.size) {
            val puzzle = bundled.puzzle(index)
            assertTrue(ids.add(puzzle.id))
            assertEquals(bundled.solverMoves(index), puzzle.solverMoves)
            assertNotNull(puzzle.setupMove)
            val attempt = PuzzleAttempt(puzzle)
            while (!attempt.solved) attempt.playExpected()
            if ("mate" in puzzle.themes) assertTrue("${puzzle.id} should end in mate", attempt.position.isCheckmate)
        }
        // Every theme has enough puzzles for its own list.
        assertTrue(bundled.themeCounts.all { it >= 200 })
    }
}
