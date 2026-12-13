package io.github.wizard302.chesswise.feature.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.audio.SoundPlayer
import io.github.wizard302.chesswise.core.chess.NamedLine
import io.github.wizard302.chesswise.core.ui.R as UiR
import io.github.wizard302.chesswise.core.ui.board.ChessBoard
import io.github.wizard302.chesswise.feature.play.ControlButton
import io.github.wizard302.chesswise.settings.LocalAppSettings

/** The opening explorer: moves of real games in each position, and openings by name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningExplorerScreen(
    viewModel: OpeningExplorerViewModel,
    onClose: () -> Unit,
    onAnalyse: () -> Unit,
    onPlay: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val soundPlayer = remember { SoundPlayer(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { soundPlayer.release() } }
    LaunchedEffect(Unit) { viewModel.sounds.collect { soundPlayer.play(it) } }
    var searching by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learn_explorer), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(UiR.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { searching = true }) {
                        Icon(painterResource(UiR.drawable.ic_search), stringResource(R.string.explorer_search))
                    }
                    IconButton(onClick = viewModel::flip) {
                        Icon(painterResource(UiR.drawable.ic_swap_vert), stringResource(R.string.action_flip))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Text(
                state.opening?.let { "${it.eco} ${it.name}" } ?: stringResource(R.string.explorer_start),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            ChessBoard(
                position = state.position,
                onMove = viewModel::onMove,
                modifier = Modifier.fillMaxWidth(),
                orientation = state.orientation,
                lastMove = state.lastMove,
                dragEnabled = LocalAppSettings.current.dragPieces,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlButton(UiR.drawable.ic_first_page, stringResource(R.string.action_to_start), viewModel::toStart, Modifier.weight(1f), enabled = state.canGoBack)
                ControlButton(UiR.drawable.ic_chevron_left, stringResource(R.string.action_previous), viewModel::back, Modifier.weight(1f), enabled = state.canGoBack)
                ControlButton(UiR.drawable.ic_chevron_right, stringResource(R.string.action_next), viewModel::forward, Modifier.weight(1f))
                ControlButton(UiR.drawable.ic_analytics, stringResource(R.string.puzzle_action_analyse), onAnalyse, Modifier.weight(1f))
                ControlButton(UiR.drawable.ic_smart_toy, stringResource(R.string.explorer_play), onPlay, Modifier.weight(1f))
            }
            HorizontalDivider()
            if (!state.loading) {
                OpeningMoves(state.moves, state.games, state.totalGames, onMove = viewModel::onMove, modifier = Modifier.weight(1f))
            }
        }
    }

    if (searching) {
        OpeningSearchSheet(
            query = state.query,
            results = state.results,
            onQuery = viewModel::search,
            onPick = {
                viewModel.open(it)
                searching = false
            },
            onDismiss = {
                viewModel.search("")
                searching = false
            },
        )
    }
}

/**
 * The moves of real games in a position, or a word that there are none. [games] is how many
 * games reached the position, [totalGames] how many the statistics were made from.
 */
@Composable
fun OpeningMoves(
    moves: List<ExplorerMove>,
    games: Int,
    totalGames: Long,
    onMove: (io.github.wizard302.chesswise.core.chess.Move) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (moves.isEmpty()) {
        Text(
            stringResource(R.string.explorer_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.fillMaxWidth().padding(16.dp),
        )
        return
    }
    LazyColumn(modifier.fillMaxWidth()) {
        item { OpeningMoveHeader() }
        items(moves, key = { it.san }) { move ->
            OpeningMoveRow(move, games, onClick = { onMove(move.stats.move) })
        }
        item {
            Text(
                stringResource(R.string.explorer_source, formatCount(totalGames.toInt())),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** Finding an opening by its name or ECO code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpeningSearchSheet(
    query: String,
    results: List<NamedLine>,
    onQuery: (String) -> Unit,
    onPick: (NamedLine) -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(min = 400.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text(stringResource(R.string.explorer_search_hint)) },
                leadingIcon = { Icon(painterResource(UiR.drawable.ic_search), contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
            LazyColumn(Modifier.fillMaxWidth()) {
                items(results) { line ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(line) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            line.opening.eco,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(44.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(line.opening.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                line.pgn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
