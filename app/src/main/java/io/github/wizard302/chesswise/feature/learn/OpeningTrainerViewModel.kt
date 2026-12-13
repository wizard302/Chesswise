package io.github.wizard302.chesswise.feature.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.wizard302.chesswise.audio.Sound
import io.github.wizard302.chesswise.core.chess.Game
import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Move
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.chess.Position
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.chess.Square
import io.github.wizard302.chesswise.core.openings.AnswerResult
import io.github.wizard302.chesswise.core.openings.CardKey
import io.github.wizard302.chesswise.core.openings.CardState
import io.github.wizard302.chesswise.core.openings.DrillMode
import io.github.wizard302.chesswise.core.openings.DrillStep
import io.github.wizard302.chesswise.core.openings.Line
import io.github.wizard302.chesswise.core.openings.LineDrill
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.openings.TrainingPlan
import io.github.wizard302.chesswise.data.SavedAnalysis
import io.github.wizard302.chesswise.data.openings.OpeningRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class TrainerStatus {
    LOADING,

    /** The app is playing moves by itself. */
    PLAYING,

    /** A new move is shown, to be copied. */
    SHOWING,

    /** The learner is to find the move. */
    ASKING,

    /** The learner played a wrong move; the answer is on the board, to be played. */
    WRONG,

    /** The learner played a move from another line or course; they may try again. */
    ALTERNATIVE,

    /** The line is over. */
    LINE_DONE,

    /** Nothing left: every line learned, or nothing due. */
    NOTHING_LEFT,
}

/** A mark on the square a move landed on. */
data class TrainerFeedback(val square: Square, val right: Boolean)

data class TrainerUiState(
    val learn: Boolean,
    val status: TrainerStatus = TrainerStatus.LOADING,
    val position: Position = Position.START,
    val lastMove: Move? = null,
    val orientation: Side = Side.WHITE,
    /** The move to show as an arrow: a new move, or the answer after a miss or a hint. */
    val answer: Move? = null,
    val feedback: TrainerFeedback? = null,
    /** The opening at the current position, e.g. "C50 Italian Game". */
    val openingName: String? = null,
    /** The repertoire the current line belongs to, for its name. */
    val repertoireId: String? = null,
    val repertoireName: String? = null,
    /** "Move 2 of 5": the asked move due now, from 1, and how many the line asks. */
    val moveNumber: Int = 0,
    val totalMoves: Int = 0,
    /** In a learning run: true while the line is shown, before it is asked. */
    val showingLine: Boolean = false,
    /** After a line: moves found at the first attempt, of those asked. */
    val lineCorrect: Int = 0,
    val lineAsked: Int = 0,
    /** Lines finished in this session. */
    val linesDone: Int = 0,
    /** Due moves still waiting (review) or new lines still waiting (learning). */
    val remaining: Int = 0,
) {
    val canMove: Boolean
        get() = status == TrainerStatus.SHOWING || status == TrainerStatus.ASKING ||
            status == TrainerStatus.WRONG || status == TrainerStatus.ALTERNATIVE
}

/** Pauses that let the moves be followed. */
data class TrainerTiming(val autoMillis: Long = 550, val firstMillis: Long = 350, val rightMillis: Long = 300)

/**
 * The opening trainer. With [learn], goes through the new lines of the repertoire [repertoireId];
 * otherwise reviews the due moves of that repertoire, or of all of one's repertoires when it is null.
 */
class OpeningTrainerViewModel(
    private val repertoireId: String?,
    private val learn: Boolean,
    private val repository: OpeningRepository,
    private val openings: suspend () -> Openings,
    private val clock: () -> Long = System::currentTimeMillis,
    private val timing: TrainerTiming = TrainerTiming(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(TrainerUiState(learn = learn))
    val state: StateFlow<TrainerUiState> = mutableState.asStateFlow()

    private val mutableSounds = MutableSharedFlow<Sound>(extraBufferCapacity = 8)
    val sounds: SharedFlow<Sound> = mutableSounds

    private var repertoires: List<Repertoire> = emptyList()
    private var states: MutableMap<CardKey, CardState> = HashMap()
    private var names: Openings = Openings.EMPTY
    private var drill: LineDrill? = null
    private var newCards: Set<CardKey> = emptySet()
    private var runner: Job? = null
    private var linesDone = 0

    /** Every card of every repertoire one practises, to forgive moves known from elsewhere. */
    private var knownCards: Set<CardKey> = emptySet()

    init {
        viewModelScope.launch {
            names = openings()
            val mine = repository.myRepertoires.first()
            repertoires = if (repertoireId != null) listOfNotNull(repository.repertoire(repertoireId)) else mine
            // Learning a course takes it up.
            if (learn && repertoireId != null && repertoireId.startsWith(Repertoire.COURSE_PREFIX)) {
                repository.startCourse(repertoireId)
            }
            knownCards = (mine + repertoires).flatMapTo(HashSet()) { it.cards }
            states = HashMap(repository.states.first())
            nextLine()
        }
    }

    /** Starts the next line, or reports that there is none. */
    fun nextLine() {
        runner?.cancel()
        val now = clock()
        var chosen: Pair<Repertoire, Line>? = null
        for (repertoire in repertoires) {
            val plan = TrainingPlan(repertoire, states, now)
            val line = if (learn) plan.nextNewLine() else plan.nextReviewLine()
            if (line != null) {
                chosen = repertoire to line
                break
            }
        }
        if (chosen == null) {
            drill = null
            mutableState.value = mutableState.value.copy(
                status = TrainerStatus.NOTHING_LEFT,
                answer = null,
                feedback = null,
                remaining = 0,
                linesDone = linesDone,
            )
            return
        }
        val (repertoire, line) = chosen
        val cards = line.nodes.mapNotNull(repertoire::cardOf).toSet()
        newCards = if (learn) cards.filterTo(HashSet()) { it !in states } else emptySet()
        val due = cards.filterTo(HashSet()) { states[it]?.isDue(now) == true }
        val asked = newCards + due
        drill = LineDrill(repertoire, line, if (learn) DrillMode.LEARN else DrillMode.REVIEW, asked, newCards) { it in knownCards }
        val start = line.nodes.first().parent!!
        mutableState.value = mutableState.value.copy(
            status = TrainerStatus.PLAYING,
            position = start.position,
            lastMove = null,
            orientation = repertoire.side,
            answer = null,
            feedback = null,
            repertoireId = repertoire.id,
            repertoireName = repertoire.name,
            openingName = nameAt(start),
            linesDone = linesDone,
            remaining = remaining(now),
        )
        run(firstPause = true)
    }

    /** Plays the automatic moves until the learner is to move or the line ends. */
    private fun run(firstPause: Boolean = false) {
        runner?.cancel()
        runner = viewModelScope.launch {
            var first = firstPause
            while (true) {
                val current = drill ?: return@launch
                when (val step = current.step()) {
                    is DrillStep.Auto -> {
                        publish(TrainerStatus.PLAYING)
                        delay(if (first) timing.firstMillis else timing.autoMillis)
                        first = false
                        current.advance()
                        moved(step.node)
                    }
                    DrillStep.Recall -> {
                        delay(timing.autoMillis)
                        current.advance()
                        val start = current.current
                        mutableState.value = mutableState.value.copy(position = start.position, lastMove = null, feedback = null, answer = null)
                        first = true
                    }
                    is DrillStep.Ask -> {
                        publish(if (step.showAnswer && current.isShowing) TrainerStatus.SHOWING else TrainerStatus.ASKING)
                        return@launch
                    }
                    DrillStep.Finished -> {
                        finishLine(current)
                        return@launch
                    }
                }
            }
        }
    }

    /** A move made on the board by the learner. */
    fun onMove(move: Move) {
        val current = drill ?: return
        if (!state.value.canMove) return
        val step = current.step() as? DrillStep.Ask ?: return
        when (current.answer(move)) {
            AnswerResult.CORRECT -> {
                moved(step.node, TrainerFeedback(move.to, right = true))
                mutableState.value = mutableState.value.copy(status = TrainerStatus.PLAYING)
                runner = viewModelScope.launch {
                    delay(timing.rightMillis)
                    run()
                }
            }
            AnswerResult.WRONG -> {
                mutableSounds.tryEmit(Sound.MOVE)
                mutableState.value = mutableState.value.copy(feedback = TrainerFeedback(move.to, right = false))
                publish(if (current.isShowing) TrainerStatus.SHOWING else TrainerStatus.WRONG)
            }
            AnswerResult.ALTERNATIVE -> publish(TrainerStatus.ALTERNATIVE)
        }
    }

    /** Shows the answer; the move then counts as missed. */
    fun hint() {
        val current = drill ?: return
        if (state.value.status != TrainerStatus.ASKING && state.value.status != TrainerStatus.ALTERNATIVE) return
        current.hint()
        publish(TrainerStatus.WRONG)
    }

    private fun moved(node: GameNode, feedback: TrainerFeedback? = null) {
        val parent = node.parent!!.position
        val move = node.move!!
        val capture = !move.isCastling && (move.isEnPassant || parent.pieceAt(move.to) != null)
        mutableSounds.tryEmit(if (capture) Sound.CAPTURE else Sound.MOVE)
        mutableState.value = mutableState.value.copy(
            position = node.position,
            lastMove = move,
            feedback = feedback,
            answer = null,
            openingName = nameAt(node) ?: mutableState.value.openingName,
        )
    }

    private fun publish(status: TrainerStatus) {
        val current = drill ?: return
        val step = current.step()
        val answer = (step as? DrillStep.Ask)?.takeIf { it.showAnswer }?.node?.move
        mutableState.value = mutableState.value.copy(
            status = status,
            answer = if (status == TrainerStatus.ALTERNATIVE) null else answer,
            moveNumber = (current.answeredCount + 1).coerceAtMost(current.askedCount),
            totalMoves = current.askedCount,
            showingLine = current.isShowing,
        )
    }

    private suspend fun finishLine(current: LineDrill) {
        val results = current.results
        states.putAll(repository.record(results, newCards))
        val now = clock()
        linesDone++
        mutableState.value = mutableState.value.copy(
            status = TrainerStatus.LINE_DONE,
            answer = null,
            lineCorrect = results.count { it.value },
            lineAsked = results.size,
            linesDone = linesDone,
            remaining = remaining(now),
            moveNumber = current.askedCount,
            totalMoves = current.askedCount,
        )
    }

    /** New lines left (learning) or due moves left (review). */
    private fun remaining(now: Long): Int = if (learn) {
        repertoires.sumOf { TrainingPlan(it, states, now).progress.newLines }
    } else {
        repertoires.flatMapTo(HashSet()) { it.cards }.count { states[it]?.isDue(now) == true }
    }

    private fun nameAt(node: GameNode): String? = names.classify(node)?.let { "${it.eco} ${it.name}" }

    /** The current line, up to where the board is, for the analysis board. */
    fun analysis(): SavedAnalysis? {
        val current = drill ?: return null
        val source = current.line
        val game = Game()
        var node = game.root
        for (step in source.nodes) node = node.addMove(step.move!!)
        // Open at the position shown.
        var shown: GameNode = game.root
        for (step in current.current.pathFromRoot()) shown = shown.children.firstOrNull { it.move == step.move } ?: break
        return SavedAnalysis.of(game, shown, current.repertoire.side == Side.WHITE)
    }

    /** The move the trainer waits for now, if it is the learner's turn. */
    fun expectedMove(): Move? = (drill?.step() as? DrillStep.Ask)?.node?.move

    /** The position on the board as FEN, for playing on against the computer. */
    fun currentFen(): String = state.value.position.toFen()

    /** The side the learner plays in the current line. */
    val side: Side get() = drill?.repertoire?.side ?: state.value.orientation
}
