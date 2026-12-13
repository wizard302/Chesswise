package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side

/** Limits on how a course tree grows. */
data class CourseShape(
    /** The tree stops after this many plies from the start. */
    val maxPly: Int = 22,
    /** An opponent's reply is covered if it is played in at least this share of games... */
    val minReplyShare: Double = 0.10,
    /** ...and the line up to it still has this chance of happening, multiplying the replies' shares. */
    val minLineShare: Double = 0.01,
    /** At most this many replies to one move. */
    val maxReplies: Int = 4,
    /** Moves with fewer games than this are not trusted, ours or the opponent's. */
    val minGames: Int = 30,
    /** Our move may be this many centipawns worse than the engine's best for its popularity. */
    val maxLossCentipawns: Int = 30,
)

/**
 * The engine's opinion, for the side to move in a position: its best score, and the score
 * after a given move. Both in centipawns, mates mapped far outside the usual range.
 */
interface MoveJudge {
    fun bestScore(position: Position): Int

    fun scoreAfter(position: Position, move: Move): Int
}

/**
 * Grows a course for [side] from real games: [prefix] (the moves that define the opening, in
 * SAN) is followed, then [side] plays the most popular move the [judge] does not think much
 * worse than its best, and the opponent's popular replies branch the tree, as [shape] allows.
 * Lines end on one of [side]'s moves.
 */
fun buildCourse(stats: OpeningStats, side: Side, prefix: List<Move>, judge: MoveJudge, shape: CourseShape = CourseShape()): Game {
    val game = Game()
    var node = game.root
    for (move in prefix) node = node.addMove(move)
    grow(node, 1.0, stats, side, judge, shape)
    trimOpponentLeaves(game.root, side)
    return game
}

private fun grow(node: GameNode, lineShare: Double, stats: OpeningStats, side: Side, judge: MoveJudge, shape: CourseShape) {
    if (node.ply >= shape.maxPly) return
    val position = node.position
    val moves = stats[position].filter { it.games >= shape.minGames }
    if (moves.isEmpty()) return
    if (position.sideToMove == side) {
        val best = judge.bestScore(position)
        // Most played first; the first that holds up is ours.
        val chosen = moves.firstOrNull { judge.scoreAfter(position, it.move) >= best - shape.maxLossCentipawns } ?: return
        grow(node.addMove(chosen.move), lineShare, stats, side, judge, shape)
    } else {
        val total = stats[position].sumOf { it.games }.toDouble()
        val replies = moves
            .filter { it.games / total >= shape.minReplyShare && lineShare * it.games / total >= shape.minLineShare }
            .take(shape.maxReplies)
        for (reply in replies) grow(node.addMove(reply.move), lineShare * reply.games / total, stats, side, judge, shape)
    }
}

/** Cuts lines back so that each ends on [side]'s move: an opponent's move with no answer teaches nothing. */
private fun trimOpponentLeaves(node: GameNode, side: Side) {
    for (child in node.children.toList()) trimOpponentLeaves(child, side)
    if (node.isRoot || node.children.isNotEmpty()) return
    // A leaf made by the opponent: [node.parent] was the opponent to move.
    if (node.parent!!.position.sideToMove != side) node.remove()
}
