package io.github.wizard302.chesswise.feature.puzzles

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.wizard302.chesswise.audio.Sound
import io.github.wizard302.chesswise.core.analysis.winPercent
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.Square
import io.github.wizard302.chesswise.core.engine.EngineException
import io.github.wizard302.chesswise.core.engine.EnginePosition
import io.github.wizard302.chesswise.core.engine.Score
import io.github.wizard302.chesswise.core.engine.SearchLimits
import io.github.wizard302.chesswise.core.engine.SearchUpdate
import io.github.wizard302.chesswise.core.engine.UciEngine
import io.github.wizard302.chesswise.core.puzzles.Glicko
import io.github.wizard302.chesswise.core.puzzles.Puzzle
import io.github.wizard302.chesswise.core.puzzles.PuzzleAttempt
import io.github.wizard302.chesswise.core.puzzles.PuzzleLibrary
import io.github.wizard302.chesswise.core.puzzles.StormRun
import io.github.wizard302.chesswise.core.puzzles.StreakRun
import io.github.wizard302.chesswise.core.puzzles.Verdict
import io.github.wizard302.chesswise.data.SavedAnalysis
import io.github.wizard302.chesswise.data.puzzles.PuzzleRepository
import io.github.wizard302.chesswise.settings.PuzzleDifficulty
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The ways of doing puzzles. */
enum class PuzzleMode {
    /** Puzzles near the player's rating, which they change; optionally of one theme. */
    RATED,

    /** Bundled puzzles failed earlier and not solved since. */
    REPEAT,

    /** One of the player's own sets. */
    SET,

    /** Ever harder puzzles until the first mistake. */
    STREAK,

    /** As many puzzles as possible in three minutes. */
    STORM,
}

enum class PuzzleStatus {
    LOADING,

    /** The solver is to move. */
    SOLVING,

    /** A wrong move was just played and taken back; the solver may try again. */
    WRONG,

    /** An engine is judging a move that differs from the solution. */
    CHECKING,

    /** The last move has been found (cleanly or not: see [PuzzleUiState.failed]). */
    SOLVED,

    /** The solution has been shown. */
    SHOWN,

    /** No puzzle left to set. */
    EMPTY,

    /** A streak or storm has ended. */
    RUN_OVER,
}

/** A mark on the square a move landed on: right or wrong. */
data class MoveFeedback(val square: Square, val right: Boolean)

/** How a streak or a storm went. */
data class RunResult(val score: Int, val best: Int, val newRecord: Boolean, val mistakes: Int = 0, val bestCombo: Int = 0)

data class PuzzleUiState(
    val mode: PuzzleMode,
    val theme: String? = null,
    val status: PuzzleStatus = PuzzleStatus.LOADING,
    val position: Position = Position.START,
    val lastMove: Move? = null,
    val orientation: Side = Side.WHITE,
    val canMove: Boolean = false,
    /** The solver's move due now and how many there are: "move 1 of 3". */
    val moveNumber: Int = 1,
    val totalMoves: Int = 1,
    /** A mistake was made or help taken: the puzzle no longer counts as solved. */
    val failed: Boolean = false,
    val hintSquare: Square? = null,
    val hintMove: Move? = null,
    val feedback: MoveFeedback? = null,
    val puzzleId: String? = null,
    val puzzleRating: Int? = null,
    val themes: List<String> = emptyList(),
    /** Where a puzzle of one's own comes from. */
    val source: String? = null,
    val rating: Glicko? = null,
    /** How the last rated puzzle changed the rating. */
    val ratingDelta: Int? = null,
    /** Position in the set, from 1, and the puzzles left to go through. */
    val setPosition: Int = 0,
    val setSize: Int = 0,
    val streakScore: Int = 0,
    val skipAvailable: Boolean = false,
    val stormMillis: Long = StormRun.DURATION_MILLIS,
    val stormScore: Int = 0,
    val stormCombo: Int = 0,
    val stormStarted: Boolean = false,
    val run: RunResult? = null,
) {
    val done: Boolean get() = status == PuzzleStatus.SOLVED || status == PuzzleStatus.SHOWN

    /** Help is offered in the modes that are not races. */
    val helpAllowed: Boolean get() = mode != PuzzleMode.STREAK && mode != PuzzleMode.STORM
}

/** Pauses that let the moves be followed. */
data class PuzzleTiming(
    val setupMillis: Long = 500,
    val replyMillis: Long = 450,
    val wrongMillis: Long = 600,
    val stormNextMillis: Long = 250,
    val streakNextMillis: Long = 700,
    val tickMillis: Long = 100,
)

class PuzzleViewModel(
    private val mode: PuzzleMode,
    private val theme: String?,
    private val setId: Long,
    private val library: suspend () -> PuzzleLibrary,
    private val repository: PuzzleRepository,
    private val difficulty: () -> PuzzleDifficulty,
    private val launchEngine: () -> UciEngine,
    private val random: Random = Random.Default,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val timing: PuzzleTiming = PuzzleTiming(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(PuzzleUiState(mode, theme))
    val state: StateFlow<PuzzleUiState> = mutableState.asStateFlow()

    private val mutableSounds = MutableSharedFlow<Sound>(extraBufferCapacity = 4)
    val sounds: SharedFlow<Sound> = mutableSounds

    private var puzzles: PuzzleLibrary = PuzzleLibrary.EMPTY
    private var puzzle: Puzzle? = null
    private var source: String? = null
    private var attempt: PuzzleAttempt? = null

    /** The result has been recorded (for rated puzzles, the rating has changed). */
    private var recorded = false
    private var hintStage = 0

    /** Bundled puzzles already met, so that none is set twice. */
    private val seen = HashSet<String>()
    private val queue = ArrayDeque<String>()
    private val setQueue = ArrayDeque<Long>()
    private var streak: StreakRun? = if (mode == PuzzleMode.STREAK) StreakRun() else null
    private var storm: StormRun? = if (mode == PuzzleMode.STORM) StormRun() else null

    private var step: Job? = null
    private var ticker: Job? = null
    private var engine: UciEngine? = null

    init {
        viewModelScope.launch {
            puzzles = library()
            when (mode) {
                PuzzleMode.RATED -> seen += repository.playedKeys()
                PuzzleMode.REPEAT -> queue += repository.repeatQueue()
                PuzzleMode.SET -> setQueue += repository.setQueue(setId)
                PuzzleMode.STREAK, PuzzleMode.STORM -> {}
            }
            mutableState.update { it.copy(setSize = setQueue.size) }
            loadNext()
        }
        viewModelScope.launch {
            repository.rating.collect { rating -> mutableState.update { it.copy(rating = rating) } }
        }
    }

    // --- Setting puzzles ---

    /** Sets the next puzzle. */
    fun next() {
        if (state.value.status == PuzzleStatus.RUN_OVER) return
        loadNext()
    }

    private fun loadNext() {
        step?.cancel()
        step = viewModelScope.launch {
            val found = withContext(Dispatchers.Default) { pickNext() }
            if (found == null) {
                mutableState.update { it.copy(status = PuzzleStatus.EMPTY, canMove = false) }
                return@launch
            }
            recorded = false
            show(found.first, found.second)
        }
    }

    /** The next puzzle of this mode and where it comes from, or null if there is none. */
    private suspend fun pickNext(): Pair<Puzzle, String?>? {
        fun fresh(index: Int) = puzzles.id(index) !in seen
        fun bundled(index: Int?): Pair<Puzzle, String?>? {
            if (index == null) return null
            seen += puzzles.id(index)
            return puzzles.puzzle(index) to null
        }
        return when (mode) {
            PuzzleMode.RATED -> {
                val rating = repository.rating.first().rating.roundToInt() + difficulty().offset
                val themeIndex = theme?.let { puzzles.themeIndex(it) ?: return null }
                bundled(puzzles.pick(rating, random, themeIndex, accept = ::fresh))
            }
            PuzzleMode.REPEAT -> {
                while (queue.isNotEmpty()) {
                    val index = puzzles.indexOf(queue.removeFirst()) ?: continue
                    return bundled(index)
                }
                null
            }
            PuzzleMode.SET -> {
                while (setQueue.isNotEmpty()) {
                    val found = repository.setPuzzle(setQueue.removeFirst()) ?: continue
                    mutableState.update { it.copy(setPosition = it.setPosition + 1) }
                    return found.puzzle to found.source
                }
                null
            }
            PuzzleMode.STREAK -> {
                val run = streak ?: return null
                bundled(puzzles.pick(run.nextRating(), random, accept = ::fresh))?.also { run.onSet() }
            }
            PuzzleMode.STORM -> {
                val run = storm ?: return null
                bundled(puzzles.pick(run.nextRating(), random, maxSolverMoves = StormRun.MAX_SOLVER_MOVES, accept = ::fresh))
                    ?.also { run.onSet() }
            }
        }
    }

    /** Shows [next] before the opponent's move, then plays that move. */
    private suspend fun show(next: Puzzle, from: String?) {
        puzzle = next
        source = from
        hintStage = 0
        val fresh = PuzzleAttempt(next)
        attempt = fresh
        mutableState.update {
            it.copy(
                status = PuzzleStatus.SOLVING,
                position = next.start,
                lastMove = null,
                orientation = next.solver,
                canMove = next.setupMove == null,
                moveNumber = 1,
                totalMoves = next.solverMoves,
                failed = false,
                hintSquare = null,
                hintMove = null,
                feedback = null,
                puzzleId = next.id,
                puzzleRating = next.rating,
                themes = next.themes,
                source = from,
                ratingDelta = null,
                streakScore = streak?.solved ?: 0,
                skipAvailable = streak?.skipUsed == false,
            )
        }
        val setup = next.setupMove ?: return
        delay(if (mode == PuzzleMode.STORM) timing.stormNextMillis else timing.setupMillis)
        sound(next.start, setup)
        mutableState.update { it.copy(position = next.position, lastMove = setup, canMove = true) }
    }

    /** Starts the same puzzle over; it is not recorded again. */
    fun retry() {
        val current = puzzle ?: return
        if (!state.value.done) return
        step?.cancel()
        step = viewModelScope.launch {
            recorded = true
            show(current, source)
        }
    }

    // --- Moves ---

    fun onMove(move: Move) {
        val now = state.value
        val current = attempt ?: return
        if (!now.canMove || current.solved || !now.position.isLegal(move)) return
        val before = current.position
        storm?.let { run ->
            if (!run.started) {
                run.start(clock())
                startTicker()
            }
        }
        sound(before, move)
        when (val verdict = current.judge(move)) {
            is Verdict.Correct -> {
                storm?.onRightMove()
                hintStage = 0
                mutableState.update {
                    it.copy(
                        position = before.play(move),
                        lastMove = move,
                        canMove = false,
                        status = PuzzleStatus.SOLVING,
                        feedback = MoveFeedback(move.to, right = true),
                        hintSquare = null,
                        hintMove = null,
                    ).withStorm()
                }
                step = viewModelScope.launch {
                    delay(timing.replyMillis)
                    sound(before.play(move), verdict.reply)
                    mutableState.update {
                        it.copy(
                            position = current.position,
                            lastMove = verdict.reply,
                            canMove = true,
                            moveNumber = current.moveNumber,
                            feedback = null,
                        )
                    }
                }
            }
            Verdict.Solved -> {
                storm?.onRightMove()
                solved(move)
            }
            Verdict.Wrong -> wrong(before, move)
            Verdict.Unsure -> check(before, move)
        }
    }

    private fun solved(move: Move) {
        val current = attempt ?: return
        val now = current.puzzle
        mutableState.update {
            it.copy(
                position = current.position,
                lastMove = move,
                canMove = false,
                status = PuzzleStatus.SOLVED,
                failed = current.failed,
                feedback = MoveFeedback(move.to, right = true),
                hintSquare = null,
                hintMove = null,
            ).withStorm()
        }
        when (mode) {
            PuzzleMode.STORM -> {
                storm?.onSolved()
                mutableState.update { it.withStorm() }
                step = viewModelScope.launch {
                    delay(timing.stormNextMillis)
                    if (storm?.isOver(clock()) == false) loadNext()
                }
            }
            PuzzleMode.STREAK -> {
                streak?.onSolved()
                mutableState.update { it.copy(streakScore = streak?.solved ?: 0) }
                step = viewModelScope.launch {
                    delay(timing.streakNextMillis)
                    loadNext()
                }
            }
            else -> record(now, solved = !current.failed)
        }
    }

    private fun wrong(before: Position, move: Move) {
        val current = attempt ?: return
        when (mode) {
            PuzzleMode.STORM -> {
                storm?.onMistake()
                mutableState.update {
                    it.copy(
                        position = before.play(move),
                        lastMove = move,
                        canMove = false,
                        feedback = MoveFeedback(move.to, right = false),
                    ).withStorm()
                }
                step = viewModelScope.launch {
                    delay(timing.stormNextMillis)
                    if (storm?.isOver(clock()) == false) loadNext() else endRun()
                }
                return
            }
            PuzzleMode.STREAK -> {
                streak?.onMistake()
                mutableState.update {
                    it.copy(
                        position = before,
                        failed = true,
                        canMove = false,
                        feedback = null,
                    )
                }
                endRun()
                return
            }
            PuzzleMode.RATED -> if (!recorded) record(current.puzzle, solved = false)
            else -> {}
        }
        mutableState.update {
            it.copy(
                position = before.play(move),
                lastMove = move,
                canMove = false,
                failed = true,
                status = PuzzleStatus.WRONG,
                feedback = MoveFeedback(move.to, right = false),
            )
        }
        step = viewModelScope.launch {
            delay(timing.wrongMillis)
            mutableState.update {
                it.copy(position = before, lastMove = previousMove(current), canMove = true, feedback = null)
            }
        }
    }

    /** The move that led to the position the solver faces now. */
    private fun previousMove(current: PuzzleAttempt): Move? =
        if (current.ply > 0) current.puzzle.solution[current.ply - 1] else current.puzzle.setupMove

    /** Has an engine judge a move that is not the solution's, in a puzzle from one's game. */
    private fun check(before: Position, move: Move) {
        val current = attempt ?: return
        val now = current.puzzle
        mutableState.update {
            it.copy(position = before.play(move), lastMove = move, canMove = false, status = PuzzleStatus.CHECKING)
        }
        step = viewModelScope.launch {
            val good = try {
                withContext(Dispatchers.IO) {
                    val running = engine ?: launchEngine().also { engine = it }
                    val after = EnginePosition(now.start, now.allMoves.take(listOfNotNull(now.setupMove).size + current.ply) + move)
                    var score: Score? = null
                    running.search(after, SearchLimits(moveTimeMillis = CHECK_MILLIS)).collect { update ->
                        if (update is SearchUpdate.Info) score = update.line.score.forWhite(after.current.sideToMove)
                    }
                    val found = score
                    found != null && now.bestWinPercent!! - winPercent(found, now.solver) <= GOOD_ENOUGH_LOSS
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: EngineException) {
                false
            } catch (_: java.io.IOException) {
                false
            } catch (_: IllegalStateException) {
                false
            }
            if (good) {
                current.accept()
                solved(move)
            } else {
                current.reject()
                wrong(before, move)
            }
        }
    }

    // --- Help ---

    /** First the piece to move, then the move itself. The puzzle no longer counts as solved. */
    fun hint() {
        val now = state.value
        val current = attempt ?: return
        if (!now.helpAllowed || !now.canMove || current.solved) return
        current.giveUp()
        if (mode == PuzzleMode.RATED && !recorded) record(current.puzzle, solved = false)
        val expected = current.expected
        hintStage++
        mutableState.update {
            it.copy(
                failed = true,
                hintSquare = expected.from,
                hintMove = if (hintStage >= 2) expected else null,
            )
        }
    }

    /** Plays the rest of the solution. */
    fun showSolution() {
        val now = state.value
        val current = attempt ?: return
        if (!now.helpAllowed && now.status != PuzzleStatus.RUN_OVER) return
        if (current.solved || now.status == PuzzleStatus.CHECKING) return
        current.giveUp()
        if (mode == PuzzleMode.RATED && !recorded) record(current.puzzle, solved = false)
        step?.cancel()
        step = viewModelScope.launch {
            mutableState.update {
                it.copy(position = current.position, canMove = false, failed = true, hintSquare = null, hintMove = null, feedback = null)
            }
            while (!current.solved) {
                val before = current.position
                val move = current.expected
                val verdict = current.playExpected()
                sound(before, move)
                mutableState.update { it.copy(position = before.play(move), lastMove = move) }
                if (verdict is Verdict.Correct) {
                    delay(timing.replyMillis)
                    sound(before.play(move), verdict.reply)
                    mutableState.update { it.copy(position = current.position, lastMove = verdict.reply, moveNumber = current.moveNumber) }
                    delay(timing.replyMillis)
                }
            }
            if (mode != PuzzleMode.STREAK) {
                mutableState.update { it.copy(status = PuzzleStatus.SHOWN) }
                if (mode != PuzzleMode.RATED && mode != PuzzleMode.STORM) record(current.puzzle, solved = false)
            }
        }
    }

    /** Skips the current puzzle of a streak, once per streak. */
    fun skip() {
        val run = streak ?: return
        if (state.value.status != PuzzleStatus.SOLVING || !run.skip()) return
        loadNext()
    }

    // --- Results ---

    private fun record(solvedPuzzle: Puzzle, solved: Boolean) {
        if (recorded) return
        recorded = true
        val key = solvedPuzzle.id
        viewModelScope.launch {
            when (mode) {
                PuzzleMode.RATED -> {
                    val change = repository.recordRated(key, solvedPuzzle.rating ?: return@launch, solved, mode.name)
                    mutableState.update { it.copy(ratingDelta = change.delta) }
                }
                PuzzleMode.REPEAT, PuzzleMode.SET -> repository.recordPlayed(key, solved, mode.name, solvedPuzzle.rating)
                PuzzleMode.STREAK, PuzzleMode.STORM -> {}
            }
        }
    }

    private fun endRun() {
        // The clock and a mistake can both end a storm at the same moment.
        if (state.value.status == PuzzleStatus.RUN_OVER) return
        ticker?.cancel()
        val score = streak?.solved ?: storm?.solved ?: return
        mutableState.update { it.copy(status = PuzzleStatus.RUN_OVER, canMove = false).withStorm() }
        viewModelScope.launch {
            val previous = repository.bestRun(mode.name).first() ?: 0
            if (score > 0) repository.recordRun(mode.name, score)
            mutableState.update {
                it.copy(
                    run = RunResult(
                        score = score,
                        best = maxOf(previous, score),
                        newRecord = score > previous,
                        mistakes = storm?.mistakes ?: 0,
                        bestCombo = storm?.bestCombo ?: 0,
                    ),
                )
            }
        }
    }

    /** Starts a new streak or storm. */
    fun newRun() {
        if (mode != PuzzleMode.STREAK && mode != PuzzleMode.STORM) return
        step?.cancel()
        ticker?.cancel()
        seen.clear()
        streak = if (mode == PuzzleMode.STREAK) StreakRun() else null
        storm = if (mode == PuzzleMode.STORM) StormRun() else null
        mutableState.update { it.copy(run = null, streakScore = 0).withStorm() }
        loadNext()
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (true) {
                delay(timing.tickMillis)
                val run = storm ?: return@launch
                if (run.isOver(clock())) {
                    step?.cancel()
                    endRun()
                    return@launch
                }
                mutableState.update { it.withStorm() }
            }
        }
    }

    private fun PuzzleUiState.withStorm(): PuzzleUiState {
        val run = storm ?: return this
        return copy(stormMillis = run.timeLeft(clock()), stormScore = run.solved, stormCombo = run.combo, stormStarted = run.started)
    }

    private fun sound(position: Position, move: Move) {
        val capture = !move.isCastling && (move.isEnPassant || position.pieceAt(move.to) != null)
        mutableSounds.tryEmit(if (capture) Sound.CAPTURE else Sound.MOVE)
    }

    // --- Elsewhere ---

    /** The puzzle as a game for the analysis board, at the position the solver faced. */
    fun analysis(): SavedAnalysis? {
        val current = puzzle ?: return null
        val game = Game(current.start)
        if (current.rating != null && !current.id.startsWith("s")) {
            game.tags["Event"] = "Lichess puzzle ${current.id}"
            game.tags["Site"] = "https://lichess.org/training/${current.id}"
        }
        var node = game.root
        var faced = node
        for (move in current.allMoves) {
            node = node.addMove(move)
            if (node.ply == listOfNotNull(current.setupMove).size) faced = node
        }
        return SavedAnalysis.of(game, faced, whiteAtBottom = current.solver == Side.WHITE)
    }

    override fun onCleared() {
        engine?.close()
        engine = null
    }

    companion object {
        /** How long the engine looks at a move in a puzzle from one's game. */
        private const val CHECK_MILLIS = 600L

        /** Such a move counts if it loses no more than this (percentage points) against the best one. */
        private const val GOOD_ENOUGH_LOSS = 5.0
    }
}
