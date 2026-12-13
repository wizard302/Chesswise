package io.github.wizard302.chesswise.tools.openings

import io.github.wizard302.chesswise.core.openings.MoveStats
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.core.openings.code
import java.io.File
import kotlin.system.exitProcess

private const val USAGE = """Usage:
  opening-builder count <edges-out> [--min-elo 1800] [--max-plies 30] [--limit N]
      Reads Lichess PGN from standard input and saves move counts.
  opening-builder stats <edges-in> <asset-out> [--min-games 5]
      Writes the move statistics asset from saved counts.
  opening-builder courses <stats-asset> <spec> <courses-out> --engine <uci-binary> [--cache <file>]
      Builds the course trees from the statistics, checking our moves with the engine.
See tools/openings/README.md."""

fun main(args: Array<String>) {
    val options = Options(args.toList())
    when (options.positional.firstOrNull()) {
        "count" -> count(options)
        "stats" -> stats(options)
        "courses" -> buildCourses(options)
        else -> fail()
    }
}

private fun count(options: Options) {
    val out = File(options.positional.getOrNull(1) ?: fail())
    val filter = GameFilter(
        minAverageElo = options.int("min-elo") ?: 1800,
        maxPlies = options.int("max-plies") ?: 30,
    )
    val counter = EdgeCounter()
    val reader = System.`in`.bufferedReader(Charsets.UTF_8)
    val summary = countGames(reader, filter, counter, options.long("limit") ?: Long.MAX_VALUE)
    System.err.println(
        "Read %,d games, counted %,d (%,d moves); counts may be low by up to %d".format(
            summary.gamesRead, summary.gamesCounted, summary.movesCounted, counter.maxUndercount,
        ),
    )
    counter.save(out, minGames = 3, games = summary.gamesCounted)
}

private fun stats(options: Options) {
    val input = File(options.positional.getOrNull(1) ?: fail())
    val out = File(options.positional.getOrNull(2) ?: fail())
    val minGames = options.int("min-games") ?: 5
    val (games, edges) = EdgeCounter.load(input)
    val positions = out.outputStream().use { stream ->
        OpeningStats.write(stream, games) { position ->
            position.legalMoves.mapNotNull { move ->
                val counts = edges[EdgeCounter.edgeKey(position.hash, move.code())] ?: return@mapNotNull null
                MoveStats(move, counts[0], counts[1], counts[2]).takeIf { it.games >= minGames }
            }.sortedByDescending { it.games }
        }
    }
    // Read it back, so a file that does not load never leaves the tool.
    val check = out.inputStream().use(OpeningStats::read)
    check(check.size == positions)
    System.err.println("%,d positions from %,d games written to %s (%,d bytes)".format(positions, games, out, out.length()))
}

internal class Options(args: List<String>) {
    val positional = mutableListOf<String>()
    private val named = HashMap<String, String>()

    init {
        var i = 0
        while (i < args.size) {
            val arg = args[i]
            if (arg.startsWith("--")) {
                named[arg.removePrefix("--")] = args.getOrNull(i + 1) ?: fail()
                i += 2
            } else {
                positional += arg
                i++
            }
        }
    }

    fun string(name: String): String? = named[name]

    fun int(name: String): Int? = named[name]?.toInt()

    fun long(name: String): Long? = named[name]?.toLong()
}

internal fun fail(): Nothing {
    System.err.println(USAGE)
    exitProcess(2)
}
