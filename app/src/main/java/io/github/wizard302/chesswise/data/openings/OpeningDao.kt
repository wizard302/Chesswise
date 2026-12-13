package io.github.wizard302.chesswise.data.openings

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OpeningDao {
    @Query("SELECT * FROM opening_cards")
    fun cards(): Flow<List<OpeningCardEntity>>

    @Query("SELECT * FROM opening_cards")
    suspend fun allCards(): List<OpeningCardEntity>

    @Upsert
    suspend fun saveCards(cards: List<OpeningCardEntity>)

    @Query("SELECT * FROM opening_courses ORDER BY startedAt")
    fun startedCourses(): Flow<List<StartedCourseEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun startCourse(course: StartedCourseEntity)

    @Query("DELETE FROM opening_courses WHERE courseId = :courseId")
    suspend fun leaveCourse(courseId: String)

    @Query("SELECT * FROM user_repertoires ORDER BY createdAt")
    fun userRepertoires(): Flow<List<UserRepertoireEntity>>

    @Insert
    suspend fun insertRepertoire(repertoire: UserRepertoireEntity): Long

    @Query("DELETE FROM user_repertoires WHERE id = :id")
    suspend fun deleteRepertoire(id: Long)
}
