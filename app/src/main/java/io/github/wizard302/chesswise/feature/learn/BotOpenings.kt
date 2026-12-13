package io.github.wizard302.chesswise.feature.learn

import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.NamedLine
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.parseSan
import io.github.wizard302.chesswise.core.openings.BotBook
import io.github.wizard302.chesswise.core.openings.LineBook
import io.github.wizard302.chesswise.core.openings.OpeningBook
import io.github.wizard302.chesswise.core.openings.OpeningPlan
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.RepertoireBook
import io.github.wizard302.chesswise.core.openings.StatsBook
import io.github.wizard302.chesswise.core.openings.TreeBook
import io.github.wizard302.chesswise.feature.play.BotEngine
import io.github.wizard302.chesswise.feature.play.BotSetup

/**
 * The opening a computer opponent keeps to, as stored in [BotSetup.opening]: a repertoire's id
 * ("c:…" for a course, "u:…" for one's own), or [LINE_PREFIX] and the moves of a named opening.
 */
object BotOpenings {
    const val LINE_PREFIX = "l:"

    fun line(pgn: String): String = LINE_PREFIX + pgn

    /** The moves of a named opening's key; null if the key is not one or does not play. */
    fun lineMoves(key: String): List<Move>? {
        if (!key.startsWith(LINE_PREFIX)) return null
        return movesOf(key.removePrefix(LINE_PREFIX))
    }

    /** The moves of a line in SAN with move numbers, as in the opening data set. */
    private fun movesOf(pgn: String): List<Move>? {
        var position = Position.START
        val moves = ArrayList<Move>()
        for (word in pgn.split(' ')) {
            if (word.isEmpty() || word.last() == '.') continue
            val move = position.parseSan(word) ?: return null
            moves += move
            position = position.play(move)
        }
        return moves
    }

    /**
     * The family of a named opening: the part of its name after the last colon and before the
     * first comma, so "London System" for "Queen's Pawn Game: London System, with e6".
     */
    fun familyOf(name: String): String = name.substringAfterLast(':').substringBefore(',').trim()

    /** The opening a named line belongs to: "Ruy Lopez" for "Ruy Lopez: Closed". */
    fun openingOf(name: String): String = name.substringBefore(':').substringBefore(',').trim()

    /**
     * Whether a family's name says which opening it is, as "London System" or "Najdorf
     * Variation" do; "Closed" or "Exchange Variation" are found in many openings.
     */
    fun isDistinctive(family: String): Boolean = family.split(' ', '-').any { word ->
        word.length > 1 && word.none { it.isDigit() } && word.lowercase() !in GENERIC_WORDS
    }

    /**
     * The named lines of the same family as the line [pgn] that start with the same move: the
     * London System's lines after 1. d4 d5, 1... Nf6 or 1... g6, all the Najdorf's lines. A family
     * with a generic name keeps to its own opening: the Ruy Lopez's closed lines, not the
     * Sicilian's.
     */
    fun familyLines(pgn: String, openings: Openings): List<List<Move>> {
        val chosen = movesOf(pgn) ?: return emptyList()
        val name = openings.lines.firstOrNull { it.pgn == pgn }?.opening?.name ?: return emptyList()
        val family = familyOf(name)
        if (family.isEmpty()) return emptyList()
        val anyOpening = isDistinctive(family)
        val opening = openingOf(name)
        return openings.lines.asSequence()
            .filter { line: NamedLine ->
                family.lowercase() in line.opening.name.lowercase() && (anyOpening || openingOf(line.opening.name) == opening)
            }
            .mapNotNull { movesOf(it.pgn) }
            .filter { it.firstOrNull() == chosen.firstOrNull() }
            .toList()
    }

    /**
     * The book for [bot]: the chosen opening first (for a named one, its whole family), then the
     * setup it aims for, then, except for Maia, which has its own way of varying its first moves,
     * moves from real games for as long as suits its strength. [repertoire] is the course or
     * repertoire the key names, if it names one.
     */
    fun bookFor(bot: BotSetup, stats: OpeningStats, repertoire: Repertoire?, openings: Openings = Openings.EMPTY): BotBook {
        val key = bot.opening
        var book: OpeningBook = OpeningBook.NONE
        var plan = OpeningPlan.NONE
        when {
            key == null -> Unit
            key.startsWith(LINE_PREFIX) -> lineMoves(key)?.let { chosen ->
                val pgn = key.removePrefix(LINE_PREFIX)
                val family = familyLines(pgn, openings)
                book = LineBook(chosen) then TreeBook(family, stats)
                // The chosen line's setup first, then what the longer lines of the family add.
                val extensions = family.filter { it.size > chosen.size && it.subList(0, chosen.size) == chosen }
                plan = OpeningPlan.of(listOf(chosen) + extensions.sortedBy { it.size })
            }
            repertoire != null -> {
                book = RepertoireBook(repertoire, stats)
                plan = OpeningPlan.of(repertoire.lines.take(1).map { line -> line.nodes.map { it.move!! } })
            }
        }
        val variety = if (bot.engine == BotEngine.MAIA) OpeningBook.NONE else StatsBook(stats, StatsBook.pliesFor(bot.elo))
        return BotBook(book, plan, variety)
    }

    /** Words that many openings' names share. */
    private val GENERIC_WORDS = setOf(
        "variation", "defense", "defence", "attack", "system", "opening", "game", "gambit", "countergambit",
        "closed", "open", "main", "line", "exchange", "advance", "classical", "modern", "normal", "accepted",
        "declined", "refused", "old", "new", "fianchetto", "symmetrical", "accelerated", "deferred", "delayed",
        "quiet", "reversed", "anti", "two", "three", "four", "knights", "knight", "pawn", "pawns", "bishop",
        "bishops", "queen's", "king's", "queen", "king", "center", "centre", "orthodox", "with", "and", "the",
        "of", "in", "for", "formation", "setup", "complex", "lines",
    )
}
