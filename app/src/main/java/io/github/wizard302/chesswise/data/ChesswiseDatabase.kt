package io.github.wizard302.chesswise.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.wizard302.chesswise.data.puzzles.PuzzleAttemptEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleDao
import io.github.wizard302.chesswise.data.puzzles.PuzzleProgressEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleRatingEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleRunEntity
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetEntity
import io.github.wizard302.chesswise.data.puzzles.SetPuzzleEntity

/** The app's database: the player's puzzle progress and puzzle sets; later, the games. */
@Database(
    entities = [
        PuzzleRatingEntity::class,
        PuzzleAttemptEntity::class,
        PuzzleProgressEntity::class,
        PuzzleSetEntity::class,
        SetPuzzleEntity::class,
        PuzzleRunEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ChesswiseDatabase : RoomDatabase() {
    abstract fun puzzles(): PuzzleDao

    companion object {
        fun open(context: Context): ChesswiseDatabase =
            Room.databaseBuilder(context, ChesswiseDatabase::class.java, "chesswise.db").build()

        /** A database in memory, for tests. */
        fun inMemory(context: Context): ChesswiseDatabase =
            Room.inMemoryDatabaseBuilder(context, ChesswiseDatabase::class.java).allowMainThreadQueries().build()
    }
}
