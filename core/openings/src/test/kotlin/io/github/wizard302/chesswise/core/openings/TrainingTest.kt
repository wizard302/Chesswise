package io.github.wizard302.chesswise.core.openings

import io.github.wizard302.chesswise.core.chess.Pgn
import io.github.wizard302.chesswise.core.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingTest {
    // White's repertoire: 1. e4, and against 1...e5 2. Nf3, against 1...c5 2. c3 (then 2...d5 3. exd5).
    private val repertoire = Repertoire(
        "u:1",
        Side.WHITE,
        Pgn.parse("1. e4 e5 (1... c5 2. c3 d5 3. exd5) 2. Nf3 *").single().game,
    )

    private val e4 = CardKey(positionAfter("").hash, movesOf("e4").single().code())
    private val nf3 = CardKey(positionAfter("e4 e5").hash, movesOf("e4 e5 Nf3").last().code())
    private val c3 = CardKey(positionAfter("e4 c5").hash, movesOf("e4 c5 c3").last().code())
    private val exd5 = CardKey(positionAfter("e4 c5 c3 d5").hash, movesOf("e4 c5 c3 d5 exd5").last().code())

    @Test
    fun cardsAreTheRepertoireSideMovesOnce() {
        assertEquals(setOf(e4, nf3, c3, exd5), repertoire.cards)
        assertEquals(2, repertoire.lines.size)
        assertEquals(listOf("e4", "e5", "Nf3"), repertoire.lines[0].nodes.map { it.san })
    }

    @Test
    fun theLadderClimbsAndAMissStartsOver() {
        val hour = 3_600_000L
        val day = 24 * hour
        val learned = Schedule.learned(0)
        assertEquals(CardState(1, 4 * hour), learned)
        val second = Schedule.answered(learned, correct = true, now = 4 * hour)
        assertEquals(CardState(2, 4 * hour + day), second)
        // Not due yet: practising early changes nothing.
        assertEquals(second, Schedule.answered(second, correct = true, now = 5 * hour))
        assertEquals(CardState(1, 10 * hour), Schedule.answered(second, correct = false, now = 6 * hour))
        var state = second
        var now = state.dueAt
        repeat(10) {
            state = Schedule.answered(state, correct = true, now = now)
            now = state.dueAt
        }
        assertEquals(Schedule.MAX_LEVEL, state.level)
    }

    @Test
    fun thePlanLearnsInBookOrderAndReviewsTheBusiestLine() {
        val nothing = TrainingPlan(repertoire, emptyMap(), now = 0)
        assertEquals(repertoire.lines[0], nothing.nextNewLine())
        assertNull(nothing.nextReviewLine())
        assertEquals(RepertoireProgress(learned = 0, due = 0, new = 4, newLines = 2, nextDueAt = null), nothing.progress)

        val states = mapOf(e4 to CardState(1, 100), nf3 to CardState(1, 100), c3 to CardState(1, 50), exd5 to CardState(1, 50))
        val plan = TrainingPlan(repertoire, states, now = 60)
        assertNull(plan.nextNewLine())
        // Only the second line has due cards (c3 and exd5).
        assertEquals(repertoire.lines[1], plan.nextReviewLine())
        assertEquals(2, plan.progress.due)
        assertEquals(TrainingPlan(repertoire, states, now = 10).progress.nextDueAt, 50L)
    }

    @Test
    fun learningShowsTheNewMovesThenAsksThem() {
        val line = repertoire.lines[1]
        val drill = LineDrill(repertoire, line, DrillMode.LEARN, asked = setOf(e4, c3, exd5), new = setOf(c3, exd5))
        // 1. e4 is known and not due: it plays itself.
        assertTrue(drill.step() is DrillStep.Auto)
        drill.advance()
        drill.advance() // 1...c5
        val show = drill.step() as DrillStep.Ask
        assertTrue(show.showAnswer)
        assertTrue(drill.isShowing)
        assertEquals(AnswerResult.WRONG, drill.answer(movesOf("e4 c5 Nf3").last()))
        assertEquals(AnswerResult.CORRECT, drill.answer(show.node.move!!))
        drill.advance() // 2...d5
        assertEquals(AnswerResult.CORRECT, drill.answer(movesOf("e4 c5 c3 d5 exd5").last()))
        assertEquals(DrillStep.Recall, drill.step())
        drill.advance()

        // Now from memory: 1. e4 is asked too, as it was given as asked.
        assertEquals(DrillStep.Ask(line.nodes[0], showAnswer = false), drill.step())
        drill.answer(movesOf("e4").single())
        drill.advance()
        drill.hint()
        assertEquals(DrillStep.Ask(line.nodes[2], showAnswer = true), drill.step())
        drill.answer(line.nodes[2].move!!)
        drill.advance()
        drill.answer(line.nodes[4].move!!)
        assertEquals(DrillStep.Finished, drill.step())
        assertEquals(mapOf(e4 to true, c3 to false, exd5 to true), drill.results)
    }

    @Test
    fun reviewAsksOnlyTheDueCardsAndForgivesKnownAlternatives() {
        val line = repertoire.lines[0]
        val elsewhere = CardKey(positionAfter("e4 e5").hash, movesOf("e4 e5 Bc4").last().code())
        val drill = LineDrill(repertoire, line, DrillMode.REVIEW, asked = setOf(nf3), knownElsewhere = { it == elsewhere })
        assertFalse(drill.isShowing)
        assertEquals(1, drill.askedCount)
        drill.advance()
        drill.advance()
        assertEquals(DrillStep.Ask(line.nodes[2], showAnswer = false), drill.step())
        assertEquals(AnswerResult.ALTERNATIVE, drill.answer(movesOf("e4 e5 Bc4").last()))
        assertEquals(DrillStep.Ask(line.nodes[2], showAnswer = false), drill.step())
        assertEquals(AnswerResult.WRONG, drill.answer(movesOf("e4 e5 d4").last()))
        assertEquals(DrillStep.Ask(line.nodes[2], showAnswer = true), drill.step())
        assertEquals(AnswerResult.CORRECT, drill.answer(line.nodes[2].move!!))
        assertEquals(DrillStep.Finished, drill.step())
        assertEquals(mapOf(nf3 to false), drill.results)
    }
}
