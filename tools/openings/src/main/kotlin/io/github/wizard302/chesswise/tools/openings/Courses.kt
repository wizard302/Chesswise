package io.github.wizard302.chesswise.tools.openings

import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.parseSan
import io.github.wizard302.chesswise.core.engine.EnginePosition
import io.github.wizard302.chesswise.core.engine.ProcessTransport
import io.github.wizard302.chesswise.core.engine.Score
import io.github.wizard302.chesswise.core.engine.SearchLimits
import io.github.wizard302.chesswise.core.engine.SearchUpdate
import io.github.wizard302.chesswise.core.engine.UciEngine
import io.github.wizard302.chesswise.core.openings.CourseShape
import io.github.wizard302.chesswise.core.openings.MoveJudge
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.buildCourse
import java.io.File
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/** One course of the spec file: an id, the side it is for, and the lines that define the opening. */
private class CourseSpec(val id: String, val side: String, val prefixes: List<List<String>>)

/**
 * Reads the spec: "id<TAB>White|Black<TAB>moves", where moves are SAN without numbers and
 * several defining lines are separated by " | ". Blank lines and lines from "#" are ignored.
 */
private fun readSpec(file: File): List<CourseSpec> = file.readLines().mapIndexedNotNull { number, raw ->
    val line = raw.substringBefore('#').trim()
    if (line.isEmpty()) return@mapIndexedNotNull null
    val fields = line.split('\t').map(String::trim).filter(String::isNotEmpty)
    require(fields.size == 3) { "${file.name}:${number + 1}: expected id, side and moves" }
    val prefixes = fields[2].split('|').map { prefix -> prefix.trim().split(' ').filter { it.isNotEmpty() && !it.endsWith('.') } }
    CourseSpec(fields[0], fields[1], prefixes)
}

internal fun buildCourses(options: Options) {
    val statsFile = File(options.positional.getOrNull(1) ?: fail())
    val specFile = File(options.positional.getOrNull(2) ?: fail())
    val out = File(options.positional.getOrNull(3) ?: fail())
    val enginePath = options.string("engine") ?: fail()
    val cache = EvalCache(File(options.string("cache") ?: "${out.path}.evals"))
    val depth = options.int("depth") ?: 18
    val shape = CourseShape(
        minGames = options.int("min-games") ?: CourseShape().minGames,
        maxPly = options.int("max-ply") ?: CourseShape().maxPly,
        minLineShare = options.string("min-line-share")?.toDouble() ?: CourseShape().minLineShare,
    )

    val stats = statsFile.inputStream().use(OpeningStats::read)
    val specs = readSpec(specFile)
    val engine = UciEngine(ProcessTransport(listOf(enginePath)))
    runBlocking {
        engine.start()
        engine.setOption("Threads", (options.int("threads") ?: Runtime.getRuntime().availableProcessors()).toString())
        engine.setOption("Hash", "512")
    }
    val judge = EngineJudge(engine, depth, cache)
    val games = ArrayList<Game>()
    try {
        for (spec in specs) {
            val side = Repertoire.sideOf(spec.side) ?: error("${spec.id}: side must be White or Black")
            val prefixes = spec.prefixes.map { sans ->
                var position = Position.START
                sans.map { san ->
                    val move = position.parseSan(san) ?: error("${spec.id}: illegal move $san")
                    position = position.play(move)
                    move
                }
            }
            val game = mergeCourses(prefixes.map { buildCourse(stats, side, it, judge, shape) })
            game.tags[Repertoire.COURSE_TAG] = spec.id
            game.tags[Repertoire.SIDE_TAG] = spec.side
            val repertoire = Repertoire(spec.id, side, game)
            System.err.println("%-28s %3d cards, %3d lines".format(spec.id, repertoire.size, repertoire.lines.size))
            games += game
            cache.save()
        }
    } finally {
        engine.close()
        cache.save()
    }
    out.writeText(Pgn.write(games) + "\n")
    // Read it back as the app will.
    val check = Repertoire.readCourses(out.readText())
    check(check.size == games.size) { "Only ${check.size} of ${games.size} courses read back" }
    System.err.println("${games.size} courses written to $out")
}

/** Joins course trees grown from different defining lines into one. */
private fun mergeCourses(trees: List<Game>): Game {
    val result = Game()
    fun copy(from: io.github.wizard302.chesswise.core.chess.GameNode, to: io.github.wizard302.chesswise.core.chess.GameNode) {
        for (child in from.children) copy(child, to.addMove(child.move!!))
    }
    for (tree in trees) copy(tree.root, result.root)
    return result
}

/** Scores from the engine at a fixed depth, kept in a file between runs. */
private class EngineJudge(private val engine: UciEngine, private val depth: Int, private val cache: EvalCache) : MoveJudge {
    override fun bestScore(position: Position): Int = score(position)

    override fun scoreAfter(position: Position, move: Move): Int = -score(position.play(move))

    private fun score(position: Position): Int {
        val key = "${position.toFen().split(' ').take(4).joinToString(" ")} d$depth"
        cache[key]?.let { return it }
        if (position.legalMoves.isEmpty()) return if (position.isCheck) -MATE else 0
        val updates = runBlocking { engine.search(EnginePosition(position), SearchLimits(depth = depth)).toList() }
        val line = updates.filterIsInstance<SearchUpdate.Info>().lastOrNull { it.line.multiPv == 1 }?.line
            ?: error("No score for ${position.toFen()}")
        val value = when (val score = line.score) {
            is Score.Centipawns -> score.value
            is Score.Mate -> if (score.moves > 0) MATE - score.moves else -MATE - score.moves
        }
        cache[key] = value
        return value
    }

    companion object {
        const val MATE = 100_000
    }
}

private class EvalCache(private val file: File) {
    private val values = LinkedHashMap<String, Int>()
    private var dirty = false

    init {
        if (file.isFile) {
            for (line in file.readLines()) {
                val tab = line.lastIndexOf('\t')
                if (tab > 0) values[line.substring(0, tab)] = line.substring(tab + 1).toInt()
            }
        }
    }

    operator fun get(key: String): Int? = values[key]

    operator fun set(key: String, value: Int) {
        values[key] = value
        dirty = true
    }

    fun save() {
        if (!dirty) return
        file.writeText(values.entries.joinToString("") { "${it.key}\t${it.value}\n" })
        dirty = false
    }
}
