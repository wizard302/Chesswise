package io.github.wizard302.chesswise.feature.puzzles

import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.puzzles.Puzzle
import io.github.wizard302.chesswise.core.puzzles.PuzzleLibrary
import io.github.wizard302.chesswise.core.ui.theme.ChesswiseTheme
import io.github.wizard302.chesswise.data.ChesswiseDatabase
import io.github.wizard302.chesswise.data.puzzles.MistakePuzzle
import io.github.wizard302.chesswise.data.puzzles.PuzzleRepository
import io.github.wizard302.chesswise.settings.PuzzleDifficulty
import java.io.File
import java.time.Duration
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Solving puzzles in each mode, on the real screen, with the bundled puzzles and a database in memory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class PuzzleTest {
    @get:Rule
    val compose = createComposeRule()

    private val database = ChesswiseDatabase.inMemory(RuntimeEnvironment.getApplication())
    private var now = 1_000_000L
    private val repository = PuzzleRepository(database, clock = { now })

    /** The screen shows whichever view model was opened last. */
    private var shown by mutableStateOf<PuzzleViewModel?>(null)
    private var contentSet = false

    private fun open(mode: PuzzleMode, theme: String? = null, setId: Long = 0): PuzzleViewModel {
        val viewModel = PuzzleViewModel(
            mode = mode,
            theme = theme,
            setId = setId,
            library = { library },
            repository = repository,
            difficulty = { PuzzleDifficulty.NORMAL },
            launchEngine = { error("No engine in these tests") },
            random = Random(7),
            clock = { now },
            timing = PuzzleTiming(10, 10, 10, 10, 10, 20),
        )
        shown = viewModel
        if (!contentSet) {
            contentSet = true
            compose.setContent { ChesswiseTheme { shown?.let { PuzzleScreen(it, "Puzzles", onClose = {}, onAnalyse = {}) } } }
        }
        viewModel.awaitMove()
        return viewModel
    }

    /** Waits for [condition], letting the main thread and its clock run. */
    private fun await(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            condition()
        }
    }

    private fun PuzzleViewModel.awaitMove() = await { state.value.canMove }

    private fun PuzzleViewModel.puzzle(): Puzzle = library.puzzle(library.indexOf(state.value.puzzleId!!)!!)

    private fun PuzzleViewModel.expected(): Move = puzzle().solution[(state.value.moveNumber - 1) * 2]

    /** Plays the solution's moves from where the puzzle stands. */
    private fun PuzzleViewModel.solve() {
        val id = state.value.puzzleId
        while (state.value.puzzleId == id && !state.value.done && state.value.status != PuzzleStatus.RUN_OVER) {
            awaitMove()
            if (state.value.puzzleId != id) return
            val number = state.value.moveNumber
            onMove(expected())
            await {
                val now = state.value
                now.done || now.puzzleId != id || now.status == PuzzleStatus.RUN_OVER || (now.moveNumber > number && now.canMove)
            }
        }
    }

    /** A legal move that is neither the solution's nor a mate. */
    private fun PuzzleViewModel.wrongMove(): Move {
        val position = state.value.position
        return position.legalMoves.first { it != expected() && !position.play(it).isCheckmate }
    }

    @Test
    fun aSolvedPuzzleRaisesTheRatingAndTheNextOneIsNew() {
        val viewModel = open(PuzzleMode.RATED)
        val first = viewModel.puzzle()
        assertTrue("rated near 1500: ${first.rating}", first.rating!! in 1425..1575)
        assertEquals(first.position, viewModel.state.value.position)
        assertEquals(first.setupMove, viewModel.state.value.lastMove)
        assertEquals(first.solver, viewModel.state.value.orientation)
        assertEquals(first.solverMoves, viewModel.state.value.totalMoves)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle.png")

        viewModel.solve()
        await { viewModel.state.value.ratingDelta != null }
        val solved = viewModel.state.value
        assertEquals(PuzzleStatus.SOLVED, solved.status)
        assertFalse(solved.failed)
        assertTrue(solved.ratingDelta!! > 0)
        assertTrue(runBlocking { repository.rating.first() }.rating > 1500)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_solved.png")

        viewModel.next()
        viewModel.awaitMove()
        assertNotEquals(first.id, viewModel.state.value.puzzleId)
    }

    @Test
    @Config(qualifiers = "ru-w412dp-h915dp-420dpi")
    fun theSolvedPuzzleInRussian() {
        val viewModel = open(PuzzleMode.RATED)
        viewModel.solve()
        await { viewModel.state.value.ratingDelta != null }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_solved_ru.png")
    }

    @Test
    fun aWrongMoveCostsRatingAtOnceButThePuzzleCanStillBeSolved() {
        val viewModel = open(PuzzleMode.RATED)
        val puzzle = viewModel.puzzle()
        viewModel.onMove(viewModel.wrongMove())
        await { viewModel.state.value.ratingDelta != null }
        assertEquals(PuzzleStatus.WRONG, viewModel.state.value.status)
        assertTrue(viewModel.state.value.failed)
        assertTrue(viewModel.state.value.ratingDelta!! < 0)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_wrong.png")

        // The wrong move is taken back.
        viewModel.awaitMove()
        assertEquals(puzzle.position, viewModel.state.value.position)
        val delta = viewModel.state.value.ratingDelta
        viewModel.solve()
        assertEquals(PuzzleStatus.SOLVED, viewModel.state.value.status)
        assertTrue(viewModel.state.value.failed)
        assertEquals("the rating changes once", delta, viewModel.state.value.ratingDelta)
        assertEquals(listOf(puzzle.id), runBlocking { repository.repeatQueue() })
    }

    @Test
    fun hintsPointAtThePieceThenTheMoveAndTheSolutionPlaysItself() {
        val viewModel = open(PuzzleMode.RATED)
        val puzzle = viewModel.puzzle()
        val expected = viewModel.expected()
        viewModel.hint()
        assertEquals(expected.from, viewModel.state.value.hintSquare)
        assertNull(viewModel.state.value.hintMove)
        viewModel.hint()
        assertEquals(expected, viewModel.state.value.hintMove)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_hint.png")

        viewModel.showSolution()
        await { viewModel.state.value.status == PuzzleStatus.SHOWN }
        var end = puzzle.position
        for (move in puzzle.solution) end = end.play(move)
        assertEquals(end, viewModel.state.value.position)
        assertTrue(viewModel.state.value.failed)
        await { viewModel.state.value.ratingDelta != null }
        assertTrue(viewModel.state.value.ratingDelta!! < 0)
    }

    @Test
    fun themedPuzzlesHaveTheTheme() {
        val viewModel = open(PuzzleMode.RATED, theme = "smotheredMate")
        repeat(3) {
            assertTrue("smotheredMate" in viewModel.puzzle().themes)
            viewModel.showSolution()
            await { viewModel.state.value.done }
            viewModel.next()
            await { !viewModel.state.value.done && viewModel.state.value.canMove }
        }
    }

    @Test
    fun failedPuzzlesComeBackInTheRepeatMode() {
        val rated = open(PuzzleMode.RATED)
        val failed = rated.state.value.puzzleId
        rated.showSolution()
        await { rated.state.value.status == PuzzleStatus.SHOWN }
        await { runBlocking { repository.repeatQueue() }.isNotEmpty() }

        val repeat = open(PuzzleMode.REPEAT)
        assertEquals(failed, repeat.state.value.puzzleId)
        repeat.solve()
        assertEquals(PuzzleStatus.SOLVED, repeat.state.value.status)
        await { runBlocking { repository.repeatQueue() }.isEmpty() }
        repeat.next()
        await { repeat.state.value.status == PuzzleStatus.EMPTY }
    }

    @Test
    fun aStreakGetsHarderAndEndsAtTheFirstMistake() {
        val viewModel = open(PuzzleMode.STREAK)
        val first = viewModel.puzzle().rating!!
        viewModel.solve()
        await { viewModel.state.value.streakScore == 1 && viewModel.state.value.canMove }
        assertTrue(viewModel.puzzle().rating!! > first)
        assertTrue(viewModel.state.value.skipAvailable)
        viewModel.skip()
        await { !viewModel.state.value.skipAvailable && viewModel.state.value.canMove }

        viewModel.onMove(viewModel.wrongMove())
        await { viewModel.state.value.run != null }
        val run = viewModel.state.value.run!!
        assertEquals(PuzzleStatus.RUN_OVER, viewModel.state.value.status)
        assertEquals(1, run.score)
        assertTrue(run.newRecord)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_streak_over.png")
        assertEquals(1, runBlocking { repository.bestRun(PuzzleMode.STREAK.name).first() })

        viewModel.newRun()
        viewModel.awaitMove()
        assertEquals(0, viewModel.state.value.streakScore)
    }

    @Test
    fun aStormCountsSolvedPuzzlesUntilTheTimeIsUp() {
        val viewModel = open(PuzzleMode.STORM)
        assertFalse(viewModel.state.value.stormStarted)
        viewModel.solve()
        await { viewModel.state.value.stormScore == 1 && viewModel.state.value.canMove }
        assertTrue(viewModel.state.value.stormStarted)

        val before = viewModel.state.value.puzzleId
        viewModel.onMove(viewModel.wrongMove())
        await { viewModel.state.value.puzzleId != before && viewModel.state.value.canMove }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/puzzle_storm.png")

        now += 200_000
        await { viewModel.state.value.run != null }
        val run = viewModel.state.value.run!!
        assertEquals(1, run.score)
        assertEquals(1, run.mistakes)
        assertEquals(PuzzleStatus.RUN_OVER, viewModel.state.value.status)
    }

    @Test
    fun ownSetsAreSolvedInOrderAndKeepTheirProgress() {
        val puzzles = (0 until 3).map { library.puzzle(it * 1000) }
        val setId = runBlocking { repository.importSet("Mine", puzzles) }
        val viewModel = open(PuzzleMode.SET, setId = setId)
        assertEquals(1, viewModel.state.value.setPosition)
        assertEquals(3, viewModel.state.value.setSize)
        assertEquals(puzzles[0].position, viewModel.state.value.position)
        assertEquals(puzzles[0].rating, viewModel.state.value.puzzleRating)

        val first = puzzles[0]
        var ply = 0
        while (ply < first.solution.size) {
            viewModel.awaitMove()
            viewModel.onMove(first.solution[ply])
            ply += 2
            await { viewModel.state.value.done || viewModel.state.value.moveNumber > ply / 2 && viewModel.state.value.canMove }
        }
        assertEquals(PuzzleStatus.SOLVED, viewModel.state.value.status)
        await { runBlocking { repository.sets.first() }.single().solved == 1 }
        viewModel.next()
        await { viewModel.state.value.setPosition == 2 && viewModel.state.value.canMove }
        assertEquals(puzzles[1].position, viewModel.state.value.position)
    }

    @Test
    fun mistakesFromGamesAreKeptOnce() = runBlocking {
        val puzzle = library.puzzle(5)
        val mistake = MistakePuzzle(
            Puzzle("", puzzle.start, puzzle.setupMove, puzzle.solution.take(1), gameMove = null, bestWinPercent = 60.0),
            "A – B · 12. Qd5",
        )
        assertEquals(1, repository.addMistakes(listOf(mistake), "Mistakes"))
        assertEquals(0, repository.addMistakes(listOf(mistake), "Mistakes"))
        val set = repository.sets.first().single()
        assertEquals(1, set.total)
        val stored = repository.setPuzzle(repository.setQueue(set.id).single())
        assertNotNull(stored)
        assertEquals("A – B · 12. Qd5", stored!!.source)
        assertTrue(stored.puzzle.judgedByEngine)
        assertEquals(puzzle.position, stored.puzzle.position)
    }

    @Test
    fun theRatingDecaysOnlyInCertaintyWithTimeAway() = runBlocking {
        val solved = library.puzzle(library.size / 2)
        repository.recordRated(solved.id, 1500, solved = true, mode = "RATED")
        val settled = repository.rating.first()
        now += 400L * 86_400_000
        val change = repository.recordRated(library.puzzle(0).id, 1500, solved = true, mode = "RATED")
        assertEquals(settled.rating, change.before.rating, 0.001)
        assertTrue(change.before.deviation > settled.deviation)
    }

    companion object {
        /** The puzzles that ship, read once for all the tests. */
        val library: PuzzleLibrary by lazy { File("src/main/assets/puzzles.tsv").inputStream().use(PuzzleLibrary::read) }
    }
}
