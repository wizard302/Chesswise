package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.PieceType
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Square
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** How often [move] was played in a position and how those games ended. */
data class MoveStats(val move: Move, val white: Int, val draws: Int, val black: Int) {
    val games: Int get() = white + draws + black
}

/**
 * Move statistics of real games by position, made by `tools/openings` from the Lichess database.
 *
 * Positions are found by their Zobrist hash, so a position reached by different move orders has
 * one entry. Each move counts the games in which it was played in that very position.
 */
class OpeningStats private constructor(
    /** Position hashes, sorted, with the node of each at the same index in [nodes]. */
    private val hashes: LongArray,
    private val nodes: IntArray,
    private val edgeStart: IntArray,
    private val codes: ShortArray,
    private val counts: IntArray,
    /** Games the statistics were collected from. */
    val totalGames: Long,
) {
    /** Positions that have statistics. */
    val size: Int get() = hashes.size

    private fun nodeOf(hash: Long): Int {
        val found = hashes.binarySearch(hash)
        return if (found >= 0) nodes[found] else -1
    }

    /** Moves played in [position], most played first; empty if the position is not in the data. */
    operator fun get(position: Position): List<MoveStats> {
        val node = nodeOf(position.hash)
        if (node < 0) return emptyList()
        val result = ArrayList<MoveStats>(edgeStart[node + 1] - edgeStart[node])
        for (edge in edgeStart[node] until edgeStart[node + 1]) {
            val move = position.moveForCode(codes[edge].toInt() and 0xffff) ?: continue
            result += MoveStats(move, counts[edge * 3], counts[edge * 3 + 1], counts[edge * 3 + 2])
        }
        return result
    }

    operator fun contains(position: Position): Boolean = nodeOf(position.hash) >= 0

    companion object {
        val EMPTY = OpeningStats(LongArray(0), IntArray(0), IntArray(1), ShortArray(0), IntArray(0), 0)

        /**
         * Reads the format written by [write]. Positions are not stored: they are found again by
         * playing the moves from the starting position, which keeps the file small.
         */
        fun read(input: InputStream): OpeningStats {
            val data = DataInputStream(input.buffered())
            val magic = ByteArray(MAGIC.size)
            data.readFully(magic)
            if (!magic.contentEquals(MAGIC)) throw IOException("Not an opening statistics file")
            val version = data.readUnsignedByte()
            if (version != VERSION) throw IOException("Unsupported opening statistics version $version")
            val totalGames = data.readVarLong()
            val positions = data.readVarLong().toInt()
            val edges = data.readVarLong().toInt()

            // A sorted array rather than a hash map: a few bytes a position instead of ~80.
            val hashes = LongArray(positions)
            val edgeStart = IntArray(positions + 1)
            val codes = ShortArray(edges)
            val counts = IntArray(edges * 3)
            var nextNode = 0
            var nextEdge = 0

            // Iterative depth-first walk, mirroring the writer: a node's edges are listed, each
            // followed by its child's node when that child is expanded there.
            class Frame(val position: Position, var nextEdge: Int, var remaining: Int)
            val stack = ArrayDeque<Frame>()

            fun openNode(position: Position) {
                val node = nextNode++
                if (node >= positions) throw IOException("More positions than announced")
                hashes[node] = position.hash
                val count = data.readVarLong().toInt()
                edgeStart[node] = nextEdge
                // Edges of one node are contiguous: reserve them now, children come later.
                if (nextEdge + count > edges) throw IOException("More moves than announced")
                stack.addLast(Frame(position, nextEdge, count))
                nextEdge += count
            }

            openNode(Position.START)
            while (stack.isNotEmpty()) {
                val frame = stack.last()
                if (frame.remaining == 0) {
                    stack.removeLast()
                    continue
                }
                val edge = frame.nextEdge++
                frame.remaining--
                val code = data.readUnsignedShort()
                codes[edge] = code.toShort()
                counts[edge * 3] = data.readVarLong().toInt()
                counts[edge * 3 + 1] = data.readVarLong().toInt()
                counts[edge * 3 + 2] = data.readVarLong().toInt()
                if (data.readUnsignedByte() == 1) {
                    val move = frame.position.moveForCode(code) ?: throw IOException("Illegal move in the data")
                    openNode(frame.position.play(move))
                }
            }
            if (nextNode != positions || nextEdge != edges) throw IOException("Truncated opening statistics")
            // Nodes were numbered in the order they were opened, and their edge blocks were
            // reserved in that order too, so each block ends where the next one begins.
            edgeStart[positions] = edges
            val nodes = IntArray(positions) { it }
            sortTogether(hashes, nodes, 0, positions - 1)
            for (i in 1 until positions) {
                if (hashes[i] == hashes[i - 1]) throw IOException("A position appears twice")
            }
            return OpeningStats(hashes, nodes, edgeStart, codes, counts, totalGames)
        }

        /**
         * Writes statistics reachable from the starting position. [movesOf] gives the moves kept
         * for a position, most played first; a position whose moves are empty ends the tree.
         * Returns the number of positions written.
         */
        fun write(output: OutputStream, totalGames: Long, movesOf: (Position) -> List<MoveStats>): Int {
            // First pass: decide the shape, so the header can announce the sizes.
            val order = LinkedHashMap<Long, Pair<Position, List<MoveStats>>>()
            fun collect(position: Position, depth: Int) {
                if (position.hash in order || depth >= MAX_DEPTH) return
                val moves = movesOf(position)
                if (moves.isEmpty()) return
                order[position.hash] = position to moves
                for (stat in moves) collect(position.play(stat.move), depth + 1)
            }
            collect(Position.START, 0)

            val out = java.io.DataOutputStream(output.buffered())
            out.write(MAGIC)
            out.writeByte(VERSION)
            out.writeVarLong(totalGames)
            out.writeVarLong(order.size.toLong())
            out.writeVarLong(order.values.sumOf { it.second.size }.toLong())
            val written = HashSet<Long>()
            fun emit(position: Position, depth: Int) {
                written += position.hash
                val moves = order.getValue(position.hash).second
                out.writeVarLong(moves.size.toLong())
                for (stat in moves) {
                    out.writeShort(stat.move.code())
                    out.writeVarLong(stat.white.toLong())
                    out.writeVarLong(stat.draws.toLong())
                    out.writeVarLong(stat.black.toLong())
                    val child = position.play(stat.move)
                    val expand = child.hash in order && child.hash !in written && depth + 1 < MAX_DEPTH
                    out.writeByte(if (expand) 1 else 0)
                    if (expand) emit(child, depth + 1)
                }
            }
            emit(Position.START, 0)
            out.flush()
            check(written.size == order.size) { "Some positions could not be placed in the tree" }
            return order.size
        }

        /** Sorts [keys] between [from] and [to] inclusive, moving [values] along; no boxing. */
        private fun sortTogether(keys: LongArray, values: IntArray, from: Int, to: Int) {
            var low = from
            var high = to
            while (low < high) {
                val pivot = keys[(low + high) ushr 1]
                var i = low
                var j = high
                while (i <= j) {
                    while (keys[i] < pivot) i++
                    while (keys[j] > pivot) j--
                    if (i <= j) {
                        val key = keys[i]; keys[i] = keys[j]; keys[j] = key
                        val value = values[i]; values[i] = values[j]; values[j] = value
                        i++
                        j--
                    }
                }
                // Recurse into the smaller part, loop on the larger: the stack stays shallow.
                if (j - low < high - i) {
                    sortTogether(keys, values, low, j)
                    low = i
                } else {
                    sortTogether(keys, values, i, high)
                    high = j
                }
            }
        }

        private val MAGIC = "CWOS".toByteArray(Charsets.US_ASCII)
        private const val VERSION = 1

        /** Deepest node, in plies from the start; far beyond any opening statistics. */
        private const val MAX_DEPTH = 256
    }
}

/** 16 bits that identify a move in any position: from, to (the king's square for castling), promotion. */
fun Move.code(): Int {
    val promotion = when (promotion) {
        null -> 0
        PieceType.KNIGHT -> 1
        PieceType.BISHOP -> 2
        PieceType.ROOK -> 3
        else -> 4
    }
    return from.index or (to.index shl 6) or (promotion shl 12)
}

/** The legal move with this [code], or null. */
fun Position.moveForCode(code: Int): Move? {
    val promotion = when ((code ushr 12) and 7) {
        0 -> null
        1 -> PieceType.KNIGHT
        2 -> PieceType.BISHOP
        3 -> PieceType.ROOK
        4 -> PieceType.QUEEN
        else -> return null
    }
    val from = Square(code and 63)
    val to = Square((code ushr 6) and 63)
    return legalMoves.firstOrNull { it.from == from && it.to == to && it.promotion == promotion }
}

private fun DataInputStream.readVarLong(): Long {
    var result = 0L
    var shift = 0
    while (true) {
        val byte = read()
        if (byte < 0) throw EOFException()
        result = result or ((byte and 0x7f).toLong() shl shift)
        if (byte and 0x80 == 0) return result
        shift += 7
        if (shift > 63) throw IOException("Malformed number")
    }
}

private fun java.io.DataOutputStream.writeVarLong(value: Long) {
    var rest = value
    while (rest and 0x7fL.inv() != 0L) {
        writeByte(((rest and 0x7f) or 0x80).toInt())
        rest = rest ushr 7
    }
    writeByte(rest.toInt())
}
