package io.github.wizard302.chesswise.feature.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.wizard302.chesswise.audio.Sound
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.NamedLine
import io.github.wizard302.chesswise.core.chess.Opening
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.parseSan
import io.github.wizard302.chesswise.core.chess.parseUci
import io.github.wizard302.chesswise.core.chess.toSan
import io.github.wizard302.chesswise.core.openings.MoveStats
import io.github.wizard302.chesswise.core.openings.OpeningStats
import io.github.wizard302.chesswise.data.SavedAnalysis
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A move of the explorer with its statistics and its name in SAN. */
data class ExplorerMove(val san: String, val stats: MoveStats)

data class ExplorerUiState(
    val loading: Boolean = true,
    val position: Position = Position.START,
    val lastMove: Move? = null,
    val orientation: Side = Side.WHITE,
    /** Moves from the start to here, in SAN, for the move list above the board. */
    val path: List<String> = emptyList(),
    val opening: Opening? = null,
    val moves: List<ExplorerMove> = emptyList(),
    /** Games that reached this position, as far as the statistics know. */
    val games: Int = 0,
    /** Games the statistics were made from, for the empty state. */
    val totalGames: Long = 0,
    val query: String = "",
    val results: List<NamedLine> = emptyList(),
) {
    val canGoBack: Boolean get() = path.isNotEmpty()
}

/** The opening explorer: what real games played in each position, and the openings by name. */
class OpeningExplorerViewModel(
    private val stats: suspend () -> OpeningStats,
    private val openings: suspend () -> Openings,
    initialMoves: String = "",
) : ViewModel() {
    private val mutableState = MutableStateFlow(ExplorerUiState())
    val state: StateFlow<ExplorerUiState> = mutableState.asStateFlow()

    private val mutableSounds = MutableSharedFlow<Sound>(extraBufferCapacity = 8)
    val sounds: SharedFlow<Sound> = mutableSounds

    private var data: OpeningStats = OpeningStats.EMPTY
    private var names: Openings = Openings.EMPTY

    /** Moves from the start; [undone] keeps the moves taken back, for going forward again. */
    private val moves = ArrayList<Move>()
    private val undone = ArrayList<Move>()

    init {
        var position = Position.START
        for (uci in initialMoves.split(' ').filter { it.isNotEmpty() }) {
            val move = position.parseUci(uci) ?: break
            moves += move
            position = position.play(move)
        }
        viewModelScope.launch {
            data = stats()
            names = openings()
            publish()
        }
    }

    fun onMove(move: Move) {
        val position = currentPosition()
        if (!position.isLegal(move)) return
        if (undone.lastOrNull() == move) undone.removeAt(undone.size - 1) else undone.clear()
        moves += move
        val capture = !move.isCastling && (move.isEnPassant || position.pieceAt(move.to) != null)
        mutableSounds.tryEmit(if (capture) Sound.CAPTURE else Sound.MOVE)
        publish()
    }

    fun back() {
        if (moves.isEmpty()) return
        undone += moves.removeAt(moves.size - 1)
        publish()
    }

    fun forward() {
        val move = undone.lastOrNull() ?: return
        onMove(move)
    }

    fun toStart() {
        while (moves.isNotEmpty()) undone += moves.removeAt(moves.size - 1)
        publish()
    }

    fun flip() {
        mutableState.update { it.copy(orientation = it.orientation.opposite) }
    }

    fun search(query: String) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val results = if (words.isEmpty()) {
            emptyList()
        } else {
            names.lines.filter { line ->
                val text = "${line.opening.eco} ${line.opening.name}".lowercase()
                words.all { it in text }
            }.take(MAX_RESULTS)
        }
        mutableState.update { it.copy(query = query, results = results) }
    }

    /** Goes to the position of a named opening from the search. */
    fun open(line: NamedLine) {
        var position = Position.START
        val played = ArrayList<Move>()
        for (word in line.pgn.split(' ')) {
            if (word.isEmpty() || word.last() == '.') continue
            val move = position.parseSan(word) ?: return
            played += move
            position = position.play(move)
        }
        moves.clear()
        moves += played
        undone.clear()
        mutableState.update { it.copy(query = "", results = emptyList()) }
        publish()
    }

    private fun currentPosition(): Position = moves.fold(Position.START) { position, move -> position.play(move) }

    private fun publish() {
        val game = Game()
        var node = game.root
        for (move in moves) node = node.addMove(move)
        val position = node.position
        val stats = data[position]
        mutableState.update {
            it.copy(
                loading = false,
                position = position,
                lastMove = moves.lastOrNull(),
                path = node.pathFromRoot().map { step -> step.san!! },
                opening = names.classify(node),
                moves = stats.map { stat -> ExplorerMove(position.toSan(stat.move), stat) },
                games = stats.sumOf { stat -> stat.games },
                totalGames = data.totalGames,
            )
        }
    }

    /** The moves so far as a game, for the analysis board. */
    fun analysis(): SavedAnalysis {
        val game = Game()
        var node = game.root
        for (move in moves) node = node.addMove(move)
        return SavedAnalysis.of(game, node, state.value.orientation == Side.WHITE)
    }

    /** The moves so far in UCI, for keeping the place. */
    fun movesUci(): String = moves.joinToString(" ") { it.toUci() }

    /** The position on the board as FEN, for playing on against the computer. */
    fun currentFen(): String = currentPosition().toFen()

    private companion object {
        const val MAX_RESULTS = 60
    }
}
