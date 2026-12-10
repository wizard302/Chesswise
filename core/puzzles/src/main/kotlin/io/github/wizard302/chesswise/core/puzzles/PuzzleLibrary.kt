package io.github.wizard302.chesswise.core.puzzles

import java.io.InputStream
import kotlin.random.Random

/**
 * The puzzles that come with the app, made by `tools/puzzles/build.py` from the Lichess database.
 *
 * The file is kept in memory as it is, about 10 MB for 100 000 puzzles, with the rating, length
 * and themes of each puzzle beside it; a [Puzzle] is read from its line when it is wanted.
 * Puzzles are sorted by rating, so a rating window is a range of indices.
 */
class PuzzleLibrary private constructor(
    /** All the theme names, indexed as in the file. */
    val themes: List<String>,
    private val data: ByteArray,
    private val lineStarts: IntArray,
    private val ratings: IntArray,
    private val solverMoves: ByteArray,
    private val themeBits: LongArray,
) {
    private val words = (themes.size + 63) / 64

    val size: Int get() = ratings.size

    fun rating(index: Int): Int = ratings[index]

    fun solverMoves(index: Int): Int = solverMoves[index].toInt()

    /** The puzzle's Lichess id, read straight from its line. */
    fun id(index: Int): String {
        val start = lineStarts[index]
        var end = start
        while (data[end] != TAB) end++
        return String(data, start, end - start, Charsets.US_ASCII)
    }

    fun hasTheme(index: Int, theme: Int): Boolean =
        themeBits[index * words + theme / 64] and (1L shl (theme % 64)) != 0L

    fun themeIndex(name: String): Int? = themes.indexOf(name).takeIf { it >= 0 }

    /** Puzzles with each theme, indexed as [themes]. */
    val themeCounts: IntArray by lazy {
        IntArray(themes.size) { theme -> (0 until size).count { hasTheme(it, theme) } }
    }

    fun puzzle(index: Int): Puzzle {
        val start = lineStarts[index]
        var end = start
        while (end < data.size && data[end] != NEWLINE) end++
        val fields = String(data, start, end - start, Charsets.US_ASCII).split('\t')
        val themeNames = fields.getOrNull(4).orEmpty().split(' ').mapNotNull { it.toIntOrNull()?.let(themes::getOrNull) }
        return checkNotNull(Puzzle.fromLichess(fields[0], fields[1], fields[2], fields[3].toInt(), themeNames)) {
            "Puzzle ${fields[0]} does not read"
        }
    }

    /** The index of the puzzle with this Lichess [id], or null. Looks through them all. */
    fun indexOf(id: String): Int? {
        val bytes = id.toByteArray(Charsets.US_ASCII)
        outer@ for (index in 0 until size) {
            val start = lineStarts[index]
            if (start + bytes.size >= data.size || data[start + bytes.size] != TAB) continue
            for (i in bytes.indices) if (data[start + i] != bytes[i]) continue@outer
            return index
        }
        return null
    }

    /**
     * A random puzzle rated near [rating]: the narrowest window around it that has one that
     * passes the filters. [accept] is asked last, for puzzles that pass the rest.
     */
    fun pick(
        rating: Int,
        random: Random,
        theme: Int? = null,
        maxSolverMoves: Int = Int.MAX_VALUE,
        accept: (Int) -> Boolean = { true },
    ): Int? {
        for (window in WINDOWS) {
            val from = firstAtLeast(rating - window)
            val to = firstAtLeast(rating + window + 1)
            val found = IntArray(to - from)
            var count = 0
            for (index in from until to) {
                if (theme != null && !hasTheme(index, theme)) continue
                if (solverMoves[index] > maxSolverMoves) continue
                if (!accept(index)) continue
                found[count++] = index
            }
            if (count > 0) return found[random.nextInt(count)]
        }
        return null
    }

    /** The first index rated at least [rating], or [size]. */
    private fun firstAtLeast(rating: Int): Int {
        var low = 0
        var high = size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (ratings[mid] < rating) low = mid + 1 else high = mid
        }
        return low
    }

    companion object {
        private const val TAB = '\t'.code.toByte()
        private const val NEWLINE = '\n'.code.toByte()
        private const val SPACE = ' '.code.toByte()
        private val WINDOWS = intArrayOf(75, 150, 300, 600, 1200, 5000)

        val EMPTY = PuzzleLibrary(emptyList(), ByteArray(0), IntArray(0), IntArray(0), ByteArray(0), LongArray(0))

        /** Reads the asset; throws [IllegalArgumentException] if it is not in the expected form. */
        fun read(input: InputStream): PuzzleLibrary {
            val data = input.readBytes()
            val headerEnd = data.indexOf(NEWLINE).also { require(it > 0) { "No header" } }
            val header = String(data, 0, headerEnd, Charsets.US_ASCII).split('\t')
            require(header.size == 2 && header[0] == "#themes") { "Unexpected header" }
            val themes = header[1].split(' ').filter { it.isNotEmpty() }
            val words = (themes.size + 63) / 64

            var lines = 0
            for (i in headerEnd + 1 until data.size) if (data[i] == NEWLINE) lines++
            val lineStarts = IntArray(lines)
            val ratings = IntArray(lines)
            val solverMoves = ByteArray(lines)
            val themeBits = LongArray(lines * words)

            var pos = headerEnd + 1
            for (index in 0 until lines) {
                lineStarts[index] = pos
                pos = skipField(data, pos) // id
                pos = skipField(data, pos) // FEN
                var plies = 1
                while (data[pos] != TAB) {
                    if (data[pos] == SPACE) plies++
                    pos++
                }
                pos++
                solverMoves[index] = (plies / 2).toByte()
                var rating = 0
                while (data[pos] != TAB && data[pos] != NEWLINE) rating = rating * 10 + (data[pos++] - '0'.code.toByte())
                if (data[pos] == TAB) pos++ // else no themes
                ratings[index] = rating
                require(index == 0 || ratings[index - 1] <= rating) { "Puzzles are not sorted by rating" }
                fun mark(theme: Int) {
                    if (theme < 0) return
                    require(theme < themes.size) { "Unknown theme $theme" }
                    val word = index * words + theme / 64
                    themeBits[word] = themeBits[word] or (1L shl (theme % 64))
                }
                var theme = -1
                while (data[pos] != NEWLINE) {
                    val c = data[pos++]
                    if (c == SPACE) {
                        mark(theme)
                        theme = -1
                    } else {
                        theme = (if (theme < 0) 0 else theme * 10) + (c - '0'.code.toByte())
                    }
                }
                mark(theme)
                pos++
            }
            return PuzzleLibrary(themes, data, lineStarts, ratings, solverMoves, themeBits)
        }

        private fun skipField(data: ByteArray, from: Int): Int {
            var pos = from
            while (data[pos] != TAB) pos++
            return pos + 1
        }

        private fun ByteArray.indexOf(byte: Byte): Int {
            for (i in indices) if (this[i] == byte) return i
            return -1
        }
    }
}
