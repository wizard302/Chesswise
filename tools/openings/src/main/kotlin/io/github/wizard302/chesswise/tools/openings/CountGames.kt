package io.github.wizard302.chesswise.tools.openings

import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.parseSan
import io.github.wizard302.chesswise.core.openings.code
import java.io.BufferedReader

/** Which games of a Lichess dump count. */
data class GameFilter(
    /** Lowest average rating of the two players. */
    val minAverageElo: Int = 1800,
    /** Lowest estimated game length, base + 40 × increment in seconds; 180 leaves out bullet. */
    val minEstimatedSeconds: Int = 180,
    /** Plies of each game that are counted. */
    val maxPlies: Int = 30,
)

/** Totals of a [countGames] run. */
data class CountSummary(val gamesRead: Long, val gamesCounted: Long, val movesCounted: Long)

/**
 * Reads games in the PGN of the Lichess database dumps from [input] and adds the first moves of
 * those that pass [filter] to [counter]. Stops after [limitGames] counted games.
 */
fun countGames(input: BufferedReader, filter: GameFilter, counter: EdgeCounter, limitGames: Long = Long.MAX_VALUE): CountSummary {
    var gamesRead = 0L
    var gamesCounted = 0L
    var movesCounted = 0L
    var whiteElo = 0
    var blackElo = 0
    var result = -1
    var seconds = -1
    var standard = true
    val started = System.nanoTime()

    while (gamesCounted < limitGames) {
        val line = input.readLine() ?: break
        if (line.isEmpty()) continue
        if (line[0] == '[') {
            when {
                line.startsWith("[Event ") -> {
                    gamesRead++
                    whiteElo = 0
                    blackElo = 0
                    result = -1
                    seconds = -1
                    standard = true
                }
                line.startsWith("[WhiteElo ") -> whiteElo = tagValue(line).toIntOrNull() ?: 0
                line.startsWith("[BlackElo ") -> blackElo = tagValue(line).toIntOrNull() ?: 0
                line.startsWith("[Result ") -> result = when (tagValue(line)) {
                    "1-0" -> 0
                    "1/2-1/2" -> 1
                    "0-1" -> 2
                    else -> -1
                }
                line.startsWith("[TimeControl ") -> seconds = estimatedSeconds(tagValue(line))
                line.startsWith("[FEN ") || line.startsWith("[SetUp ") -> standard = false
                line.startsWith("[Variant ") -> if (tagValue(line) != "Standard") standard = false
            }
            continue
        }
        // The move text of a game, on one line in the dumps.
        if (!standard || result < 0 || whiteElo == 0 || blackElo == 0) continue
        if ((whiteElo + blackElo) / 2 < filter.minAverageElo || seconds < filter.minEstimatedSeconds) continue
        val moves = countMoves(line, filter.maxPlies, result, counter)
        if (moves > 0) {
            gamesCounted++
            movesCounted += moves
            if (gamesCounted % 250_000 == 0L) {
                val elapsed = (System.nanoTime() - started) / 1e9
                System.err.println(
                    "%,d games counted of %,d read, %,d edges, %.0f games/s".format(
                        gamesCounted, gamesRead, counter.size, gamesCounted / elapsed,
                    ),
                )
            }
        }
        result = -1
    }
    return CountSummary(gamesRead, gamesCounted, movesCounted)
}

private fun countMoves(text: String, maxPlies: Int, result: Int, counter: EdgeCounter): Int {
    var position = Position.START
    var plies = 0
    var i = 0
    val n = text.length
    while (i < n && plies < maxPlies) {
        val c = text[i]
        when {
            c == ' ' -> i++
            c == '{' -> {
                val end = text.indexOf('}', i)
                i = if (end < 0) n else end + 1
            }
            else -> {
                var end = text.indexOf(' ', i)
                if (end < 0) end = n
                val token = text.substring(i, end)
                i = end
                if (token.last() == '.') continue // move number: "12." or "12..."
                if (token == "1-0" || token == "0-1" || token == "1/2-1/2" || token == "*") break
                val move = position.parseSan(token) ?: break
                counter.add(EdgeCounter.edgeKey(position.hash, move.code()), result)
                position = position.play(move)
                plies++
            }
        }
    }
    return plies
}

private fun tagValue(line: String): String {
    val start = line.indexOf('"')
    val end = line.lastIndexOf('"')
    return if (start in 0 until end) line.substring(start + 1, end) else ""
}

/** Lichess's estimate of a game's length: base + 40 × increment. Correspondence counts as long. */
private fun estimatedSeconds(timeControl: String): Int {
    if (timeControl == "-") return Int.MAX_VALUE
    val parts = timeControl.split('+')
    val base = parts.getOrNull(0)?.toIntOrNull() ?: return -1
    val increment = parts.getOrNull(1)?.toIntOrNull() ?: 0
    return base + 40 * increment
}
