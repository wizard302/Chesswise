package io.github.wizard302.chesswise.feature.analysis

import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.engine.UciEngine
import io.github.wizard302.chesswise.core.ui.board.CHESS_BOARD_TAG
import io.github.wizard302.chesswise.core.ui.theme.ChesswiseTheme
import io.github.wizard302.chesswise.data.SavedAnalysis
import io.github.wizard302.chesswise.data.SavedAnalysisStore
import io.github.wizard302.chesswise.feature.play.ScriptedEngine
import io.github.wizard302.chesswise.settings.AppSettings
import io.github.wizard302.chesswise.settings.LocalAppSettings
import io.github.wizard302.chesswise.ui.LocalNetworkAccess
import io.github.wizard302.chesswise.ui.NetworkAccess
import java.io.File
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The analysis screens, rendered on the JVM; images go to build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class AnalysisScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val names = File("src/main/assets/openings.tsv").reader().use(Openings::read)

    private val annotated = Pgn.parse(
        """
        [White "Morphy"]
        [Black "Duke Karl / Count Isouard"]
        [Result "1-0"]

        1. e4 e5 2. Nf3 d6 3. d4 Bg4 {This pin is a mistake.} (3... exd4 4. Nxd4 Nf6) 4. dxe5 Bxf3
        5. Qxf3 dxe5 6. Bc4 Nf6 7. Qb3! qe7 1-0
        """.trimIndent(),
    ).single().game

    private fun await(condition: () -> Boolean) {
        compose.waitUntil(10_000) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            condition()
        }
    }

    private fun show(viewModel: AnalysisViewModel, settings: AppSettings = AppSettings()) {
        compose.setContent {
            var current by remember { mutableStateOf(settings) }
            ChesswiseTheme {
                CompositionLocalProvider(LocalAppSettings provides current) {
                    AnalysisScreen(
                        viewModel = viewModel,
                        onSettingsChange = { current = it },
                        onClose = {},
                        onEditPosition = {},
                        onPlay = {},
                    )
                }
            }
        }
    }

    @Test
    fun aGameWithVariationsAndTheEngine() {
        val node = annotated.mainLine()[5] // 3... Bg4
        val vm = AnalysisViewModel(
            launchEngine = { UciEngine(ScriptedEngine()) },
            openings = { names },
            restored = SavedAnalysis.of(annotated, node),
        )
        show(vm)
        await { vm.state.value.engineStatus == EngineStatus.FINISHED && vm.state.value.opening != null }
        assertEquals("Philidor Defense", vm.state.value.opening?.name?.substringBefore(':'))
        compose.onNodeWithText("This pin is a mistake.").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis.png")

        // A tap on a move in the variation goes there.
        compose.onNodeWithText("Nxd4").performClick()
        assertEquals("Nxd4", vm.state.value.current.san)
        assertTrue(vm.state.value.inVariation)
        compose.onNodeWithText("Move").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Make it the main line").assertExists()
        captureScreenRoboImage("build/outputs/roborazzi/analysis_move_sheet.png")
    }

    @Test
    fun theBoardStaysPutWhileTheEngineStartsOver() {
        // Fool's mate: the last position is over, so the engine shows no lines there.
        val game = Pgn.parse("1. f3 e5 2. g4 Qh4# 0-1").single().game
        val vm = AnalysisViewModel(
            launchEngine = { UciEngine(ScriptedEngine()) },
            openings = { names },
            restored = SavedAnalysis.of(game, game.mainLine()[1]),
        )
        show(vm)
        fun boardTop() = compose.onNodeWithTag(CHESS_BOARD_TAG).fetchSemanticsNode().positionInRoot.y
        await { vm.state.value.engineStatus == EngineStatus.FINISHED }
        assertEquals(vm.state.value.lineCount, vm.state.value.lines.size)
        val top = boardTop()

        // Right after a step the old lines are gone and the new ones not in yet.
        vm.forward()
        compose.waitForIdle()
        assertTrue(vm.state.value.lines.size < vm.state.value.lineCount)
        assertEquals(top, boardTop())
        await { vm.state.value.engineStatus == EngineStatus.FINISHED }
        assertEquals(top, boardTop())

        // Mate on the board: no lines at all.
        vm.forward()
        compose.waitForIdle()
        assertTrue(vm.state.value.outcome != null)
        assertEquals(top, boardTop())
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h834dp-420dpi")
    fun fiveLinesAndMaiaLeaveTheMovesTheirRoom() {
        // The author's phone: 5 lines, Maia, fonts at 115 %, the room left by the system bars.
        org.robolectric.RuntimeEnvironment.setFontScale(1.15f)
        val game = Pgn.parse(
            "1. e4 e5 2. Nf3 d6 3. Bc4 Nf6 4. d3 Nbd7 5. c3 Be7 6. d4 O-O 7. dxe5 Nxe5 8. Nxe5 dxe5 " +
                "9. O-O Qxd1 10. Rxd1 Rd8 11. Rf1 Nxe4 12. Re1 Nd6 13. Bb3 Bf5 14. Na3 a6 15. Be3 h6 *",
        ).single().game
        val network = File("../engines/maia/src/test/resources/maia/tiny-mean.pt")
        val vm = AnalysisViewModel(
            launchEngine = { UciEngine(ScriptedEngine()) },
            openings = { names },
            restored = SavedAnalysis.of(game, game.mainLine()[8]),
            maiaFile = { network },
        )
        compose.setContent {
            var current by remember { mutableStateOf(AppSettings(analysisLines = 5, maiaElo = 1500)) }
            ChesswiseTheme {
                CompositionLocalProvider(
                    LocalAppSettings provides current,
                    LocalNetworkAccess provides NetworkAccess(maiaInstalled = true),
                ) {
                    AnalysisScreen(viewModel = vm, onSettingsChange = { current = it }, onClose = {}, onEditPosition = {}, onPlay = {})
                }
            }
        }
        await { vm.state.value.engineStatus == EngineStatus.FINISHED && vm.state.value.human != null }
        compose.onNodeWithText("Be3").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_five_lines_ru.png")
        compose.onNodeWithText("Движок").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_engine_tab_ru.png")
        compose.onNodeWithText("Maia 1500").assertIsDisplayed()
        compose.onNodeWithText("Считать дальше").assertIsDisplayed()
        assertEquals(5, vm.state.value.lines.size)
    }

    @Test
    fun maiaShowsTheMovesAHumanWouldChoose() {
        val network = File("../engines/maia/src/test/resources/maia/tiny-mean.pt")
        val vm = AnalysisViewModel(openings = { names }, restored = SavedAnalysis.of(annotated, annotated.mainLine()[3]), maiaFile = { network })
        compose.setContent {
            ChesswiseTheme {
                CompositionLocalProvider(
                    LocalAppSettings provides AppSettings(analysisEngine = false, maiaElo = 1100),
                    LocalNetworkAccess provides NetworkAccess(maiaInstalled = true),
                ) {
                    AnalysisScreen(viewModel = vm, onSettingsChange = {}, onClose = {}, onEditPosition = {}, onPlay = {})
                }
            }
        }
        await { vm.state.value.human != null }
        val human = vm.state.value.human!!
        assertEquals(1100, human.elo)
        assertEquals(3, human.moves.size)
        assertTrue(human.moves.zipWithNext().all { (a, b) -> a.probability >= b.probability })
        // Maia's moves are on the engine tab.
        compose.onNodeWithText("Maia 1100").assertDoesNotExist()
        compose.onNodeWithText("Engine").performClick()
        compose.onNodeWithText("Maia 1100").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_maia.png")

        // A tap on the line plays the likeliest move.
        val before = vm.state.value.current
        compose.onNodeWithText("Maia 1100").performClick()
        assertEquals(human.moves.first().move, vm.state.value.current.move)
        assertTrue(vm.state.value.current.parent === before)
    }


    @Test
    @Config(qualifiers = "ru-w412dp-h915dp-420dpi")
    fun theEngineSwitchedOffInRussian() {
        val vm = AnalysisViewModel(openings = { names }, restored = SavedAnalysis.of(annotated, annotated.lastNode))
        show(vm, AppSettings(analysisEngine = false))
        compose.onNodeWithText("Движок выключен").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_engine_off_ru.png")
    }

    @Test
    fun anEmptyBoardInvitesAMove() {
        show(AnalysisViewModel(), AppSettings(analysisEngine = false))
        compose.onNodeWithText("Make a move on the board, or tap one of the engine's lines.").assertExists()
    }

    @Test
    fun theSectionOffersToContinueAndOpensANewBoard() {
        val store = SavedAnalysisStore(File(folder.root, "analysis.json"), CoroutineScope(SupervisorJob() + Dispatchers.Default))
        store.save(SavedAnalysis.of(annotated, annotated.lastNode))
        val vm = AnalysisHomeViewModel(store)
        var opened = 0
        compose.setContent {
            ChesswiseTheme { AnalysisHomeScreen(vm, onOpenBoard = { opened++ }, onOpenEditor = {}) }
        }
        compose.onNodeWithText("Morphy – Duke Karl / Count Isouard").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/analysis_home.png")

        compose.onNodeWithText("New board").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
        assertEquals(0, store.current.value!!.mainLinePlies)
    }

    @Test
    @Config(qualifiers = "ru-w412dp-h915dp-420dpi")
    fun aFileWithSeveralGamesAsksWhichOne() {
        val store = SavedAnalysisStore(File(folder.root, "analysis.json"), CoroutineScope(SupervisorJob() + Dispatchers.Default))
        val vm = AnalysisHomeViewModel(store)
        var opened = 0
        compose.setContent {
            ChesswiseTheme { AnalysisHomeScreen(vm, onOpenBoard = { opened++ }, onOpenEditor = {}) }
        }
        vm.openText(
            """
            [Event "Casual"] [White "Anderssen"] [Black "Kieseritzky"] [Date "1851.06.21"] [Result "1-0"]
            1. e4 e5 2. f4 1-0
            [Event "Casual"] [White "Anderssen"] [Black "Dufresne"] [Date "1852.??.??"] [Result "1-0"]
            1. e4 e5 2. Nf3 Nc6 3. Bc4 Bc5 4. Bx 1-0
            """.trimIndent(),
        )
        await { vm.state.value.choices != null }
        captureScreenRoboImage("build/outputs/roborazzi/analysis_choose_game_ru.png") // the sheet is a window of its own
        compose.onNodeWithText("Anderssen – Dufresne").performClick()
        compose.waitForIdle()
        // That game is damaged: the user is asked first.
        compose.onNodeWithText("Прочитано не всё").assertExists()
        compose.onNodeWithText("Открыть").performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
        assertEquals(6, store.current.value!!.mainLinePlies)
    }
}
