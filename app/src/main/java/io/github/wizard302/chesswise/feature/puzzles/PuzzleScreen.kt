package io.github.wizard302.chesswise.feature.puzzles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.audio.SoundPlayer
import io.github.wizard302.chesswise.core.analysis.MoveClass
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.ui.R as UiR
import io.github.wizard302.chesswise.core.ui.board.BoardArrow
import io.github.wizard302.chesswise.core.ui.board.BoardBadge
import io.github.wizard302.chesswise.core.ui.board.ChessBoard
import io.github.wizard302.chesswise.feature.analysis.styleOf
import io.github.wizard302.chesswise.feature.play.ControlButton
import io.github.wizard302.chesswise.settings.LocalAppSettings
import kotlin.math.roundToInt

private val RightColor get() = styleOf(MoveClass.BEST).color
private val WrongColor get() = styleOf(MoveClass.BLUNDER).color
private val HintArrow = Color(0xCC3D8FE0)

/** Solving puzzles, in any of the modes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzleScreen(viewModel: PuzzleViewModel, title: String, onClose: () -> Unit, onAnalyse: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val soundPlayer = remember { SoundPlayer(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { soundPlayer.release() } }
    LaunchedEffect(Unit) {
        viewModel.sounds.collect {
            soundPlayer.play(it)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    val onMove = remember(viewModel) { viewModel::onMove }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(UiR.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.status == PuzzleStatus.EMPTY) {
                EmptyMessage(state.mode, onClose)
                return@Column
            }
            Spacer(Modifier.weight(1f))
            PuzzleHeader(state)
            val feedback = state.feedback
            ChessBoard(
                position = state.position,
                onMove = onMove,
                modifier = Modifier.fillMaxWidth(),
                orientation = state.orientation,
                lastMove = state.lastMove,
                interactive = state.canMove,
                dragEnabled = LocalAppSettings.current.dragPieces,
                arrows = state.hintMove?.let { listOf(BoardArrow(it.from, it.to, HintArrow)) } ?: emptyList(),
                badge = feedback?.let {
                    BoardBadge(
                        square = it.square,
                        color = if (it.right) RightColor else WrongColor,
                        icon = painterResource(if (it.right) UiR.drawable.ic_check else UiR.drawable.ic_close),
                    )
                },
                markedSquares = setOfNotNull(state.hintSquare),
            )
            StatusPanel(state)
            Spacer(Modifier.weight(1f))
            Controls(state, viewModel, onAnalyse)
        }
    }
}

/** Above the board: whose move it is and how far into the puzzle, or the race's clock and score. */
@Composable
private fun PuzzleHeader(state: PuzzleUiState) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state.mode) {
            PuzzleMode.STORM -> {
                Text(
                    formatClock(state.stormMillis),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.stormMillis < 20_000) WrongColor else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.puzzle_storm_solved, state.stormScore), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                if (state.stormCombo > 0) {
                    Text(
                        stringResource(R.string.puzzle_storm_combo, state.stormCombo),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            else -> {
                SideDot(state.orientation)
                Spacer(Modifier.width(10.dp))
                val left = when {
                    state.mode == PuzzleMode.STREAK -> stringResource(R.string.puzzle_streak_score, state.streakScore)
                    state.mode == PuzzleMode.SET && state.setPosition > 0 ->
                        stringResource(R.string.puzzle_of_set, state.setPosition, state.setSize)
                    else -> stringResource(if (state.orientation == Side.WHITE) R.string.side_white else R.string.side_black)
                }
                Text(left, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (state.status != PuzzleStatus.LOADING) {
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            stringResource(R.string.puzzle_move_of, state.moveNumber, state.totalMoves),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SideDot(side: Side) {
    Box(
        Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(if (side == Side.WHITE) Color.White else Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

/** Below the board: the task, how the last move went, and the outcome with the ratings. */
@Composable
private fun StatusPanel(state: PuzzleUiState) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(min = 96.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        val run = state.run
        val (text, color) = when (state.status) {
            PuzzleStatus.LOADING -> stringResource(R.string.puzzle_loading) to MaterialTheme.colorScheme.onSurfaceVariant
            PuzzleStatus.SOLVING -> when {
                state.feedback?.right == true -> stringResource(R.string.puzzle_right) to RightColor
                state.mode == PuzzleMode.STORM && !state.canMove && state.feedback?.right == false ->
                    stringResource(R.string.puzzle_wrong) to WrongColor
                state.mode == PuzzleMode.STORM && !state.stormStarted ->
                    stringResource(R.string.puzzle_storm_waiting) to MaterialTheme.colorScheme.onSurface
                state.hintSquare != null && state.hintMove == null ->
                    stringResource(R.string.puzzle_hint_piece) to MaterialTheme.colorScheme.onSurface
                else -> findText(state.orientation) to MaterialTheme.colorScheme.onSurface
            }
            PuzzleStatus.WRONG -> stringResource(R.string.puzzle_wrong) to WrongColor
            PuzzleStatus.CHECKING -> stringResource(R.string.puzzle_checking) to MaterialTheme.colorScheme.onSurfaceVariant
            PuzzleStatus.SOLVED ->
                if (state.failed) stringResource(R.string.puzzle_solved_not_clean) to MaterialTheme.colorScheme.onSurface
                else stringResource(R.string.puzzle_solved) to RightColor
            PuzzleStatus.SHOWN -> stringResource(R.string.puzzle_shown) to MaterialTheme.colorScheme.onSurface
            PuzzleStatus.EMPTY -> "" to MaterialTheme.colorScheme.onSurface
            PuzzleStatus.RUN_OVER -> when (state.mode) {
                PuzzleMode.STORM -> stringResource(R.string.puzzle_storm_over, run?.score ?: state.stormScore)
                else -> stringResource(R.string.puzzle_streak_over, run?.score ?: state.streakScore)
            } to MaterialTheme.colorScheme.onSurface
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)

        val details = ArrayList<String>()
        if (state.status == PuzzleStatus.RUN_OVER && run != null) {
            details += if (run.newRecord) stringResource(R.string.puzzle_run_record) else stringResource(R.string.puzzle_run_best, run.best)
            if (state.mode == PuzzleMode.STORM) details += stringResource(R.string.puzzle_storm_details, run.mistakes, run.bestCombo)
        }
        if (state.done || state.status == PuzzleStatus.RUN_OVER || state.status == PuzzleStatus.WRONG) {
            val delta = state.ratingDelta
            val rating = state.rating
            if (delta != null && rating != null) {
                details += stringResource(R.string.puzzle_rating_after, ratingText(rating.rating.roundToInt(), rating.provisional), signed(delta))
            }
        }
        if (state.done || state.status == PuzzleStatus.RUN_OVER) {
            val about = ArrayList<String>()
            state.puzzleRating?.let { about += stringResource(R.string.puzzle_info, it) }
            about += state.themes.mapNotNull { theme -> themeName(theme)?.let { stringResource(it) } }.take(3)
            if (about.isNotEmpty()) details += about.joinToString(" · ")
        }
        state.source?.let { details += it }
        for (line in details) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun findText(side: Side): String =
    stringResource(if (side == Side.WHITE) R.string.puzzle_find_white else R.string.puzzle_find_black)

@Composable
private fun Controls(state: PuzzleUiState, viewModel: PuzzleViewModel, onAnalyse: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when {
            state.status == PuzzleStatus.RUN_OVER -> {
                if (state.mode == PuzzleMode.STREAK) {
                    ControlButton(UiR.drawable.ic_visibility, stringResource(R.string.puzzle_action_solution), viewModel::showSolution, Modifier.weight(1f))
                    ControlButton(UiR.drawable.ic_analytics, stringResource(R.string.puzzle_action_analyse), onAnalyse, Modifier.weight(1f))
                }
                Button(onClick = viewModel::newRun, modifier = Modifier.weight(2f).height(52.dp)) {
                    Text(
                        stringResource(R.string.puzzle_run_again), style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            state.done -> {
                ControlButton(UiR.drawable.ic_replay, stringResource(R.string.puzzle_action_retry), viewModel::retry, Modifier.weight(1f))
                ControlButton(UiR.drawable.ic_analytics, stringResource(R.string.puzzle_action_analyse), onAnalyse, Modifier.weight(1f))
                Button(onClick = viewModel::next, modifier = Modifier.weight(2f).height(52.dp)) {
                    Text(
                        stringResource(R.string.puzzle_action_next), style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            state.mode == PuzzleMode.STORM -> Spacer(Modifier.height(64.dp))
            state.mode == PuzzleMode.STREAK -> {
                ControlButton(
                    UiR.drawable.ic_skip_next, stringResource(R.string.puzzle_action_skip), viewModel::skip,
                    Modifier.weight(1f), enabled = state.skipAvailable && state.canMove,
                )
            }
            else -> {
                ControlButton(
                    UiR.drawable.ic_lightbulb, stringResource(R.string.action_hint), viewModel::hint,
                    Modifier.weight(1f), enabled = state.canMove && state.hintMove == null,
                )
                ControlButton(
                    UiR.drawable.ic_visibility, stringResource(R.string.puzzle_action_solution), viewModel::showSolution,
                    Modifier.weight(1f), enabled = state.status != PuzzleStatus.LOADING && state.status != PuzzleStatus.CHECKING,
                )
            }
        }
    }
}

@Composable
private fun EmptyMessage(mode: PuzzleMode, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(
                when (mode) {
                    PuzzleMode.REPEAT -> R.string.puzzle_empty_repeat
                    PuzzleMode.SET -> R.string.puzzle_empty_set
                    else -> R.string.puzzle_empty_rated
                },
            ),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onClose) { Text(stringResource(R.string.action_back)) }
    }
}

/** "2:05" */
fun formatClock(millis: Long): String {
    val seconds = (millis + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** "+12", "−8", "±0" */
fun signed(delta: Int): String = when {
    delta > 0 -> "+$delta"
    delta < 0 -> "−${-delta}"
    else -> "±0"
}

@Composable
fun ratingText(rating: Int, provisional: Boolean): String =
    if (provisional) stringResource(R.string.puzzles_rating_provisional, rating) else rating.toString()
