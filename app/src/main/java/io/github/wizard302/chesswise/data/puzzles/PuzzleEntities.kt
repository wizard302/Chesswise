package io.github.wizard302.chesswise.data.puzzles

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** The player's puzzle rating (Glicko-2). One row. */
@Entity(tableName = "puzzle_rating")
data class PuzzleRatingEntity(
    @PrimaryKey val id: Int = 0,
    val rating: Double,
    val deviation: Double,
    val volatility: Double,
    /** When the rating last changed, for the deviation to grow with time away. */
    val updatedAt: Long,
)

/**
 * One finished puzzle. A puzzle is known by its key: the Lichess id for the bundled ones and
 * "s" + [SetPuzzleEntity.id] for those of one's own sets.
 */
@Entity(tableName = "puzzle_attempts", indices = [Index("puzzleKey"), Index("playedAt")])
data class PuzzleAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val puzzleKey: String,
    /** A [io.github.wizard302.chesswise.feature.puzzles.PuzzleMode] name. */
    val mode: String,
    /** Solved without a mistake or help. */
    val solved: Boolean,
    val puzzleRating: Int?,
    /** The player's rating before and after, for rated puzzles. */
    val ratingBefore: Int?,
    val ratingAfter: Int?,
    val playedAt: Long,
)

/** Where the player stands with a puzzle they have met. */
@Entity(tableName = "puzzle_progress")
data class PuzzleProgressEntity(
    @PrimaryKey val puzzleKey: String,
    val plays: Int,
    /** Solved cleanly at least once. */
    val everSolved: Boolean,
    /** Failed and not solved cleanly since: waiting in the queue of puzzles to repeat. */
    val toRepeat: Boolean,
    val lastPlayedAt: Long,
)

/** A set of puzzles of one's own: imported from a file, or the mistakes from one's games. */
@Entity(tableName = "puzzle_sets")
data class PuzzleSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** [PuzzleSetKind] name. */
    val kind: String,
    val createdAt: Long,
)

enum class PuzzleSetKind { IMPORTED, MISTAKES }

@Entity(
    tableName = "set_puzzles",
    foreignKeys = [ForeignKey(PuzzleSetEntity::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("setId")],
)
data class SetPuzzleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setId: Long,
    /** Order within the set. */
    val ordinal: Int,
    /** Position before [setupMove], or the position to solve when there is none. */
    val fen: String,
    val setupMove: String?,
    /** UCI moves, separated by spaces. */
    val solution: String,
    val rating: Int?,
    /** Lichess theme names, separated by spaces. */
    val themes: String,
    /** For a mistake from one's game: the move played there. */
    val gameMove: String?,
    /** For a mistake from one's game: the winning chances with the best move. */
    val bestWinPercent: Double?,
    /** Where the puzzle comes from, such as the players of the game; shown under the board. */
    val source: String?,
)

/** A finished streak or storm, for the records. */
@Entity(tableName = "puzzle_runs")
data class PuzzleRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,
    val score: Int,
    val playedAt: Long,
)

/** A set with how far the player has got through it. */
data class PuzzleSetSummary(
    val id: Long,
    val name: String,
    val kind: String,
    val total: Int,
    @ColumnInfo(name = "solved") val solved: Int,
)

/** A set puzzle with the player's progress on it. */
data class SetPuzzleWithProgress(
    val id: Long,
    val ordinal: Int,
    val everSolved: Boolean?,
    val plays: Int?,
)
