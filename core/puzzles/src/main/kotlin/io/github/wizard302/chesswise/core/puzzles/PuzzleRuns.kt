package io.github.wizard302.chesswise.core.puzzles

/**
 * A streak: puzzles one after another, a little harder each time, until the first mistake.
 * One puzzle per streak may be skipped. As Puzzle Streak on Lichess.
 */
class StreakRun {
    /** Puzzles solved so far: the score. */
    var solved: Int = 0
        private set

    var skipUsed: Boolean = false
        private set

    var over: Boolean = false
        private set

    /** How many puzzles have been set, the current one included once it is set. */
    private var set = 0

    /** The rating of the next puzzle to set. */
    fun nextRating(): Int = ratingFor(set)

    fun onSet() {
        set++
    }

    fun onSolved() {
        check(!over)
        solved++
    }

    fun onMistake() {
        over = true
    }

    /** Skips the current puzzle; false if the skip has been used already. */
    fun skip(): Boolean {
        if (skipUsed || over) return false
        skipUsed = true
        return true
    }

    companion object {
        const val FIRST_RATING = 700
        const val STEP = 35

        fun ratingFor(index: Int): Int = (FIRST_RATING + STEP * index).coerceAtMost(3000)
    }
}

/**
 * Puzzles against the clock: three minutes, each mistake costs ten seconds and moves on to the
 * next puzzle, and runs of right moves win time back. As Puzzle Storm on Lichess. The clock starts
 * with the first move.
 */
class StormRun(private val durationMillis: Long = DURATION_MILLIS) {
    var solved: Int = 0
        private set

    var mistakes: Int = 0
        private set

    /** Right moves in a row. */
    var combo: Int = 0
        private set

    var bestCombo: Int = 0
        private set

    /** Right moves in all. */
    var moves: Int = 0
        private set

    private var startedAt: Long = -1
    private var bonusMillis = 0L
    private var penaltyMillis = 0L
    private var set = 0

    val started: Boolean get() = startedAt >= 0

    fun start(now: Long) {
        if (startedAt < 0) startedAt = now
    }

    fun timeLeft(now: Long): Long {
        if (startedAt < 0) return durationMillis
        return (durationMillis + bonusMillis - penaltyMillis - (now - startedAt)).coerceAtLeast(0)
    }

    fun isOver(now: Long): Boolean = started && timeLeft(now) == 0L

    fun nextRating(): Int = ratingFor(set)

    fun onSet() {
        set++
    }

    /** A right move: returns the seconds won, if the combo has just reached a new level. */
    fun onRightMove(): Int {
        moves++
        combo++
        bestCombo = maxOf(bestCombo, combo)
        val bonus = bonusAt(combo)
        bonusMillis += bonus * 1000L
        return bonus
    }

    fun onSolved() {
        solved++
    }

    fun onMistake() {
        mistakes++
        combo = 0
        penaltyMillis += PENALTY_MILLIS
    }

    companion object {
        const val DURATION_MILLIS = 180_000L
        const val PENALTY_MILLIS = 10_000L
        const val FIRST_RATING = 700
        const val STEP = 50

        /** Storm puzzles are short ones. */
        const val MAX_SOLVER_MOVES = 3

        fun ratingFor(index: Int): Int = (FIRST_RATING + STEP * index).coerceAtMost(3000)

        /** Seconds won when the combo reaches [combo]: at 5, 12, 20 and 30, then every 10. */
        fun bonusAt(combo: Int): Int = when {
            combo == 5 -> 3
            combo == 12 -> 5
            combo == 20 -> 7
            combo >= 30 && combo % 10 == 0 -> 10
            else -> 0
        }
    }
}
