package io.github.wizard302.chesswise.core.puzzles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PuzzleRunsTest {
    @Test
    fun aStreakGetsHarderAndEndsAtTheFirstMistake() {
        val streak = StreakRun()
        assertEquals(StreakRun.FIRST_RATING, streak.nextRating())
        streak.onSet()
        streak.onSolved()
        assertEquals(StreakRun.FIRST_RATING + StreakRun.STEP, streak.nextRating())
        assertTrue(streak.skip())
        assertFalse(streak.skip())
        streak.onMistake()
        assertTrue(streak.over)
        assertEquals(1, streak.solved)
    }

    @Test
    fun theStormClockStartsWithTheFirstMoveAndCountsMistakesAndCombos() {
        val storm = StormRun()
        assertEquals(StormRun.DURATION_MILLIS, storm.timeLeft(now = 5_000))
        storm.start(now = 10_000)
        assertEquals(StormRun.DURATION_MILLIS - 1_000, storm.timeLeft(now = 11_000))

        storm.onMistake()
        assertEquals(StormRun.DURATION_MILLIS - 11_000, storm.timeLeft(now = 11_000))

        val bonuses = (1..30).map { storm.onRightMove() }
        assertEquals(3, bonuses[4])
        assertEquals(5, bonuses[11])
        assertEquals(7, bonuses[19])
        assertEquals(10, bonuses[29])
        assertEquals(25, bonuses.sum())
        assertEquals(30, storm.bestCombo)
        assertEquals(StormRun.DURATION_MILLIS - 11_000 + 25_000, storm.timeLeft(now = 11_000))

        assertFalse(storm.isOver(now = 11_000))
        assertTrue(storm.isOver(now = 10_000 + StormRun.DURATION_MILLIS + 15_000))
        assertEquals(0, storm.timeLeft(now = 1_000_000))
    }
}
