package io.github.wizard302.chesswise.data.puzzles

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PuzzleDao {
    @Query("SELECT * FROM puzzle_rating WHERE id = 0")
    fun rating(): Flow<PuzzleRatingEntity?>

    @Query("SELECT * FROM puzzle_rating WHERE id = 0")
    suspend fun currentRating(): PuzzleRatingEntity?

    @Upsert
    suspend fun saveRating(rating: PuzzleRatingEntity)

    @Insert
    suspend fun insertAttempt(attempt: PuzzleAttemptEntity)

    /** The latest rated results, newest first. */
    @Query("SELECT * FROM puzzle_attempts WHERE ratingAfter IS NOT NULL ORDER BY playedAt DESC, id DESC LIMIT :limit")
    fun recentRated(limit: Int): Flow<List<PuzzleAttemptEntity>>

    @Query("SELECT * FROM puzzle_progress WHERE puzzleKey = :key")
    suspend fun progress(key: String): PuzzleProgressEntity?

    @Upsert
    suspend fun saveProgress(progress: PuzzleProgressEntity)

    /** Keys of every puzzle met so far, so that the bundled ones are not set twice. */
    @Query("SELECT puzzleKey FROM puzzle_progress")
    suspend fun playedKeys(): List<String>

    /** Bundled puzzles failed and not solved since, oldest first. */
    @Query("SELECT puzzleKey FROM puzzle_progress WHERE toRepeat AND puzzleKey NOT LIKE 's%' ORDER BY lastPlayedAt")
    suspend fun repeatQueue(): List<String>

    @Query("SELECT COUNT(*) FROM puzzle_progress WHERE toRepeat AND puzzleKey NOT LIKE 's%'")
    fun repeatCount(): Flow<Int>

    @Insert
    suspend fun insertSet(set: PuzzleSetEntity): Long

    @Query("SELECT * FROM puzzle_sets WHERE kind = :kind LIMIT 1")
    suspend fun setOfKind(kind: String): PuzzleSetEntity?

    @Query("SELECT * FROM puzzle_sets WHERE id = :id")
    suspend fun set(id: Long): PuzzleSetEntity?

    @Query("DELETE FROM puzzle_sets WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query(
        """
        SELECT s.id, s.name, s.kind, COUNT(p.id) AS total,
            COALESCE(SUM(CASE WHEN pr.everSolved THEN 1 ELSE 0 END), 0) AS solved
        FROM puzzle_sets s
        LEFT JOIN set_puzzles p ON p.setId = s.id
        LEFT JOIN puzzle_progress pr ON pr.puzzleKey = 's' || p.id
        GROUP BY s.id
        ORDER BY s.kind = 'MISTAKES' DESC, s.createdAt DESC
        """,
    )
    fun setSummaries(): Flow<List<PuzzleSetSummary>>

    @Insert
    suspend fun insertSetPuzzles(puzzles: List<SetPuzzleEntity>)

    @Query("SELECT * FROM set_puzzles WHERE id = :id")
    suspend fun setPuzzle(id: Long): SetPuzzleEntity?

    @Query("SELECT COALESCE(MAX(ordinal), -1) FROM set_puzzles WHERE setId = :setId")
    suspend fun lastOrdinal(setId: Long): Int

    @Query("SELECT fen || ' ' || solution FROM set_puzzles WHERE setId = :setId")
    suspend fun setPuzzleSignatures(setId: Long): List<String>

    /** The set's puzzles with the progress on each, in the set's order. */
    @Query(
        """
        SELECT p.id, p.ordinal, pr.everSolved, pr.plays
        FROM set_puzzles p LEFT JOIN puzzle_progress pr ON pr.puzzleKey = 's' || p.id
        WHERE p.setId = :setId ORDER BY p.ordinal
        """,
    )
    suspend fun setProgress(setId: Long): List<SetPuzzleWithProgress>

    @Insert
    suspend fun insertRun(run: PuzzleRunEntity)

    @Query("SELECT MAX(score) FROM puzzle_runs WHERE mode = :mode")
    fun bestRun(mode: String): Flow<Int?>
}
