package io.github.wizard302.chesswise.core.puzzles

import io.github.wizard302.chesswise.core.chess.Pgn
import java.io.BufferedReader
import java.io.Reader

/** Puzzles read from a file, and how many entries could not be read. */
data class ImportedPuzzles(val puzzles: List<Puzzle>, val skipped: Int, val truncated: Boolean = false)

/**
 * Reads one's own puzzle sets: a PGN file, where the side to move at the start solves and the
 * main line is the solution, or a CSV file in the form of the Lichess puzzle database, where the
 * first move is the opponent's. The format is told from the content.
 */
object PuzzleImport {
    /** More than this many puzzles in one file are left out. */
    const val MAX_PUZZLES = 20_000

    fun read(reader: Reader): ImportedPuzzles {
        val buffered = if (reader is BufferedReader) reader else BufferedReader(reader)
        buffered.mark(PEEK)
        val head = CharArray(PEEK)
        val length = buffered.read(head).coerceAtLeast(0)
        buffered.reset()
        val start = String(head, 0, length).trimStart('﻿', ' ', '\t', '\r', '\n')
        return if (start.startsWith("[") || start.startsWith("1.")) readPgn(buffered) else readCsv(buffered)
    }

    fun readPgn(reader: Reader): ImportedPuzzles {
        val puzzles = ArrayList<Puzzle>()
        var skipped = 0
        for (parsed in Pgn.games(reader)) {
            if (puzzles.size >= MAX_PUZZLES) return ImportedPuzzles(puzzles, skipped, truncated = true)
            val game = parsed.game
            var moves = game.mainLine().map { it.move!! }
            if (moves.size % 2 == 0) moves = moves.dropLast(1)
            if (parsed.error != null || moves.isEmpty() || game.chess960) {
                skipped++
                continue
            }
            puzzles += Puzzle(id = puzzles.size.toString(), start = game.startPosition, setupMove = null, solution = moves)
        }
        return ImportedPuzzles(puzzles, skipped)
    }

    fun readCsv(reader: Reader): ImportedPuzzles {
        val puzzles = ArrayList<Puzzle>()
        var skipped = 0
        var columns = LICHESS_COLUMNS
        var first = true
        reader.buffered().lineSequence().forEach { raw ->
            val line = raw.trim().trimStart('﻿')
            if (line.isEmpty()) return@forEach
            val fields = line.split(',').map { it.trim().removeSurrounding("\"") }
            if (first) {
                first = false
                // A header names the columns; without one they are in the database's order.
                if (fields.any { it.equals("FEN", ignoreCase = true) }) {
                    columns = fields.map { it.lowercase() }
                    return@forEach
                }
            }
            if (puzzles.size >= MAX_PUZZLES) return ImportedPuzzles(puzzles, skipped, truncated = true)
            fun field(name: String) = columns.indexOf(name).takeIf { it >= 0 }?.let(fields::getOrNull)
            val fen = field("fen")
            val moves = field("moves")
            val puzzle = if (fen != null && moves != null) {
                Puzzle.fromLichess(
                    id = field("puzzleid") ?: puzzles.size.toString(),
                    fen = fen,
                    moves = moves,
                    rating = field("rating")?.toIntOrNull(),
                    themes = field("themes").orEmpty().split(' ').filter { it.isNotEmpty() },
                )
            } else {
                null
            }
            if (puzzle == null) skipped++ else puzzles += puzzle
        }
        return ImportedPuzzles(puzzles, skipped)
    }

    private const val PEEK = 4096
    private val LICHESS_COLUMNS = listOf("puzzleid", "fen", "moves", "rating", "ratingdeviation", "popularity", "nbplays", "themes")
}
