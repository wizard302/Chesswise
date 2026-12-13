package io.github.wizard302.chesswise.feature.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.openings.CardKey
import io.github.wizard302.chesswise.core.openings.CardState
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.RepertoireProgress
import io.github.wizard302.chesswise.core.openings.TrainingPlan
import io.github.wizard302.chesswise.data.openings.OpeningRepository
import io.github.wizard302.chesswise.feature.analysis.DocumentTooLargeException
import java.io.IOException
import java.io.Reader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A course or repertoire of one's own with how far the learner has got. */
data class RepertoireSummary(
    val repertoire: Repertoire,
    val started: Boolean,
    val progress: RepertoireProgress,
) {
    val id: String get() = repertoire.id
    val side: Side get() = repertoire.side

    /** The course id for the app's courses, null for one's own. */
    val courseId: String? get() = repertoire.id.removePrefix(Repertoire.COURSE_PREFIX).takeIf { repertoire.name == null }
}

/** A PGN read and waiting for a name and a side before it is kept. */
data class PendingImport(val game: Game, val name: String, val side: Side, val moves: Int)

sealed interface RepertoireImportProblem {
    /** No game from the usual starting position. */
    data object Empty : RepertoireImportProblem

    data object Unreadable : RepertoireImportProblem

    data object TooLarge : RepertoireImportProblem
}

data class LearnUiState(
    val loading: Boolean = true,
    /** All the app's courses, in the order of the course list. */
    val courses: List<RepertoireSummary> = emptyList(),
    /** One's own repertoires. */
    val own: List<RepertoireSummary> = emptyList(),
    /** Moves due now in everything one practises, each counted once. */
    val due: Int = 0,
    /** When the next move falls due, if none is due now. */
    val nextDueAt: Long? = null,
    val pendingImport: PendingImport? = null,
    val importProblem: RepertoireImportProblem? = null,
) {
    /** What the learner practises: courses taken up, then their own. */
    val mine: List<RepertoireSummary> get() = courses.filter { it.started } + own

    fun summary(id: String): RepertoireSummary? = courses.firstOrNull { it.id == id } ?: own.firstOrNull { it.id == id }
}

/** The Learn section: the courses, one's own repertoires and what is due. */
class LearnViewModel(
    private val repository: OpeningRepository,
    private val openDocument: (String) -> Reader?,
    private val documentName: (String) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LearnUiState())
    val state: StateFlow<LearnUiState> = mutableState.asStateFlow()

    init {
        // Due counts change with the time as well as with the cards.
        val minutes = flow {
            while (true) {
                emit(clock())
                delay(60_000)
            }
        }
        viewModelScope.launch {
            combine(repository.allCourses, repository.startedCourseIds, repository.userRepertoires, repository.states, minutes) {
                    courses, started, own, states, now ->
                summarize(courses, started, own, states, now)
            }.collect { summary -> mutableState.update { summary(it) } }
        }
    }

    private suspend fun summarize(
        courses: List<Repertoire>,
        started: Set<String>,
        own: List<Repertoire>,
        states: Map<CardKey, CardState>,
        now: Long,
    ): (LearnUiState) -> LearnUiState = withContext(Dispatchers.Default) {
        fun summary(repertoire: Repertoire, isStarted: Boolean) =
            RepertoireSummary(repertoire, isStarted, TrainingPlan(repertoire, states, now).progress)
        val courseSummaries = courses.map { summary(it, it.id in started) }
        val ownSummaries = own.map { summary(it, true) }
        // Count each move once, however many repertoires share it.
        val practised = courseSummaries.filter { it.started } + ownSummaries
        val cards = practised.flatMapTo(HashSet()) { it.repertoire.cards }.mapNotNull { states[it] }
        val due = cards.count { it.isDue(now) }
        val next = if (due > 0) null else cards.minOfOrNull { it.dueAt }
        val result: (LearnUiState) -> LearnUiState = {
            it.copy(loading = false, courses = courseSummaries, own = ownSummaries, due = due, nextDueAt = next)
        }
        result
    }

    fun startCourse(id: String) {
        viewModelScope.launch { repository.startCourse(id) }
    }

    fun leaveCourse(id: String) {
        viewModelScope.launch { repository.leaveCourse(id) }
    }

    fun deleteRepertoire(id: String) {
        viewModelScope.launch { repository.deleteRepertoire(id) }
    }

    /** Reads a PGN file; the learner then names it and chooses the side in [confirmImport]. */
    fun importFile(uri: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val text = openDocument(uri)?.use { it.readText() } ?: return@withContext RepertoireImportProblem.Unreadable
                    val game = OpeningRepository.treeOf(text) ?: return@withContext RepertoireImportProblem.Empty
                    val name = game.tags["Event"]?.takeIf { it.isNotBlank() && it != "?" }
                        ?: documentName(uri)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                        ?: ""
                    PendingImport(game, name, guessSide(game), countMoves(game.root))
                } catch (_: DocumentTooLargeException) {
                    RepertoireImportProblem.TooLarge
                } catch (_: IOException) {
                    RepertoireImportProblem.Unreadable
                }
            }
            mutableState.update {
                when (result) {
                    is PendingImport -> it.copy(pendingImport = result, importProblem = null)
                    is RepertoireImportProblem -> it.copy(pendingImport = null, importProblem = result)
                    else -> it
                }
            }
        }
    }

    /** Keeps the pending import; calls [onDone] with the new repertoire's id. */
    fun confirmImport(name: String, side: Side, onDone: (String) -> Unit) {
        val pending = state.value.pendingImport ?: return
        mutableState.update { it.copy(pendingImport = null) }
        viewModelScope.launch {
            val id = repository.importRepertoire(name.trim().ifEmpty { pending.name }, side, pending.game)
            onDone(id)
        }
    }

    fun dismissImport() {
        mutableState.update { it.copy(pendingImport = null, importProblem = null) }
    }

    private companion object {
        /** The side to learn: the one with fewer alternatives of its own, as a repertoire answers each try once. */
        fun guessSide(game: Game): Side {
            var white = 0
            var black = 0
            fun walk(node: GameNode) {
                if (node.children.size > 1) {
                    if (node.position.sideToMove == Side.WHITE) white++ else black++
                }
                node.children.forEach(::walk)
            }
            walk(game.root)
            return if (white <= black) Side.WHITE else Side.BLACK
        }

        fun countMoves(node: GameNode): Int = node.children.sumOf { 1 + countMoves(it) }
    }
}
