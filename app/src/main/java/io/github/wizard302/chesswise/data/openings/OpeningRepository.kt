package io.github.wizard302.chesswise.data.openings

import androidx.room.withTransaction
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.openings.CardKey
import io.github.wizard302.chesswise.core.openings.CardState
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.Schedule
import io.github.wizard302.chesswise.data.ChesswiseDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * The opening trainer's memory: which courses the learner has taken up, their own repertoires,
 * and how well each move is known.
 */
class OpeningRepository(
    private val database: ChesswiseDatabase,
    /** The app's courses, read from the assets when first needed. */
    private val courses: suspend () -> List<Repertoire>,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.openings()

    val allCourses: Flow<List<Repertoire>> = flow { emit(courses()) }

    /** How well each move met so far is known. */
    val states: Flow<Map<CardKey, CardState>> = dao.cards().map { cards ->
        cards.associate { CardKey(it.positionHash, it.moveCode) to CardState(it.level, it.dueAt) }
    }

    val startedCourseIds: Flow<Set<String>> = dao.startedCourses().map { list -> list.mapTo(LinkedHashSet()) { it.courseId } }

    /** The learner's own repertoires, oldest first. */
    val userRepertoires: Flow<List<Repertoire>> = dao.userRepertoires().map { list -> list.mapNotNull(::toRepertoire) }

    /** What the learner practises: the courses taken up, then their own repertoires. */
    val myRepertoires: Flow<List<Repertoire>> =
        combine(allCourses, startedCourseIds, userRepertoires) { all, started, own ->
            started.mapNotNull { id -> all.firstOrNull { it.id == id } } + own
        }

    /** A course or own repertoire by its id; null if there is no such thing (any more). */
    suspend fun repertoire(id: String): Repertoire? = when {
        id.startsWith(Repertoire.USER_PREFIX) -> userRepertoires.first().firstOrNull { it.id == id }
        else -> courses().firstOrNull { it.id == id }
    }

    suspend fun startCourse(id: String) = dao.startCourse(StartedCourseEntity(id, clock()))

    suspend fun leaveCourse(id: String) = dao.leaveCourse(id)

    /** Keeps [game] (its tree from the standard position) as a repertoire for [side]. Returns its id. */
    suspend fun importRepertoire(name: String, side: Side, game: Game): String {
        val id = dao.insertRepertoire(
            UserRepertoireEntity(name = name, side = if (side == Side.WHITE) "White" else "Black", pgn = Pgn.write(game), createdAt = clock()),
        )
        return "${Repertoire.USER_PREFIX}$id"
    }

    suspend fun deleteRepertoire(id: String) {
        id.removePrefix(Repertoire.USER_PREFIX).toLongOrNull()?.let { dao.deleteRepertoire(it) }
    }

    /**
     * Records a run through a line: [newCards] were seen for the first time; [results] tells
     * for each card asked whether it was found at the first attempt without help. Returns the
     * new states of those cards.
     */
    suspend fun record(results: Map<CardKey, Boolean>, newCards: Set<CardKey>): Map<CardKey, CardState> = database.withTransaction {
        val now = clock()
        val existing = dao.allCards().associateBy { CardKey(it.positionHash, it.moveCode) }
        val changed = (newCards + results.keys).map { key ->
            val old = existing[key]
            val correct = results[key] ?: true
            val state = if (old == null) {
                Schedule.learned(now)
            } else {
                Schedule.answered(CardState(old.level, old.dueAt), correct, now)
            }
            OpeningCardEntity(
                positionHash = key.positionHash,
                moveCode = key.moveCode,
                level = state.level,
                dueAt = state.dueAt,
                reviews = (old?.reviews ?: 0) + if (key in results) 1 else 0,
                lapses = (old?.lapses ?: 0) + if (results[key] == false) 1 else 0,
                lastReviewedAt = now,
            )
        }
        dao.saveCards(changed)
        changed.associate { CardKey(it.positionHash, it.moveCode) to CardState(it.level, it.dueAt) }
    }

    private fun toRepertoire(entity: UserRepertoireEntity): Repertoire? {
        val side = Repertoire.sideOf(entity.side) ?: return null
        val game = Pgn.parse(entity.pgn).firstOrNull()?.game ?: return null
        return Repertoire("${Repertoire.USER_PREFIX}${entity.id}", side, game, entity.name)
    }

    companion object {
        /**
         * Joins the games of a PGN file into one tree, as a study's chapters or several lines of
         * a repertoire usually come as separate games. Games that do not start from the usual
         * position are left out. Null if nothing is left.
         */
        fun treeOf(pgn: String): Game? {
            val tree = Game()
            for (parsed in Pgn.parse(pgn)) {
                if (parsed.game.startPosition.hash != Position.START.hash) continue
                copy(parsed.game.root, tree.root)
            }
            return tree.takeIf { it.root.children.isNotEmpty() }
        }

        private fun copy(from: GameNode, to: GameNode) {
            for (child in from.children) copy(child, to.addMove(child.move!!))
        }
    }
}
