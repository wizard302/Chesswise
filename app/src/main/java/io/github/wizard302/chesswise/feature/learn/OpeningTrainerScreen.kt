package io.github.wizard302.chesswise.feature.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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

private val RightColor get() = styleOf(MoveClass.BEST).color
private val WrongColor get() = styleOf(MoveClass.BLUNDER).color
private val AnswerArrow = Color(0xCC3D8FE0)

/** Learning new lines of a repertoire, or reviewing the moves that are due. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningTrainerScreen(
    viewModel: OpeningTrainerViewModel,
    title: String,
    onClose: () -> Unit,
    onAnalyse: () -> Unit,
    onPlayOn: () -> Unit,
) {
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
            Spacer(Modifier.weight(1f))
            TrainerHeader(state)
            val feedback = state.feedback
            ChessBoard(
                position = state.position,
                onMove = onMove,
                modifier = Modifier.fillMaxWidth(),
                orientation = state.orientation,
                lastMove = state.lastMove,
                interactive = state.canMove,
                dragEnabled = LocalAppSettings.current.dragPieces,
                arrows = state.answer?.let { listOf(BoardArrow(it.from, it.to, AnswerArrow)) } ?: emptyList(),
                badge = feedback?.let {
                    BoardBadge(
                        square = it.square,
                        color = if (it.right) RightColor else WrongColor,
                        icon = painterResource(if (it.right) UiR.drawable.ic_check else UiR.drawable.ic_close),
                    )
                },
            )
            StatusPanel(state)
            Spacer(Modifier.weight(1f))
            Controls(state, viewModel, onClose, onAnalyse, onPlayOn)
        }
    }
}

/** Above the board: the opening reached and how far into the line. */
@Composable
private fun TrainerHeader(state: TrainerUiState) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SideDot(state.orientation)
        Spacer(Modifier.width(10.dp))
        Text(
            // Before the first named position, which side the learner plays.
            state.openingName ?: stringResource(if (state.orientation == Side.WHITE) R.string.side_white else R.string.side_black),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (state.totalMoves > 0 && state.status != TrainerStatus.NOTHING_LEFT) {
            Spacer(Modifier.width(8.dp))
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

@Composable
private fun StatusPanel(state: TrainerUiState) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .heightIn(min = 96.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        val normal = MaterialTheme.colorScheme.onSurface
        val (text, color) = when (state.status) {
            TrainerStatus.LOADING -> stringResource(R.string.puzzle_loading) to MaterialTheme.colorScheme.onSurfaceVariant
            TrainerStatus.PLAYING -> when {
                state.feedback?.right == true -> stringResource(R.string.puzzle_right) to RightColor
                else -> stringResource(if (state.showingLine) R.string.trainer_watch else R.string.trainer_playing) to normal
            }
            TrainerStatus.SHOWING -> stringResource(R.string.trainer_new_move) to normal
            TrainerStatus.ASKING ->
                stringResource(if (state.orientation == Side.WHITE) R.string.trainer_find_white else R.string.trainer_find_black) to normal
            TrainerStatus.WRONG -> stringResource(R.string.trainer_wrong) to WrongColor
            TrainerStatus.ALTERNATIVE -> stringResource(R.string.trainer_alternative) to normal
            TrainerStatus.LINE_DONE -> stringResource(R.string.trainer_line_done) to RightColor
            TrainerStatus.NOTHING_LEFT -> stringResource(if (state.learn) R.string.trainer_nothing_learn else R.string.trainer_nothing_review) to normal
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)
        val details = ArrayList<String>()
        when (state.status) {
            TrainerStatus.SHOWING, TrainerStatus.PLAYING -> if (state.showingLine) details += stringResource(R.string.trainer_watch_hint)
            TrainerStatus.LINE_DONE -> {
                if (state.lineAsked > 0) details += stringResource(R.string.trainer_line_score, state.lineCorrect, state.lineAsked)
                details += remainingText(state)
            }
            TrainerStatus.NOTHING_LEFT -> if (state.linesDone > 0) {
                details += pluralStringResource(R.plurals.trainer_lines_done, state.linesDone, state.linesDone)
            }
            else -> {}
        }
        for (line in details) {
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun remainingText(state: TrainerUiState): String = when {
    state.remaining == 0 -> stringResource(if (state.learn) R.string.trainer_nothing_learn else R.string.trainer_nothing_review)
    state.learn -> pluralStringResource(R.plurals.trainer_remaining_lines, state.remaining, state.remaining)
    else -> pluralStringResource(R.plurals.trainer_remaining_due, state.remaining, state.remaining)
}

@Composable
private fun Controls(
    state: TrainerUiState,
    viewModel: OpeningTrainerViewModel,
    onClose: () -> Unit,
    onAnalyse: () -> Unit,
    onPlayOn: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (state.status) {
            TrainerStatus.LINE_DONE -> {
                ControlButton(UiR.drawable.ic_analytics, stringResource(R.string.puzzle_action_analyse), onAnalyse, Modifier.weight(1f))
                ControlButton(UiR.drawable.ic_smart_toy, stringResource(R.string.trainer_play_on), onPlayOn, Modifier.weight(1f))
                Button(
                    onClick = if (state.remaining > 0) viewModel::nextLine else onClose,
                    modifier = Modifier.weight(2f).height(52.dp),
                ) {
                    Text(
                        stringResource(if (state.remaining > 0) R.string.trainer_next else R.string.trainer_finish),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            TrainerStatus.NOTHING_LEFT -> {
                Button(onClick = onClose, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text(stringResource(R.string.trainer_finish), style = MaterialTheme.typography.titleMedium)
                }
            }
            else -> {
                val canHint = state.status == TrainerStatus.ASKING || state.status == TrainerStatus.ALTERNATIVE
                ControlButton(UiR.drawable.ic_lightbulb, stringResource(R.string.action_hint), viewModel::hint, Modifier.weight(1f), enabled = canHint)
            }
        }
    }
}
