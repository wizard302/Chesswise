package io.github.wizard302.chesswise.core.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Glicko2Test {
    @Test
    fun matchesTheExampleInGlickmansPaper() {
        val player = Glicko(1500.0, 200.0, 0.06)
        val results = listOf(
            GlickoResult(1400.0, 30.0, 1.0),
            GlickoResult(1550.0, 100.0, 0.0),
            GlickoResult(1700.0, 300.0, 0.0),
        )
        val after = Glicko2.update(player, results, tau = 0.5)
        assertEquals(1464.06, after.rating, 0.01)
        assertEquals(151.52, after.deviation, 0.01)
        assertEquals(0.05999, after.volatility, 0.00001)
    }

    @Test
    fun aWinRaisesTheRatingAndALossLowersIt() {
        val start = Glicko()
        assertTrue(start.provisional)
        val won = Glicko2.update(start, 1500.0, 75.0, 1.0)
        val lost = Glicko2.update(start, 1500.0, 75.0, 0.0)
        assertTrue(won.rating > 1500)
        assertTrue(lost.rating < 1500)
        assertTrue(won.deviation < start.deviation)
    }

    @Test
    fun manyResultsSettleTheRating() {
        var player = Glicko()
        // Solves everything up to 1800 and nothing above.
        repeat(200) { i ->
            val opponent = 1200.0 + (i % 13) * 100
            player = Glicko2.update(player, opponent, 75.0, if (opponent <= 1800) 1.0 else 0.0)
        }
        assertFalse(player.provisional)
        assertEquals(1850.0, player.rating, 150.0)
        assertTrue(player.deviation >= Glicko2.MIN_DEVIATION)
    }

    @Test
    fun timeAwayMakesTheRatingLessCertain() {
        val settled = Glicko(1700.0, 60.0, 0.06)
        val later = Glicko2.afterAbsence(settled, days = 365.0)
        assertEquals(1700.0, later.rating, 0.0)
        assertTrue(later.deviation > 60.0)
        assertTrue(later.deviation <= Glicko2.MAX_DEVIATION)
        assertEquals(settled, Glicko2.afterAbsence(settled, days = 0.0))
    }
}
