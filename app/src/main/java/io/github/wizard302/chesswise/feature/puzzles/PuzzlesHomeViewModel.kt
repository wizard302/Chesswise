package io.github.wizard302.chesswise.feature.puzzles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.wizard302.chesswise.core.puzzles.Glicko
import io.github.wizard302.chesswise.core.puzzles.PuzzleImport
import io.github.wizard302.chesswise.core.puzzles.PuzzleLibrary
import io.github.wizard302.chesswise.data.puzzles.PuzzleRepository
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetKind
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetSummary
import io.github.wizard302.chesswise.feature.analysis.DocumentTooLargeException
import java.io.IOException
import java.io.Reader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A theme with how many bundled puzzles have it. */
data class ThemeCount(val theme: String, val count: Int)

/** What came of importing a file. */
sealed interface ImportOutcome {
    data class Imported(val name: String, val count: Int, val skipped: Int, val truncated: Boolean) : ImportOutcome

    /** The file held no puzzle that could be read. */
    data object Empty : ImportOutcome

    data object Unreadable : ImportOutcome

    data object TooLarge : ImportOutcome
}

data class PuzzlesHomeUiState(
    val rating: Glicko = Glicko(),
    /** The latest rated results, oldest first: true when solved. */
    val recent: List<Boolean> = emptyList(),
    val repeatCount: Int = 0,
    val bestStreak: Int? = null,
    val bestStorm: Int? = null,
    val sets: List<PuzzleSetSummary> = emptyList(),
    val themes: List<ThemeCount> = emptyList(),
    val importing: Boolean = false,
    val importOutcome: ImportOutcome? = null,
) {
    val mistakes: PuzzleSetSummary? get() = sets.firstOrNull { it.kind == PuzzleSetKind.MISTAKES.name }
    val imported: List<PuzzleSetSummary> get() = sets.filter { it.kind == PuzzleSetKind.IMPORTED.name }
}

/** The Puzzles section: the rating, the modes, the themes and the player's own sets. */
class PuzzlesHomeViewModel(
    private val repository: PuzzleRepository,
    private val library: suspend () -> PuzzleLibrary,
    private val openDocument: (String) -> Reader?,
    private val documentName: (String) -> String?,
) : ViewModel() {
    private val mutableState = MutableStateFlow(PuzzlesHomeUiState())
    val state: StateFlow<PuzzlesHomeUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.rating,
                repository.recentRated(),
                repository.repeatCount,
                repository.bestRun(PuzzleMode.STREAK.name),
                repository.bestRun(PuzzleMode.STORM.name),
            ) { rating, recent, repeat, streak, storm ->
                mutableState.update {
                    it.copy(
                        rating = rating,
                        recent = recent.reversed().map { attempt -> attempt.solved },
                        repeatCount = repeat,
                        bestStreak = streak,
                        bestStorm = storm,
                    )
                }
            }.collect {}
        }
        viewModelScope.launch {
            repository.sets.collect { sets -> mutableState.update { it.copy(sets = sets) } }
        }
        viewModelScope.launch {
            val puzzles = library()
            val themes = withContext(Dispatchers.Default) {
                puzzles.themes.mapIndexed { index, theme -> ThemeCount(theme, puzzles.themeCounts[index]) }
            }
            mutableState.update { it.copy(themes = themes) }
        }
    }

    /** Reads a PGN or CSV file and keeps its puzzles as a new set. */
    fun importFile(uri: String) {
        if (state.value.importing) return
        mutableState.update { it.copy(importing = true, importOutcome = null) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    val read = openDocument(uri)?.use(PuzzleImport::read) ?: return@withContext ImportOutcome.Unreadable
                    if (read.puzzles.isEmpty()) return@withContext ImportOutcome.Empty
                    val name = documentName(uri)?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: DEFAULT_SET_NAME
                    repository.importSet(name, read.puzzles)
                    ImportOutcome.Imported(name, read.puzzles.size, read.skipped, read.truncated)
                } catch (_: DocumentTooLargeException) {
                    ImportOutcome.TooLarge
                } catch (_: IOException) {
                    ImportOutcome.Unreadable
                }
            }
            mutableState.update { it.copy(importing = false, importOutcome = outcome) }
        }
    }

    fun dismissImportOutcome() {
        mutableState.update { it.copy(importOutcome = null) }
    }

    fun deleteSet(id: Long) {
        viewModelScope.launch { repository.deleteSet(id) }
    }

    private companion object {
        const val DEFAULT_SET_NAME = "Puzzles"
    }
}
