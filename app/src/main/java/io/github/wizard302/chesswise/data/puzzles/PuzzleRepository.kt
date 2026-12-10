package io.github.wizard302.chesswise.data.puzzles

import androidx.room.withTransaction
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.parseUci
import io.github.wizard302.chesswise.core.puzzles.Glicko
import io.github.wizard302.chesswise.core.puzzles.Glicko2
import io.github.wizard302.chesswise.core.puzzles.Puzzle
import io.github.wizard302.chesswise.core.puzzles.toUciLine
import io.github.wizard302.chesswise.data.ChesswiseDatabase
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A rated puzzle's effect on the player's rating. */
data class RatingChange(val before: Glicko, val after: Glicko) {
    val delta: Int get() = after.rating.roundToInt() - before.rating.roundToInt()
}

/** A puzzle from one of the player's sets, with a word on where it comes from. */
data class SetPuzzle(val puzzle: Puzzle, val source: String?)

/** A mistake from one's game, to be kept as a puzzle. */
data class MistakePuzzle(val puzzle: Puzzle, val source: String?)

/** The player's progress with puzzles, and their own puzzle sets. */
class PuzzleRepository(private val database: ChesswiseDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = database.puzzles()

    val rating: Flow<Glicko> = dao.rating().map { it?.toGlicko() ?: Glicko() }

    /** The latest rated results, newest first: solved or not, and the rating after. */
    fun recentRated(limit: Int = RECENT): Flow<List<PuzzleAttemptEntity>> = dao.recentRated(limit)

    val repeatCount: Flow<Int> = dao.repeatCount()

    val sets: Flow<List<PuzzleSetSummary>> = dao.setSummaries()

    fun bestRun(mode: String): Flow<Int?> = dao.bestRun(mode)

    /** Records a rated puzzle and updates the rating, as one change. */
    suspend fun recordRated(key: String, puzzleRating: Int, solved: Boolean, mode: String): RatingChange =
        database.withTransaction {
            val now = clock()
            val stored = dao.currentRating()
            val before = stored?.let { Glicko2.afterAbsence(it.toGlicko(), (now - it.updatedAt) / DAY_MILLIS) } ?: Glicko()
            val after = Glicko2.update(before, puzzleRating.toDouble(), PUZZLE_DEVIATION, if (solved) 1.0 else 0.0)
            dao.saveRating(PuzzleRatingEntity(0, after.rating, after.deviation, after.volatility, now))
            dao.insertAttempt(
                PuzzleAttemptEntity(
                    puzzleKey = key,
                    mode = mode,
                    solved = solved,
                    puzzleRating = puzzleRating,
                    ratingBefore = before.rating.roundToInt(),
                    ratingAfter = after.rating.roundToInt(),
                    playedAt = now,
                ),
            )
            updateProgress(key, solved, queueIfFailed = true, now)
            RatingChange(before, after)
        }

    /** Records a puzzle that does not count for the rating. */
    suspend fun recordPlayed(key: String, solved: Boolean, mode: String, puzzleRating: Int?, queueIfFailed: Boolean = false) {
        database.withTransaction {
            val now = clock()
            dao.insertAttempt(PuzzleAttemptEntity(0, key, mode, solved, puzzleRating, null, null, now))
            updateProgress(key, solved, queueIfFailed, now)
        }
    }

    private suspend fun updateProgress(key: String, solved: Boolean, queueIfFailed: Boolean, now: Long) {
        val old = dao.progress(key)
        dao.saveProgress(
            PuzzleProgressEntity(
                puzzleKey = key,
                plays = (old?.plays ?: 0) + 1,
                everSolved = solved || old?.everSolved == true,
                toRepeat = if (solved) false else queueIfFailed || old?.toRepeat == true,
                lastPlayedAt = now,
            ),
        )
    }

    suspend fun playedKeys(): Set<String> = dao.playedKeys().toHashSet()

    suspend fun repeatQueue(): List<String> = dao.repeatQueue()

    suspend fun recordRun(mode: String, score: Int) {
        dao.insertRun(PuzzleRunEntity(mode = mode, score = score, playedAt = clock()))
    }

    // --- The player's sets ---

    /** Stores [puzzles] as a new set named [name]; returns its id. */
    suspend fun importSet(name: String, puzzles: List<Puzzle>): Long = database.withTransaction {
        val id = dao.insertSet(PuzzleSetEntity(name = name, kind = PuzzleSetKind.IMPORTED.name, createdAt = clock()))
        dao.insertSetPuzzles(puzzles.mapIndexed { index, puzzle -> puzzle.toEntity(id, index, source = null) })
        id
    }

    suspend fun deleteSet(id: Long) = dao.deleteSet(id)

    suspend fun setName(id: Long): String? = dao.set(id)?.name

    /** Adds mistakes to the set of one's mistakes, leaving out any already there; returns how many were added. */
    suspend fun addMistakes(mistakes: List<MistakePuzzle>, setName: String): Int = database.withTransaction {
        val setId = dao.setOfKind(PuzzleSetKind.MISTAKES.name)?.id
            ?: dao.insertSet(PuzzleSetEntity(name = setName, kind = PuzzleSetKind.MISTAKES.name, createdAt = clock()))
        val known = dao.setPuzzleSignatures(setId).toHashSet()
        var ordinal = dao.lastOrdinal(setId)
        val fresh = mistakes.map { it.puzzle.toEntity(setId, ++ordinal, it.source) }.filter { known.add(it.fen + " " + it.solution) }
        dao.insertSetPuzzles(fresh)
        fresh.size
    }

    /** The set's puzzles to go through: those not solved yet, or all of them once every one is. */
    suspend fun setQueue(setId: Long): List<Long> {
        val all = dao.setProgress(setId)
        val unsolved = all.filter { it.everSolved != true }
        return (unsolved.ifEmpty { all }).map { it.id }
    }

    suspend fun setPuzzle(id: Long): SetPuzzle? {
        val entity = dao.setPuzzle(id) ?: return null
        val start = Position.fromFenOrNull(entity.fen) ?: return null
        val setup = entity.setupMove?.let { start.parseUci(it) ?: return null }
        val solverStart = setup?.let(start::play) ?: start
        val solution = Puzzle.parseLine(solverStart, entity.solution) ?: return null
        if (solution.isEmpty() || solution.size % 2 == 0) return null
        val puzzle = Puzzle(
            id = setPuzzleKey(id),
            start = start,
            setupMove = setup,
            solution = solution,
            rating = entity.rating,
            themes = entity.themes.split(' ').filter { it.isNotEmpty() },
            gameMove = entity.gameMove?.let(solverStart::parseUci),
            bestWinPercent = entity.bestWinPercent,
        )
        return SetPuzzle(puzzle, entity.source)
    }

    private fun Puzzle.toEntity(setId: Long, ordinal: Int, source: String?) = SetPuzzleEntity(
        setId = setId,
        ordinal = ordinal,
        fen = start.toFen(),
        setupMove = setupMove?.toUci(),
        solution = solution.toUciLine(),
        rating = rating,
        themes = themes.joinToString(" "),
        gameMove = gameMove?.toUci(),
        bestWinPercent = bestWinPercent,
        source = source,
    )

    private fun PuzzleRatingEntity.toGlicko() = Glicko(rating, deviation, volatility)

    companion object {
        /** The bundled puzzles' ratings are settled; this is about what Lichess has for them. */
        const val PUZZLE_DEVIATION = 75.0
        const val RECENT = 20
        private const val DAY_MILLIS = 86_400_000.0

        fun setPuzzleKey(id: Long) = "s$id"
    }
}
