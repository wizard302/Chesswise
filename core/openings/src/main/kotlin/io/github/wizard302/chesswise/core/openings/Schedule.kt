package io.github.wizard302.chesswise.core.openings

/** How well a card is known: its [level] on the ladder and when it is due again. */
data class CardState(
    /** 1 for a card just learned or just missed, up to [Schedule.MAX_LEVEL]. */
    val level: Int,
    /** When the card wants to be asked again, in milliseconds since the epoch. */
    val dueAt: Long,
) {
    fun isDue(now: Long): Boolean = dueAt <= now
}

/**
 * The spaced repetition ladder, taken from Matewave: 4 hours, then 1, 3, 7, 16, 35 and 90 days.
 * A card answered right climbs one step; a miss or a hint sends it back to the first.
 */
object Schedule {
    private const val HOUR = 60L * 60 * 1000
    private const val DAY = 24 * HOUR

    /** The wait after reaching each level, from level 1. */
    val INTERVALS: List<Long> = listOf(4 * HOUR, DAY, 3 * DAY, 7 * DAY, 16 * DAY, 35 * DAY, 90 * DAY)

    val MAX_LEVEL: Int = INTERVALS.size

    /** A card seen for the first time. */
    fun learned(now: Long): CardState = CardState(1, now + INTERVALS[0])

    /** [state] after an answer. A card that was not due yet keeps its place on the ladder. */
    fun answered(state: CardState?, correct: Boolean, now: Long): CardState = when {
        state == null -> learned(now)
        !correct -> CardState(1, now + INTERVALS[0])
        !state.isDue(now) -> state
        else -> {
            val level = (state.level + 1).coerceAtMost(MAX_LEVEL)
            CardState(level, now + INTERVALS[level - 1])
        }
    }
}

/** Where a repertoire stands for its learner. */
data class RepertoireProgress(
    /** Cards the learner has seen. */
    val learned: Int,
    /** Of them, cards due now. */
    val due: Int,
    /** Cards never seen. */
    val new: Int,
    /** Lines with at least one card never seen. */
    val newLines: Int,
    /** When the next card falls due, if none is due now. */
    val nextDueAt: Long?,
) {
    val total: Int get() = learned + new
}

/** Chooses what to practise next in a [repertoire], given the card states. */
class TrainingPlan(
    private val repertoire: Repertoire,
    private val states: Map<CardKey, CardState>,
    private val now: Long,
) {
    private fun cardsOf(line: Line): List<CardKey> = line.nodes.mapNotNull(repertoire::cardOf)

    val progress: RepertoireProgress by lazy {
        val cards = repertoire.cards
        val known = cards.filter { it in states }
        val due = known.count { states.getValue(it).isDue(now) }
        val nextDue = if (due > 0) null else known.minOfOrNull { states.getValue(it).dueAt }
        RepertoireProgress(
            learned = known.size,
            due = due,
            new = cards.size - known.size,
            newLines = repertoire.lines.count { line -> cardsOf(line).any { it !in states } },
            nextDueAt = nextDue,
        )
    }

    /** The first line in book order with a card never seen, or null when all are learned. */
    fun nextNewLine(): Line? = repertoire.lines.firstOrNull { line -> cardsOf(line).any { it !in states } }

    /**
     * The line that asks the most due cards, or null if nothing is due. A line is then played
     * through and only its due cards are asked, so this clears the most at once.
     */
    fun nextReviewLine(): Line? {
        var best: Line? = null
        var bestCount = 0
        for (line in repertoire.lines) {
            val count = cardsOf(line).distinct().count { states[it]?.isDue(now) == true }
            if (count > bestCount) {
                best = line
                bestCount = count
            }
        }
        return best
    }
}
