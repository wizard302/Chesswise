package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.GameNode
import io.github.wizard302.chesswise.core.chess.Move

/** What a run through a line is for. */
enum class DrillMode {
    /**
     * New moves: the line is first shown, each new move with its answer to copy, then played
     * again with the new moves asked from memory.
     */
    LEARN,

    /** Due moves: the line plays itself and stops only at the moves that are due. */
    REVIEW,
}

/** What happens next in a [LineDrill]. */
sealed interface DrillStep {
    /** A move the app plays by itself: the opponent's, or one of ours that is not asked. */
    data class Auto(val node: GameNode) : DrillStep

    /** The learner's turn to find [node]'s move; with [showAnswer], the move is shown to copy. */
    data class Ask(val node: GameNode, val showAnswer: Boolean) : DrillStep

    /** The line was shown; it starts again from the first move, now asked from memory. */
    data object Recall : DrillStep

    data object Finished : DrillStep
}

/** How a move the learner made was taken. */
enum class AnswerResult {
    CORRECT,
    WRONG,

    /** Not the move asked, but one the learner knows here from another line or course: try again, no penalty. */
    ALTERNATIVE,
}

/**
 * One run through a [line] of a [repertoire]. The caller asks [step] what to do, plays
 * [DrillStep.Auto] moves with [advance] and passes the learner's moves to [answer]. Only the
 * first attempt at a card counts; after a miss or [hint] the answer is shown until it is played.
 */
class LineDrill(
    val repertoire: Repertoire,
    val line: Line,
    val mode: DrillMode,
    /** Cards to ask. In [DrillMode.LEARN] those never seen are shown first, the rest just asked. */
    private val asked: Set<CardKey>,
    /** Cards never seen, which [DrillMode.LEARN] shows before asking. */
    private val new: Set<CardKey> = emptySet(),
    /** Moves the learner knows from other repertoires, accepted as [AnswerResult.ALTERNATIVE]. */
    private val knownElsewhere: (CardKey) -> Boolean = { false },
) {
    private var showing = mode == DrillMode.LEARN && line.nodes.any { repertoire.cardOf(it) in new }
    private var index = 0
    private var finished = false
    private var revealed = false
    private val firstTry = LinkedHashMap<CardKey, Boolean>()

    /** The node the board shows: the position before the next move. */
    val current: GameNode get() = if (index == 0) line.nodes.first().parent!! else line.nodes[index - 1]

    /** True while the line is being shown rather than asked. */
    val isShowing: Boolean get() = showing

    /** First answers to the asked cards: true if found without a miss or a hint. */
    val results: Map<CardKey, Boolean> get() = firstTry

    /** Asked cards on the whole line, for "move 2 of 5". */
    val askedCount: Int get() = line.nodes.mapNotNull(repertoire::cardOf).filter { it in asked }.distinct().size

    /** Asked cards answered so far in this pass. */
    val answeredCount: Int
        get() = line.nodes.take(index).mapNotNull(repertoire::cardOf).filter { it in asked }.distinct().size

    fun step(): DrillStep {
        if (finished) return DrillStep.Finished
        if (index >= line.nodes.size) {
            return if (showing) DrillStep.Recall else DrillStep.Finished.also { finished = true }
        }
        val node = line.nodes[index]
        val card = repertoire.cardOf(node)
        val ask = card != null && when {
            showing -> card in new
            // A card already found on this line (a transposition) is not asked twice.
            else -> card in asked && (firstTry[card] != true || revealed)
        }
        if (!ask) return DrillStep.Auto(node)
        val show = showing || revealed
        return DrillStep.Ask(node, showAnswer = show)
    }

    /** Plays the [DrillStep.Auto] move, or starts the recall pass after [DrillStep.Recall]. */
    fun advance() {
        when (val step = step()) {
            is DrillStep.Auto -> index++
            DrillStep.Recall -> {
                showing = false
                index = 0
            }
            else -> error("Nothing to advance: $step")
        }
    }

    /** The learner played [move] at a [DrillStep.Ask]. */
    fun answer(move: Move): AnswerResult {
        val step = step() as? DrillStep.Ask ?: error("Not the learner's turn")
        val node = step.node
        val card = repertoire.cardOf(node)!!
        if (move == node.move) {
            if (!showing && card !in firstTry) firstTry[card] = !revealed
            revealed = false
            index++
            return AnswerResult.CORRECT
        }
        val tried = CardKey(node.parent!!.position.hash, move.code())
        val known = repertoire.answers[tried.positionHash]?.contains(move) == true || knownElsewhere(tried)
        if (known) return AnswerResult.ALTERNATIVE
        if (!showing) {
            firstTry.putIfAbsent(card, false)
            revealed = true
        }
        return AnswerResult.WRONG
    }

    /** Shows the answer of the current card; the card then counts as missed. */
    fun hint() {
        val step = step() as? DrillStep.Ask ?: return
        if (showing) return
        val card = repertoire.cardOf(step.node)!!
        firstTry.putIfAbsent(card, false)
        revealed = true
    }
}
