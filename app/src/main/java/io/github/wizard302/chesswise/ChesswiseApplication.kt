package io.github.wizard302.chesswise

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.storage.StorageManager
import androidx.core.net.toUri
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.engine.UciEngine
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.puzzles.PuzzleLibrary
import io.github.wizard302.chesswise.data.ChesswiseDatabase
import io.github.wizard302.chesswise.data.openings.OpeningRepository
import io.github.wizard302.chesswise.data.puzzles.PuzzleRepository
import io.github.wizard302.chesswise.data.SavedAnalysisStore
import io.github.wizard302.chesswise.data.SavedGameStore
import io.github.wizard302.chesswise.data.downloads.Asset
import io.github.wizard302.chesswise.data.downloads.DownloadManager
import io.github.wizard302.chesswise.data.downloads.HttpFetcher
import io.github.wizard302.chesswise.data.openDocumentReader
import io.github.wizard302.chesswise.engines.cuckoo.CuckooChess
import io.github.wizard302.chesswise.engines.maia.Maia
import io.github.wizard302.chesswise.engines.stockfish.Stockfish
import io.github.wizard302.chesswise.feature.play.BotEngine
import io.github.wizard302.chesswise.settings.AppSettings
import io.github.wizard302.chesswise.settings.SettingsRepository
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.Reader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

/** App-wide objects, created once. The project wires dependencies by hand rather than with a framework. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Lives as long as the app; for work that must outlast a screen. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsRepository(context)

    /** The settings as they stand, for code that starts engines outside any screen. */
    private val currentSettings: StateFlow<AppSettings> = settings.settings.stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** Networks downloaded on request: the full Stockfish network and the Maia models. */
    val downloads = DownloadManager(
        directory = File(appContext.filesDir, "networks"),
        scope = scope,
        fetcher = HttpFetcher,
        freeSpace = ::allocatableBytes,
        // INTERNET is granted at install everywhere but GrapheneOS, where it is the "Network"
        // permission the user can withdraw, or which may not be granted on update.
        networkAllowed = { appContext.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_GRANTED },
    )

    /** Free space for [directory], counting cached data the system would clear to make room. */
    private fun allocatableBytes(directory: File): Long {
        val storage = appContext.getSystemService(StorageManager::class.java)
        return try {
            storage.getAllocatableBytes(storage.getUuidForPath(directory))
        } catch (_: IOException) {
            0L
        }
    }

    val savedGame = SavedGameStore(File(appContext.filesDir, "current_game.json"), scope)

    val savedAnalysis = SavedAnalysisStore(File(appContext.filesDir, "current_analysis.json"), scope)

    /** Opening names, read from the app's assets the first time they are needed. */
    val openings: Deferred<Openings> by lazy {
        scope.async(Dispatchers.IO) {
            try {
                appContext.assets.open(OPENINGS_ASSET).reader().use(Openings::read)
            } catch (_: IOException) {
                Openings.EMPTY
            }
        }
    }

    val database: ChesswiseDatabase by lazy { ChesswiseDatabase.open(appContext) }

    val puzzles: PuzzleRepository by lazy { PuzzleRepository(database) }

    /** The bundled puzzles, read from the app's assets the first time they are needed (about 10 MB in memory). */
    val puzzleLibrary: Deferred<PuzzleLibrary> by lazy {
        scope.async(Dispatchers.IO) {
            try {
                appContext.assets.open(PUZZLES_ASSET).use(PuzzleLibrary::read)
            } catch (_: IOException) {
                PuzzleLibrary.EMPTY
            } catch (_: IllegalArgumentException) {
                PuzzleLibrary.EMPTY
            }
        }
    }

    /** Move statistics of real games by position, read from the assets when first needed (a few MB in memory). */
    val openingStats: Deferred<OpeningStats> by lazy {
        scope.async(Dispatchers.IO) {
            try {
                appContext.assets.open(OPENING_STATS_ASSET).use(OpeningStats::read)
            } catch (_: IOException) {
                OpeningStats.EMPTY
            }
        }
    }

    /** The app's opening courses, read from the assets when first needed. */
    val courses: Deferred<List<Repertoire>> by lazy {
        scope.async(Dispatchers.IO) {
            try {
                Repertoire.readCourses(appContext.assets.open(COURSES_ASSET).reader().use { it.readText() })
            } catch (_: IOException) {
                emptyList()
            }
        }
    }

    val openingRepository: OpeningRepository by lazy { OpeningRepository(database, courses = { courses.await() }) }

    /** A game or position handed to the app by another one, waiting to be opened. */
    val incoming = MutableStateFlow<Incoming?>(null)

    /** Engine threads for analysis: half the cores, as the phone has other work too. */
    val analysisThreads: Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

    /** Opens a document chosen by the user or shared with the app, for reading as text. */
    fun openDocument(uri: String): Reader? = openDocumentReader(appContext, uri.toUri())

    /** The name of a document chosen by the user, if its provider gives one. */
    fun documentName(uri: String): String? = io.github.wizard302.chesswise.data.documentName(appContext, uri.toUri())

    /** Opens a file chosen by the user as raw bytes; null if it cannot be read. */
    fun openStream(uri: String): InputStream? = try {
        appContext.contentResolver.openInputStream(uri.toUri())
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    /**
     * Starts Stockfish, the engine used for analysis and as the stronger opponent: with its
     * full network if that has been downloaded and is wanted. The caller owns and closes it.
     */
    val launchStockfish: () -> UciEngine = {
        val network = downloads.file(Asset.STOCKFISH_NETWORK)
        if (network != null && currentSettings.value.fullStockfish) {
            Stockfish.launchFull(appContext, network)
        } else {
            Stockfish.launchLite(appContext)
        }
    }

    /** The Maia network to use: the chosen one, or else any that is on the device. */
    fun maiaFile(): File? {
        val chosen = Asset.MAIA.firstOrNull { it.name == currentSettings.value.maiaModel }
        return chosen?.let(downloads::file) ?: Asset.MAIA.firstNotNullOfOrNull(downloads::file)
    }

    /** Starts Maia as a UCI engine. Throws [IllegalStateException] if no network is on the device. */
    private fun launchMaia(): UciEngine = Maia.launch(checkNotNull(maiaFile()) { "No Maia network" }, analysisThreads)

    /** Starts the engine behind a computer opponent. */
    fun launcherFor(engine: BotEngine): () -> UciEngine = when (engine) {
        BotEngine.STOCKFISH -> launchStockfish
        BotEngine.CUCKOO -> CuckooChess::launch
        BotEngine.MAIA -> ::launchMaia
    }
}

/** Something another app asked this one to open: text, or a document by its content URI. */
sealed interface Incoming {
    data class Text(val text: String) : Incoming

    data class Document(val uri: String) : Incoming
}

private const val OPENINGS_ASSET = "openings.tsv"
private const val PUZZLES_ASSET = "puzzles.tsv"
private const val OPENING_STATS_ASSET = "opening_stats.bin"
private const val COURSES_ASSET = "courses.pgn"

class ChesswiseApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
