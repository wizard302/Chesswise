package io.github.wizard302.chesswise.feature.learn

import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.parseSan
import io.github.wizard302.chesswise.core.chess.toSan
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.Schedule
import io.github.wizard302.chesswise.core.ui.theme.ChesswiseTheme
import io.github.wizard302.chesswise.data.ChesswiseDatabase
import io.github.wizard302.chesswise.data.openings.OpeningRepository
import io.github.wizard302.chesswise.feature.play.BotEngine
import io.github.wizard302.chesswise.feature.play.BotSetup
import io.github.wizard302.chesswise.feature.play.GameSetup
import io.github.wizard302.chesswise.feature.play.GameViewModel
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Learn section on the real screens, with the bundled courses and statistics and a database in memory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class OpeningsTest {
    @get:Rule
    val compose = createComposeRule()

    private val database = ChesswiseDatabase.inMemory(RuntimeEnvironment.getApplication())
    private var now = 1_000_000_000L
    private val repository = OpeningRepository(database, courses = { courses }, clock = { now })

    private fun await(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            condition()
        }
    }

    private fun choices() = OpeningChoices({ courses }, repository.myRepertoires, { openings })

    @Test
    fun everyCourseHasItsTextsAndEndsItsLinesOnItsOwnMoves() {
        val spec = File("../tools/openings/courses.tsv").readLines()
            .filter { it.isNotBlank() && !it.startsWith('#') }
            .map { it.split('\t')[0] }
        assertEquals(spec, courses.map { it.id.removePrefix(Repertoire.COURSE_PREFIX) })
        assertEquals(spec.toSet(), COURSE_TEXTS.keys)
        for (course in courses) {
            assertTrue("${course.id} is empty", course.size > 0)
            for (line in course.lines) {
                val last = line.last
                assertEquals("${course.id}: a line ends on the opponent's move", course.side, last.parent!!.position.sideToMove)
            }
        }
        assertTrue(stats[Position.START].size >= 10)
        assertTrue("1. e4 is the most played", stats[Position.START].first().move == Position.START.parseSan("e4"))
    }

    @Test
    fun learningALineThenReviewingIt() {
        val italian = "${Repertoire.COURSE_PREFIX}italian"
        val learn = OpeningTrainerViewModel(italian, learn = true, repository, { openings }, clock = { now }, timing = TrainerTiming(10, 10, 10))
        compose.setContent { ChesswiseTheme { OpeningTrainerScreen(learn, "Italian Game", onClose = {}, onAnalyse = {}, onPlayOn = {}) } }
        await { learn.state.value.status == TrainerStatus.SHOWING }
        assertEquals(Side.WHITE, learn.state.value.orientation)
        assertTrue(learn.state.value.showingLine)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/trainer_learn_show.png")
        // Learning takes the course up.
        assertEquals(setOf(italian), runBlocking { repository.startedCourseIds.first() })

        // Copy every move shown, then play them again from memory.
        while (learn.state.value.status != TrainerStatus.LINE_DONE) {
            await { learn.state.value.status in setOf(TrainerStatus.SHOWING, TrainerStatus.ASKING, TrainerStatus.LINE_DONE) }
            val state = learn.state.value
            if (state.status == TrainerStatus.LINE_DONE) break
            if (state.status == TrainerStatus.ASKING && !state.showingLine && state.moveNumber == 2) {
                // A miss on the second move from memory: the answer appears and must be played.
                val wrong = state.position.legalMoves.first { move -> answerOf(learn) != move }
                learn.onMove(wrong)
                await { learn.state.value.status == TrainerStatus.WRONG }
                assertNotNull(learn.state.value.answer)
                compose.onRoot().captureRoboImage("build/outputs/roborazzi/trainer_wrong.png")
            }
            val position = learn.state.value.position
            learn.onMove(answerOf(learn))
            await { learn.state.value.position != position || learn.state.value.status == TrainerStatus.LINE_DONE }
        }
        val done = learn.state.value
        assertEquals(done.lineAsked - 1, done.lineCorrect)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/trainer_line_done.png")

        val learned = runBlocking { repository.states.first() }
        assertEquals(done.lineAsked, learned.size)
        assertTrue(learned.values.all { it.level == 1 && it.dueAt == now + Schedule.INTERVALS[0] })

        // Four hours later every move of the line is due, and the review asks only those.
        now += Schedule.INTERVALS[0]
        val review = OpeningTrainerViewModel(null, learn = false, repository, { openings }, clock = { now }, timing = TrainerTiming(10, 10, 10))
        await { review.state.value.status == TrainerStatus.ASKING }
        assertEquals(learned.size, review.state.value.remaining)
        while (review.state.value.status != TrainerStatus.LINE_DONE) {
            val position = review.state.value.position
            review.onMove(answerOf(review))
            await { review.state.value.position != position || review.state.value.status == TrainerStatus.LINE_DONE }
            await { review.state.value.status in setOf(TrainerStatus.ASKING, TrainerStatus.LINE_DONE) }
        }
        assertEquals(0, review.state.value.remaining)
        val reviewed = runBlocking { repository.states.first() }
        assertTrue(reviewed.values.all { it.level == 2 })
    }

    /** The move the trainer waits for now. */
    private fun answerOf(viewModel: OpeningTrainerViewModel) = viewModel.expectedMove()!!

    @Test
    fun theLearnScreensShowTheCoursesAndTheProgress() {
        runBlocking {
            repository.startCourse("${Repertoire.COURSE_PREFIX}sicilian-najdorf")
            val game = OpeningRepository.treeOf("1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 (3... Nf6 4. O-O) 4. Ba4 *")!!
            repository.importRepertoire("My Spanish", Side.WHITE, game)
            val najdorf = courses.first { it.id.endsWith("najdorf") }
            repository.record(emptyMap(), najdorf.cards.take(5).toSet())
        }
        val viewModel = LearnViewModel(repository, { null }, { null }, clock = { now })
        await { !viewModel.state.value.loading && viewModel.state.value.own.isNotEmpty() && viewModel.state.value.mine.first().progress.learned == 5 }
        val state = viewModel.state.value
        assertEquals(listOf("Sicilian: Najdorf", "My Spanish"), state.mine.map { it.repertoire.name ?: it.courseId?.let(::englishName) })
        compose.setContent {
            ChesswiseTheme {
                androidx.compose.material3.Surface { LearnScreen(state, onReview = {}, onExplorer = {}, onCourse = {}, onCatalog = {}, onImport = {}, onConfirmImport = { _, _ -> }, onDismissImport = {}) }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/learn_home.png")
    }

    @Test
    fun theCatalogAndACourse() {
        val viewModel = LearnViewModel(repository, { null }, { null }, clock = { now })
        await { !viewModel.state.value.loading }
        var screen by mutableStateOf("catalog")
        compose.setContent {
            ChesswiseTheme {
                val state by viewModel.state.collectAsState()
                if (screen == "catalog") {
                    CourseCatalogScreen(state, onCourse = {}, onClose = {})
                } else {
                    CourseScreen(state.summary("${Repertoire.COURSE_PREFIX}italian"), {}, {}, {}, {}, {}, {}, {})
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/learn_catalog.png")
        screen = "course"
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/learn_course.png")
    }

    @Test
    @Config(qualifiers = "ru-w412dp-h915dp-420dpi")
    fun theCourseInRussian() {
        val viewModel = LearnViewModel(repository, { null }, { null }, clock = { now })
        await { !viewModel.state.value.loading }
        compose.setContent {
            val state by viewModel.state.collectAsState()
            ChesswiseTheme { CourseScreen(state.summary("${Repertoire.COURSE_PREFIX}caro-kann"), {}, {}, {}, {}, {}, {}, {}) }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/learn_course_ru.png")
    }

    @Test
    fun theExplorerFollowsMovesAndFindsOpeningsByName() {
        val viewModel = OpeningExplorerViewModel({ stats }, { openings })
        compose.setContent {
            ChesswiseTheme {
                CompositionLocalProvider(LocalOpeningChoices provides choices()) {
                    OpeningExplorerScreen(viewModel, onClose = {}, onAnalyse = {}, onPlay = {})
                }
            }
        }
        await { !viewModel.state.value.loading }
        viewModel.onMove(Position.START.parseSan("e4")!!)
        await { viewModel.state.value.path == listOf("e4") }
        assertTrue(viewModel.state.value.moves.map { it.san }.containsAll(listOf("e5", "c5", "e6", "c6")))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/explorer.png")

        viewModel.search("najdorf")
        val najdorf = viewModel.state.value.results.first { it.opening.name == "Sicilian Defense: Najdorf Variation" }
        viewModel.open(najdorf)
        await { viewModel.state.value.opening?.name?.contains("Najdorf") == true }
        assertEquals(10, viewModel.state.value.path.size)
        viewModel.back()
        assertEquals(9, viewModel.state.value.path.size)
        viewModel.forward()
        assertEquals(10, viewModel.state.value.path.size)
    }

    @Test
    fun theComputerKeepsToTheChosenCourse() {
        val italian = courses.first { it.id.endsWith(":italian") }
        val bot = BotSetup(Side.BLACK, 1500, BotEngine.STOCKFISH, italian.id)
        // No engine at all: every move must come from the book.
        val viewModel = GameViewModel(
            setup = GameSetup(bot = bot),
            launchEngine = { error("The engine was asked") },
            openingBook = { BotOpenings.bookFor(bot, OpeningStats.EMPTY, italian) },
        )
        await { viewModel.state.value.position.sideToMove == Side.BLACK }
        assertEquals(Position.START.play(Position.START.parseSan("e4")!!).hash, viewModel.state.value.position.hash)
        viewModel.onMove(viewModel.state.value.position.parseSan("e5")!!)
        await { viewModel.state.value.position.sideToMove == Side.BLACK }
        viewModel.onMove(viewModel.state.value.position.parseSan("Nc6")!!)
        await { viewModel.state.value.position.sideToMove == Side.BLACK }
        val moves = Pgn.write(viewModel.gameForAnalysis("You")).substringAfter("\n\n")
        assertTrue(moves, moves.startsWith("1. e4 e5 2. Nf3 Nc6 3. Bc4"))
        assertFalse(viewModel.state.value.engineFailed)
    }

    @Test
    fun aNamedOpeningBringsItsWholeFamily() {
        assertEquals("London System", BotOpenings.familyOf("Queen's Pawn Game: London System, with e6"))
        val key = BotOpenings.line("1. d4 d5 2. Nf3 Nf6 3. Bf4")
        val book = BotOpenings.bookFor(BotSetup(Side.BLACK, null, BotEngine.MAIA, key), stats, null, openings)
        fun after(vararg sans: String) = sans.fold(Position.START) { position, san -> position.play(position.parseSan(san)!!) }
        fun Position.picks() = (0 until 100).map { toSan(book.book.pick(this, kotlin.random.Random(it))!!) }.toSet()
        // The chosen line, and the London lines of the data set after 1... Nf6 and 1... g6.
        assertEquals(setOf("Bf4"), after("d4", "d5", "Nf3", "Nf6").picks())
        assertTrue(after("d4", "Nf6").picks().all { it in setOf("Bf4", "Nf3") })
        assertEquals(setOf("Nf3"), after("d4", "g6").picks())
        // No London line answers 1... e6: the plan does.
        val afterE6 = after("d4", "e6")
        assertEquals(null, book.book.pick(afterE6, kotlin.random.Random(0)))
        assertEquals(listOf("Nf3", "Bf4"), book.plan.candidates(afterE6).take(2).map { afterE6.toSan(it) })

        // "Closed" is in many openings' names: the Ruy Lopez's closed lines do not bring the Sicilian's.
        assertTrue(BotOpenings.isDistinctive("Najdorf Variation"))
        assertFalse(BotOpenings.isDistinctive("Exchange Variation"))
        val closed = BotOpenings.line(openings.lines.first { it.opening.name == "Ruy Lopez: Closed" }.pgn)
        val ruy = BotOpenings.bookFor(BotSetup(Side.BLACK, null, BotEngine.MAIA, closed), stats, null, openings)
        assertEquals(null, ruy.book.pick(after("e4", "c5"), kotlin.random.Random(0)))
        assertEquals("Bb5", after("e4", "e5", "Nf3", "Nc6").let { it.toSan(ruy.book.pick(it, kotlin.random.Random(0))!!) })
    }

    @Test
    fun theComputerKeepsToThePlanWhileStockfishFindsItGoodEnough() {
        val key = BotOpenings.line("1. d4 d5 2. Nf3 Nf6 3. Bf4")
        val bot = BotSetup(Side.BLACK, 1500, BotEngine.STOCKFISH, key)
        // The scripted Stockfish likes e4 best everywhere, Bf4 10 less, Nf3 20 less, the rest 50 less.
        val transport = io.github.wizard302.chesswise.feature.play.ScriptedEngine(
            scores = mapOf("e2e4" to 50, "c1f4" to 40, "g1f3" to 30),
        )
        val viewModel = GameViewModel(
            setup = GameSetup(bot = bot),
            launchEngine = { io.github.wizard302.chesswise.core.engine.UciEngine(transport) },
            openingBook = { BotOpenings.bookFor(bot, OpeningStats.EMPTY, null, openings) },
        )
        fun reply(san: String) {
            val before = viewModel.state.value.moves.size
            viewModel.onMove(viewModel.state.value.position.parseSan(san)!!)
            await { viewModel.state.value.moves.size == before + 2 && !viewModel.state.value.botThinking }
        }
        await { viewModel.state.value.moves.size == 1 }
        // Out of the lines at once: the plan gives Nf3, then Bf4, both within 30 of e4.
        reply("e6")
        reply("b6")
        // e3, Nbd2 and c3 are 50 worse: the engine takes over.
        reply("h6")
        assertEquals(listOf("d4", "e6", "Nf3", "b6", "Bf4", "h6", "e4"), viewModel.state.value.moves)
        assertTrue("go movetime 250 searchmoves g1f3" in transport.received)
        assertTrue("setoption name UCI_LimitStrength value false" in transport.received)
        assertFalse(viewModel.state.value.engineFailed)
    }

    @Test
    fun theOpeningsPanelOnTheAnalysisBoardPlaysTheTappedMove() {
        val game = OpeningRepository.treeOf("1. e4 c5 2. Nf3 *")!!
        val viewModel = io.github.wizard302.chesswise.feature.analysis.AnalysisViewModel(
            openings = { openings },
            restored = io.github.wizard302.chesswise.data.SavedAnalysis.of(game, game.mainLine().last()),
        )
        compose.setContent {
            ChesswiseTheme {
                CompositionLocalProvider(
                    io.github.wizard302.chesswise.settings.LocalAppSettings provides
                        io.github.wizard302.chesswise.settings.AppSettings(analysisEngine = false),
                ) {
                    io.github.wizard302.chesswise.feature.analysis.AnalysisScreen(
                        viewModel = viewModel, onSettingsChange = {}, onClose = {}, onEditPosition = {}, onPlay = {},
                        openingStats = stats,
                    )
                }
            }
        }
        compose.onNodeWithText("Openings").performClick()
        compose.onNodeWithText("d6").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_openings.png")
        compose.onNodeWithText("d6").performClick()
        await { viewModel.state.value.position.fullmoveNumber == 3 }
        assertEquals(Side.WHITE, viewModel.state.value.position.sideToMove)
    }

    @Test
    fun theComputersOpeningIsChosenFromCoursesAndNames() {
        compose.setContent {
            ChesswiseTheme {
                CompositionLocalProvider(LocalOpeningChoices provides choices()) {
                    BotOpeningPicker(selected = null, onPick = {}, onDismiss = {})
                }
            }
        }
        await { compose.onAllNodesWithText("Italian Game").fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/bot_opening_picker.png")
    }

    companion object {
        val courses: List<Repertoire> by lazy { Repertoire.readCourses(File("src/main/assets/courses.pgn").readText()) }
        val stats: OpeningStats by lazy { File("src/main/assets/opening_stats.bin").inputStream().use(OpeningStats::read) }
        val openings: Openings by lazy { File("src/main/assets/openings.tsv").reader().use(Openings::read) }

        private val ENGLISH = mapOf("sicilian-najdorf" to "Sicilian: Najdorf")

        fun englishName(id: String): String = ENGLISH.getValue(id)
    }
}
