package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Side

/**
 * What to remember: in the position with [positionHash], play the move with [moveCode]
 * ([Move.code]). The same position and move in several courses is one card.
 */
data class CardKey(val positionHash: Long, val moveCode: Int)

/** One way through a repertoire, from the first move to a leaf. */
class Line(val nodes: List<GameNode>) {
    val last: GameNode get() = nodes.last()
}

/**
 * Moves to learn for one [side]: a tree whose [side] moves are the answers and whose other
 * moves are the opponent's tries. Built from a course of the app or a PGN the user imported.
 */
class Repertoire(
    /** "c:<course id>" for the app's courses, "u:<number>" for the user's own. */
    val id: String,
    val side: Side,
    val game: Game,
    /** The learner's name for a repertoire of their own; the app's courses are named by their id. */
    val name: String? = null,
) {
    /** All ways through the tree in book order: main moves first. */
    val lines: List<Line> by lazy {
        val result = ArrayList<Line>()
        fun walk(node: GameNode, path: ArrayList<GameNode>) {
            if (node.children.isEmpty()) {
                if (path.isNotEmpty()) result += Line(ArrayList(path))
                return
            }
            for (child in node.children) {
                path += child
                walk(child, path)
                path.removeAt(path.size - 1)
            }
        }
        walk(game.root, ArrayList())
        result
    }

    /** The card a node stands for: its move, if it is one of [side]'s; null otherwise. */
    fun cardOf(node: GameNode): CardKey? {
        val parent = node.parent ?: return null
        val move = node.move ?: return null
        if (parent.position.sideToMove != side) return null
        return CardKey(parent.position.hash, move.code())
    }

    /** Every card of the repertoire, once each. */
    val cards: Set<CardKey> by lazy {
        val result = LinkedHashSet<CardKey>()
        fun walk(node: GameNode) {
            cardOf(node)?.let(result::add)
            node.children.forEach(::walk)
        }
        walk(game.root)
        result
    }

    /** [side]'s moves in each position of the tree, by position hash; transpositions share an entry. */
    val answers: Map<Long, List<Move>> by lazy { movesByPosition { it == side } }

    /** The opponent's moves the tree covers, by position hash. */
    val tries: Map<Long, List<Move>> by lazy { movesByPosition { it != side } }

    private fun movesByPosition(include: (Side) -> Boolean): Map<Long, List<Move>> {
        val result = HashMap<Long, MutableList<Move>>()
        fun walk(node: GameNode) {
            if (include(node.position.sideToMove)) {
                for (child in node.children) {
                    val list = result.getOrPut(node.position.hash) { ArrayList(1) }
                    val move = child.move!!
                    if (move !in list) list.add(move)
                }
            }
            node.children.forEach(::walk)
        }
        walk(game.root)
        return result
    }

    /** Number of positions where [side] has to know a move. */
    val size: Int get() = cards.size

    /** Where the tree starts to branch: the position that shows what the opening is. */
    val tabiya: GameNode
        get() {
            var node = game.root
            while (node.children.size == 1) node = node.children[0]
            return node
        }

    companion object {
        /**
         * Reads the courses asset written by `tools/openings`: PGN games tagged with
         * [COURSE_TAG] (the course id) and [SIDE_TAG] ("White" or "Black").
         */
        fun readCourses(pgn: String): List<Repertoire> = Pgn.parse(pgn).mapNotNull { parsed ->
            val id = parsed.game.tags[COURSE_TAG] ?: return@mapNotNull null
            val side = sideOf(parsed.game.tags[SIDE_TAG]) ?: return@mapNotNull null
            if (parsed.error != null) return@mapNotNull null
            Repertoire("$COURSE_PREFIX$id", side, parsed.game)
        }

        fun sideOf(tag: String?): Side? = when (tag?.lowercase()) {
            "white" -> Side.WHITE
            "black" -> Side.BLACK
            else -> null
        }

        const val COURSE_TAG = "Course"
        const val SIDE_TAG = "Side"
        const val COURSE_PREFIX = "c:"
        const val USER_PREFIX = "u:"
    }
}

