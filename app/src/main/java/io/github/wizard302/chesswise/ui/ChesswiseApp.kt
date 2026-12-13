package io.github.wizard302.chesswise.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.wizard302.chesswise.ChesswiseApplication
import io.github.wizard302.chesswise.Incoming
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.data.SavedAnalysis
import io.github.wizard302.chesswise.feature.analysis.AnalysisHomeScreen
import io.github.wizard302.chesswise.feature.analysis.AnalysisHomeViewModel
import io.github.wizard302.chesswise.feature.analysis.AnalysisScreen
import io.github.wizard302.chesswise.feature.analysis.AnalysisViewModel
import io.github.wizard302.chesswise.feature.analysis.isChess960
import io.github.wizard302.chesswise.feature.editor.EditorViewModel
import io.github.wizard302.chesswise.core.openings.BotBook
import io.github.wizard302.chesswise.core.openings.OpeningStats
import androidx.compose.runtime.produceState
import io.github.wizard302.chesswise.feature.learn.BotOpenings
import io.github.wizard302.chesswise.feature.learn.CourseCatalogScreen
import io.github.wizard302.chesswise.feature.learn.CourseScreen
import io.github.wizard302.chesswise.feature.learn.LearnScreen
import io.github.wizard302.chesswise.feature.learn.LearnViewModel
import io.github.wizard302.chesswise.feature.learn.LocalOpeningChoices
import io.github.wizard302.chesswise.feature.learn.OpeningChoices
import io.github.wizard302.chesswise.feature.learn.OpeningExplorerScreen
import io.github.wizard302.chesswise.feature.learn.OpeningExplorerViewModel
import io.github.wizard302.chesswise.feature.learn.OpeningTrainerScreen
import io.github.wizard302.chesswise.feature.learn.OpeningTrainerViewModel
import io.github.wizard302.chesswise.feature.learn.repertoireName
import io.github.wizard302.chesswise.feature.play.BotGameSetupSheet
import io.github.wizard302.chesswise.navigation.CourseCatalogRoute
import io.github.wizard302.chesswise.navigation.CourseRoute
import io.github.wizard302.chesswise.navigation.OpeningExplorerRoute
import io.github.wizard302.chesswise.navigation.OpeningTrainerRoute
import io.github.wizard302.chesswise.feature.more.MoreScreen
import io.github.wizard302.chesswise.feature.editor.EditorScreen
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.feature.play.BotEngine
import io.github.wizard302.chesswise.feature.play.BotSetup
import io.github.wizard302.chesswise.feature.play.GameScreen
import io.github.wizard302.chesswise.feature.play.GameSetup
import io.github.wizard302.chesswise.feature.play.GameViewModel
import io.github.wizard302.chesswise.feature.play.PlayScreen
import io.github.wizard302.chesswise.feature.play.TimeControl
import io.github.wizard302.chesswise.feature.puzzles.PuzzleMode
import io.github.wizard302.chesswise.feature.puzzles.PuzzleScreen
import io.github.wizard302.chesswise.feature.puzzles.PuzzleSetsScreen
import io.github.wizard302.chesswise.feature.puzzles.PuzzleThemesScreen
import io.github.wizard302.chesswise.feature.puzzles.PuzzleViewModel
import io.github.wizard302.chesswise.feature.puzzles.PuzzlesHomeViewModel
import io.github.wizard302.chesswise.feature.puzzles.PuzzlesScreen
import io.github.wizard302.chesswise.feature.puzzles.themeName
import io.github.wizard302.chesswise.navigation.PuzzleRoute
import io.github.wizard302.chesswise.navigation.PuzzleSetsRoute
import io.github.wizard302.chesswise.navigation.PuzzleThemesRoute
import io.github.wizard302.chesswise.feature.settings.SettingsScreen
import io.github.wizard302.chesswise.navigation.AnalysisBoardRoute
import io.github.wizard302.chesswise.navigation.AnalysisRoute
import io.github.wizard302.chesswise.navigation.EditorRoute
import io.github.wizard302.chesswise.navigation.GameRoute
import io.github.wizard302.chesswise.navigation.LearnRoute
import io.github.wizard302.chesswise.navigation.MoreRoute
import io.github.wizard302.chesswise.navigation.PlayRoute
import io.github.wizard302.chesswise.navigation.PuzzlesRoute
import io.github.wizard302.chesswise.navigation.SettingsRoute
import io.github.wizard302.chesswise.navigation.DownloadsRoute
import io.github.wizard302.chesswise.feature.settings.DownloadsScreen
import io.github.wizard302.chesswise.feature.settings.DownloadsViewModel
import io.github.wizard302.chesswise.data.downloads.Asset
import io.github.wizard302.chesswise.data.downloads.AssetState
import io.github.wizard302.chesswise.navigation.TopLevelDestination
import io.github.wizard302.chesswise.settings.AppSettings
import io.github.wizard302.chesswise.settings.LocalAppSettings
import kotlinx.coroutines.launch

@Composable
fun ChesswiseApp() {
    val container = (LocalContext.current.applicationContext as ChesswiseApplication).container
    val settingsRepository = container.settings
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    // Games and tools take the whole screen; the bar belongs to the five sections only.
    val onTopLevel = TopLevelDestination.entries.any { currentDestination?.hasRoute(it.route::class) == true }

    fun startGame(setup: GameSetup) {
        navController.navigate(
            route = GameRoute(
                fen = setup.startFen,
                chess960 = setup.chess960,
                minutes = setup.timeControl?.minutes ?: 0,
                incrementSeconds = setup.timeControl?.incrementSeconds ?: 0,
                faceToFace = setup.faceToFace,
                botGame = setup.bot != null,
                humanIsWhite = setup.bot?.humanSide != Side.BLACK,
                botElo = setup.bot?.elo ?: 0,
                botEngine = (setup.bot?.engine ?: BotEngine.STOCKFISH).name,
                opening = setup.bot?.opening,
            ),
        ) {
            // One game at a time: a game started from the analysis of an earlier one replaces both.
            popUpTo<GameRoute> { inclusive = true }
        }
    }

    /** Shows the analysis board with what the analysis store holds, replacing a board already open. */
    fun openAnalysisBoard(review: Boolean = false) {
        navController.navigate(AnalysisBoardRoute(review)) {
            popUpTo<AnalysisBoardRoute> { inclusive = true }
        }
    }

    /** The Puzzles section's state, for its home and the lists it opens. */
    @Composable
    fun puzzlesHome(): PuzzlesHomeViewModel = viewModel {
        PuzzlesHomeViewModel(container.puzzles, { container.puzzleLibrary.await() }, container::openDocument, container::documentName)
    }

    /** The Learn section's state, for its home and the screens it opens. */
    @Composable
    fun learnHome(): LearnViewModel = viewModel {
        LearnViewModel(container.openingRepository, container::openDocument, container::documentName)
    }

    /** Opens [fen] on the analysis board, from the position editor. */
    fun analysePosition(fen: String) {
        val position = Position.fromFenOrNull(fen) ?: return
        container.savedAnalysis.save(SavedAnalysis.of(Game(position, isChess960(position))))
        navController.popBackStack() // the editor
        openAnalysisBoard()
    }

    // Something shared with the app or opened with it: the Analysis section takes it from here.
    val incoming by container.incoming.collectAsStateWithLifecycle()
    LaunchedEffect(incoming) {
        if (incoming != null) {
            navController.navigate(AnalysisRoute) {
                popUpTo(navController.graph.findStartDestination().id)
                launchSingleTop = true
            }
        }
    }

    val downloadStates by container.downloads.states.collectAsStateWithLifecycle()
    val networkAccess = NetworkAccess(
        maiaInstalled = Asset.MAIA.any { downloadStates[it] is AssetState.Installed },
        openDownloads = { navController.navigate(DownloadsRoute) { launchSingleTop = true } },
    )

    val openingChoices = remember {
        OpeningChoices(
            courses = { container.courses.await() },
            mine = container.openingRepository.myRepertoires,
            openings = { container.openings.await() },
        )
    }

    CompositionLocalProvider(
        LocalAppSettings provides settings,
        LocalNetworkAccess provides networkAccess,
        LocalOpeningChoices provides openingChoices,
    ) {
        Scaffold(
            // Every screen deals with the system bars itself.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (onTopLevel) {
                    NavigationBar {
                        TopLevelDestination.entries.forEach { destination ->
                            val label = stringResource(destination.labelRes)
                            NavigationBarItem(
                                selected = currentDestination?.hierarchy
                                    ?.any { it.hasRoute(destination.route::class) } == true,
                                onClick = {
                                    navController.navigate(destination.route) {
                                        // One copy of each section; switching tabs keeps their state.
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(painterResource(destination.iconRes), contentDescription = null) },
                                label = { Text(label, maxLines = 1) },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = PlayRoute,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable<PlayRoute> {
                    val savedGame by container.savedGame.current.collectAsStateWithLifecycle()
                    PlayScreen(
                        savedGame = savedGame,
                        onResume = { navController.navigate(GameRoute(resume = true)) },
                        onStartGame = ::startGame,
                        onOpenEditor = { navController.navigate(EditorRoute()) },
                    )
                }
                composable<PuzzlesRoute> {
                    val viewModel = puzzlesHome()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    fun solve(mode: PuzzleMode, theme: String? = null, setId: Long = 0) =
                        navController.navigate(PuzzleRoute(mode.name, theme, setId))
                    PuzzlesScreen(
                        state = state,
                        difficulty = settings.puzzleDifficulty,
                        onDifficulty = { scope.launch { settingsRepository.update(settings.copy(puzzleDifficulty = it)) } },
                        onSolve = { solve(PuzzleMode.RATED) },
                        onThemes = { navController.navigate(PuzzleThemesRoute) },
                        onRepeat = { solve(PuzzleMode.REPEAT) },
                        onStreak = { solve(PuzzleMode.STREAK) },
                        onStorm = { solve(PuzzleMode.STORM) },
                        onSet = { solve(PuzzleMode.SET, setId = it) },
                        onSets = { navController.navigate(PuzzleSetsRoute) },
                    )
                }
                composable<PuzzleThemesRoute> {
                    val state by puzzlesHome().state.collectAsStateWithLifecycle()
                    PuzzleThemesScreen(
                        themes = state.themes,
                        onTheme = { navController.navigate(PuzzleRoute(PuzzleMode.RATED.name, theme = it)) },
                        onClose = { navController.popBackStack() },
                    )
                }
                composable<PuzzleSetsRoute> {
                    val viewModel = puzzlesHome()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    PuzzleSetsScreen(
                        state = state,
                        onImport = viewModel::importFile,
                        onDismissOutcome = viewModel::dismissImportOutcome,
                        onOpen = { navController.navigate(PuzzleRoute(PuzzleMode.SET.name, setId = it)) },
                        onDelete = viewModel::deleteSet,
                        onClose = { navController.popBackStack() },
                    )
                }
                composable<PuzzleRoute> { entry ->
                    val route = entry.toRoute<PuzzleRoute>()
                    val mode = PuzzleMode.entries.firstOrNull { it.name == route.mode } ?: PuzzleMode.RATED
                    val viewModel = viewModel {
                        PuzzleViewModel(
                            mode = mode,
                            theme = route.theme,
                            setId = route.setId,
                            library = { container.puzzleLibrary.await() },
                            repository = container.puzzles,
                            difficulty = { settings.puzzleDifficulty },
                            launchEngine = container.launchStockfish,
                        )
                    }
                    var setName by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(route.setId) {
                        if (mode == PuzzleMode.SET) setName = container.puzzles.setName(route.setId)
                    }
                    val title = when (mode) {
                        PuzzleMode.RATED -> route.theme?.let { theme -> themeName(theme)?.let { stringResource(it) } ?: theme }
                            ?: stringResource(R.string.nav_puzzles)
                        PuzzleMode.REPEAT -> stringResource(R.string.puzzles_repeat)
                        PuzzleMode.SET -> setName.orEmpty()
                        PuzzleMode.STREAK -> stringResource(R.string.puzzles_streak)
                        PuzzleMode.STORM -> stringResource(R.string.puzzles_storm)
                    }
                    PuzzleScreen(
                        viewModel = viewModel,
                        title = title,
                        onClose = { navController.popBackStack() },
                        onAnalyse = {
                            viewModel.analysis()?.let { analysis ->
                                container.savedAnalysis.save(analysis)
                                openAnalysisBoard()
                            }
                        },
                    )
                }
                composable<LearnRoute> {
                    val viewModel = learnHome()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    LearnScreen(
                        state = state,
                        onReview = { navController.navigate(OpeningTrainerRoute()) },
                        onExplorer = { navController.navigate(OpeningExplorerRoute()) },
                        onCourse = { navController.navigate(CourseRoute(it)) },
                        onCatalog = { navController.navigate(CourseCatalogRoute) },
                        onImport = viewModel::importFile,
                        onConfirmImport = { name, side ->
                            viewModel.confirmImport(name, side) { id -> navController.navigate(CourseRoute(id)) }
                        },
                        onDismissImport = viewModel::dismissImport,
                    )
                }
                composable<CourseCatalogRoute> {
                    val state by learnHome().state.collectAsStateWithLifecycle()
                    CourseCatalogScreen(
                        state = state,
                        onCourse = { navController.navigate(CourseRoute(it)) },
                        onClose = { navController.popBackStack() },
                    )
                }
                composable<CourseRoute> { entry ->
                    val route = entry.toRoute<CourseRoute>()
                    val viewModel = learnHome()
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val summary = state.summary(route.id)
                    var playOpen by remember { mutableStateOf(false) }
                    CourseScreen(
                        summary = summary,
                        onLearn = { navController.navigate(OpeningTrainerRoute(route.id, learn = true)) },
                        onReview = { navController.navigate(OpeningTrainerRoute(route.id)) },
                        onPlay = { playOpen = true },
                        onOpenTree = {
                            summary?.let {
                                container.savedAnalysis.save(SavedAnalysis.of(it.repertoire.game, it.repertoire.tabiya, it.side == Side.WHITE))
                                openAnalysisBoard()
                            }
                        },
                        onLeave = { viewModel.leaveCourse(route.id) },
                        onDelete = {
                            viewModel.deleteRepertoire(route.id)
                            navController.popBackStack()
                        },
                        onClose = { navController.popBackStack() },
                    )
                    if (playOpen && summary != null) {
                        BotGameSetupSheet(
                            onDismiss = { playOpen = false },
                            onStart = {
                                playOpen = false
                                startGame(it)
                            },
                            opening = route.id,
                            humanSide = summary.side,
                        )
                    }
                }
                composable<OpeningTrainerRoute> { entry ->
                    val route = entry.toRoute<OpeningTrainerRoute>()
                    val viewModel = viewModel {
                        OpeningTrainerViewModel(
                            repertoireId = route.id,
                            learn = route.learn,
                            repository = container.openingRepository,
                            openings = { container.openings.await() },
                        )
                    }
                    val trainerState by viewModel.state.collectAsStateWithLifecycle()
                    val learnState by learnHome().state.collectAsStateWithLifecycle()
                    var playFen by remember { mutableStateOf<String?>(null) }
                    val repertoire = trainerState.repertoireId?.let { learnState.summary(it)?.repertoire }
                    val title = when {
                        route.id != null && repertoire != null -> repertoireName(repertoire)
                        else -> stringResource(R.string.learn_review_title)
                    }
                    OpeningTrainerScreen(
                        viewModel = viewModel,
                        title = title,
                        onClose = { navController.popBackStack() },
                        onAnalyse = {
                            viewModel.analysis()?.let { analysis ->
                                container.savedAnalysis.save(analysis)
                                openAnalysisBoard()
                            }
                        },
                        onPlayOn = { playFen = viewModel.currentFen() },
                    )
                    playFen?.let { fen ->
                        BotGameSetupSheet(
                            onDismiss = { playFen = null },
                            onStart = {
                                playFen = null
                                startGame(it)
                            },
                            startFen = fen,
                            humanSide = viewModel.side,
                        )
                    }
                }
                composable<OpeningExplorerRoute> { entry ->
                    val route = entry.toRoute<OpeningExplorerRoute>()
                    val viewModel = viewModel {
                        OpeningExplorerViewModel(
                            stats = { container.openingStats.await() },
                            openings = { container.openings.await() },
                            initialMoves = route.moves,
                        )
                    }
                    var playOpen by remember { mutableStateOf(false) }
                    OpeningExplorerScreen(
                        viewModel = viewModel,
                        onClose = { navController.popBackStack() },
                        onAnalyse = {
                            container.savedAnalysis.save(viewModel.analysis())
                            openAnalysisBoard()
                        },
                        onPlay = { playOpen = true },
                    )
                    if (playOpen) {
                        val fen = viewModel.currentFen()
                        BotGameSetupSheet(
                            onDismiss = { playOpen = false },
                            onStart = {
                                playOpen = false
                                startGame(it)
                            },
                            startFen = fen.takeUnless { it == Position.START_FEN },
                        )
                    }
                }
                composable<AnalysisRoute> {
                    val viewModel = viewModel { AnalysisHomeViewModel(container.savedAnalysis, container::openDocument) }
                    LaunchedEffect(incoming) {
                        when (val received = incoming) {
                            is Incoming.Text -> viewModel.openText(received.text)
                            is Incoming.Document -> viewModel.openDocument(received.uri)
                            null -> return@LaunchedEffect
                        }
                        container.incoming.value = null
                    }
                    AnalysisHomeScreen(
                        viewModel = viewModel,
                        onOpenBoard = { openAnalysisBoard() },
                        onOpenEditor = { navController.navigate(EditorRoute()) },
                    )
                }
                composable<AnalysisBoardRoute> { entry ->
                    val route = entry.toRoute<AnalysisBoardRoute>()
                    val mistakesSetName = stringResource(R.string.puzzle_mistakes_set_name)
                    val viewModel = viewModel {
                        AnalysisViewModel(
                            launchEngine = container.launchStockfish,
                            openings = { container.openings.await() },
                            store = container.savedAnalysis,
                            restored = container.savedAnalysis.current.value,
                            threads = container.analysisThreads,
                            maiaFile = container::maiaFile,
                        )
                    }
                    val openingStats by produceState<OpeningStats?>(null) { value = container.openingStats.await() }
                    AnalysisScreen(
                        viewModel = viewModel,
                        openingStats = openingStats,
                        onSettingsChange = { changed -> scope.launch { settingsRepository.update(changed) } },
                        onClose = { navController.popBackStack() },
                        onEditPosition = { fen -> navController.navigate(EditorRoute(fen)) },
                        onPlay = ::startGame,
                        onSaveMistakes = { mistakes -> container.puzzles.addMistakes(mistakes, mistakesSetName) },
                    )
                }
                composable<MoreRoute> { MoreScreen(onOpenSettings = { navController.navigate(SettingsRoute) }) }

                composable<GameRoute> { entry ->
                    val route = entry.toRoute<GameRoute>()
                    val viewModel = viewModel {
                        // Read once, when the game screen is first created.
                        val saved = if (route.resume) container.savedGame.current.value else null
                        val setup = if (saved != null) {
                            GameSetup(
                                startFen = saved.startFen,
                                chess960 = saved.chess960,
                                timeControl = if (saved.minutes > 0) TimeControl(saved.minutes, saved.incrementSeconds) else null,
                                faceToFace = saved.faceToFace,
                                bot = if (saved.botGame) {
                                    BotSetup(
                                        if (saved.humanIsWhite) Side.WHITE else Side.BLACK,
                                        saved.botElo.takeIf { it > 0 },
                                        botEngineOf(saved.botEngine),
                                        saved.opening,
                                    )
                                } else {
                                    null
                                },
                            )
                        } else {
                            GameSetup(
                                startFen = route.fen,
                                chess960 = route.chess960,
                                timeControl = if (route.minutes > 0) TimeControl(route.minutes, route.incrementSeconds) else null,
                                faceToFace = route.faceToFace,
                                bot = if (route.botGame) {
                                    BotSetup(
                                        if (route.humanIsWhite) Side.WHITE else Side.BLACK,
                                        route.botElo.takeIf { it > 0 },
                                        botEngineOf(route.botEngine),
                                        route.opening,
                                    )
                                } else {
                                    null
                                },
                            )
                        }
                        val opponent = setup.bot?.engine ?: BotEngine.STOCKFISH
                        GameViewModel(
                            setup = setup,
                            launchEngine = container.launcherFor(opponent),
                            // Advice always comes from Stockfish, whoever the opponent is.
                            launchAnalysisEngine = if (opponent == BotEngine.STOCKFISH) null else container.launchStockfish,
                            store = container.savedGame,
                            restored = saved,
                            openingBook = {
                                val bot = setup.bot
                                if (bot == null) {
                                    BotBook.NONE
                                } else {
                                    val repertoire = bot.opening
                                        ?.takeUnless { it.startsWith(BotOpenings.LINE_PREFIX) }
                                        ?.let { container.openingRepository.repertoire(it) }
                                    BotOpenings.bookFor(bot, container.openingStats.await(), repertoire, container.openings.await())
                                }
                            },
                        )
                    }
                    val you = stringResource(R.string.player_you)
                    GameScreen(
                        viewModel,
                        onClose = { navController.popBackStack() },
                        onAnalyse = {
                            val game = viewModel.gameForAnalysis(you)
                            val whiteAtBottom = viewModel.state.value.orientation == Side.WHITE
                            container.savedAnalysis.save(SavedAnalysis.of(game, game.root, whiteAtBottom))
                            openAnalysisBoard(review = true)
                        },
                    )
                }
                composable<EditorRoute> { entry ->
                    val route = entry.toRoute<EditorRoute>()
                    EditorScreen(
                        onClose = { navController.popBackStack() },
                        onPlay = ::startGame,
                        viewModel = viewModel { EditorViewModel(route.fen) },
                        onAnalyse = ::analysePosition,
                    )
                }
                composable<SettingsRoute> {
                    SettingsScreen(
                        settings = settings,
                        onChange = { changed -> scope.launch { settingsRepository.update(changed) } },
                        onClose = { navController.popBackStack() },
                        onOpenDownloads = { navController.navigate(DownloadsRoute) },
                    )
                }
                composable<DownloadsRoute> {
                    DownloadsScreen(
                        viewModel = viewModel { DownloadsViewModel(container.downloads, container::openStream) },
                        settings = settings,
                        onChange = { changed -> scope.launch { settingsRepository.update(changed) } },
                        onClose = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

/** The engine stored under [name]; anything unknown falls back to Stockfish. */
private fun botEngineOf(name: String): BotEngine = BotEngine.entries.firstOrNull { it.name == name } ?: BotEngine.STOCKFISH
