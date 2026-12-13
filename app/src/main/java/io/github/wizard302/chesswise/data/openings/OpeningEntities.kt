package io.github.wizard302.chesswise.data.openings

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A move the learner has met in the opening trainer: in the position with [positionHash]
 * (Zobrist), play the move with [moveCode] (see core/openings `Move.code`). Shared by every
 * course that has that position and move.
 */
@Entity(tableName = "opening_cards", primaryKeys = ["positionHash", "moveCode"], indices = [Index("dueAt")])
data class OpeningCardEntity(
    val positionHash: Long,
    val moveCode: Int,
    /** Step on the repetition ladder, from 1. */
    val level: Int,
    val dueAt: Long,
    /** Times asked, and times missed. */
    val reviews: Int,
    val lapses: Int,
    val lastReviewedAt: Long,
)

/** An app course the learner has taken up. */
@Entity(tableName = "opening_courses")
data class StartedCourseEntity(
    @PrimaryKey val courseId: String,
    val startedAt: Long,
)

/** A repertoire of the learner's own, imported from PGN. */
@Entity(tableName = "user_repertoires")
data class UserRepertoireEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** "White" or "Black". */
    val side: String,
    /** The tree, as one PGN game with variations. */
    val pgn: String,
    val createdAt: Long,
)
