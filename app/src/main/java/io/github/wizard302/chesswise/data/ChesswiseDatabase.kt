package io.github.wizard302.chesswise.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.wizard302.chesswise.data.openings.OpeningCardEntity
import io.github.wizard302.chesswise.data.openings.OpeningDao
import io.github.wizard302.chesswise.data.openings.StartedCourseEntity
import io.github.wizard302.chesswise.data.openings.UserRepertoireEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleAttemptEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleDao
import io.github.wizard302.chesswise.data.puzzles.PuzzleProgressEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleRatingEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleRunEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetEntity
import io.github.wizard302.chesswise.data.puzzles.SetPuzzleEntity

/** The app's database: puzzle progress and puzzle sets, the opening trainer's cards and repertoires; later, the games. */
@Database(
    entities = [
        PuzzleRatingEntity::class,
        PuzzleAttemptEntity::class,
        PuzzleProgressEntity::class,
        PuzzleSetEntity::class,
        SetPuzzleEntity::class,
        PuzzleRunEntity::class,
        OpeningCardEntity::class,
        StartedCourseEntity::class,
        UserRepertoireEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ChesswiseDatabase : RoomDatabase() {
    abstract fun puzzles(): PuzzleDao

    abstract fun openings(): OpeningDao

    companion object {
        fun open(context: Context): ChesswiseDatabase =
            Room.databaseBuilder(context, ChesswiseDatabase::class.java, "chesswise.db").build()

        /** A database in memory, for tests. */
        fun inMemory(context: Context): ChesswiseDatabase =
            Room.inMemoryDatabaseBuilder(context, ChesswiseDatabase::class.java).allowMainThreadQueries().build()
    }
}
