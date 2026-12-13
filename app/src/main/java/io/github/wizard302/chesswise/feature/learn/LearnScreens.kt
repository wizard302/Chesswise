package io.github.wizard302.chesswise.feature.learn

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.chess.Side
import io.github.wizard302.chesswise.core.ui.R as UiR
import io.github.wizard302.chesswise.core.ui.board.ChessBoard
import io.github.wizard302.chesswise.ui.ModeCard

/** The Learn section: what is due, the explorer, one's courses and the way to more. */
@Composable
fun LearnScreen(
    state: LearnUiState,
    onReview: () -> Unit,
    onExplorer: () -> Unit,
    onCourse: (String) -> Unit,
    onCatalog: () -> Unit,
    onImport: (String) -> Unit,
    onConfirmImport: (String, Side) -> Unit,
    onDismissImport: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri.toString())
    }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.nav_learn),
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
        ReviewCard(state, onReview)
        ModeCard(
            iconRes = UiR.drawable.ic_menu_book,
            title = stringResource(R.string.learn_explorer),
            description = stringResource(R.string.learn_explorer_description),
            onClick = onExplorer,
        )
        val mine = state.mine
        if (mine.isNotEmpty()) {
            Text(
                stringResource(R.string.learn_my_courses),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            for (summary in mine) CourseRow(summary, onClick = { onCourse(summary.id) })
        }
        ModeCard(
            iconRes = UiR.drawable.ic_school,
            title = stringResource(R.string.learn_courses),
            description = pluralStringResource(R.plurals.learn_courses_description, state.courses.size, state.courses.size),
            onClick = onCatalog,
        )
        ModeCard(
            iconRes = UiR.drawable.ic_folder_open,
            title = stringResource(R.string.learn_import),
            description = stringResource(R.string.learn_import_description),
            onClick = { picker.launch(arrayOf("*/*")) },
        )
        Spacer(Modifier.height(8.dp))
    }
    state.pendingImport?.let { ImportDialog(it, onConfirmImport, onDismissImport) }
    state.importProblem?.let { problem ->
        AlertDialog(
            onDismissRequest = onDismissImport,
            confirmButton = { TextButton(onClick = onDismissImport) { Text(stringResource(android.R.string.ok)) } },
            text = {
                Text(
                    stringResource(
                        when (problem) {
                            RepertoireImportProblem.Empty -> R.string.learn_import_empty
                            RepertoireImportProblem.TooLarge -> R.string.learn_import_too_large
                            RepertoireImportProblem.Unreadable -> R.string.learn_import_unreadable
                        },
                    ),
                )
            },
        )
    }
}

@Composable
private fun ReviewCard(state: LearnUiState, onReview: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.learn_review_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            val next = state.nextDueAt
            val text = when {
                state.loading -> ""
                state.due > 0 -> pluralStringResource(R.plurals.learn_review_due, state.due, state.due)
                next != null -> stringResource(R.string.learn_review_done, relativeTime(next))
                else -> stringResource(R.string.learn_review_empty)
            }
            Text(
                text,
                style = if (state.due > 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(vertical = 6.dp),
            )
            if (state.due > 0) {
                Spacer(Modifier.height(6.dp))
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(stringResource(R.string.learn_review_start), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** "in 3 hours", "tomorrow"… in the app's language. */
@Composable
fun relativeTime(at: Long): String =
    DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

/** A course or repertoire in a list: its name, side and progress. */
@Composable
private fun CourseRow(summary: RepertoireSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SideDot(summary.side)
                Spacer(Modifier.width(10.dp))
                Text(
                    repertoireName(summary.repertoire),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (summary.progress.due > 0) {
                    Text(
                        pluralStringResource(R.plurals.learn_progress_due, summary.progress.due, summary.progress.due),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            ProgressLine(summary)
        }
    }
}

@Composable
private fun ProgressLine(summary: RepertoireSummary) {
    val progress = summary.progress
    LinearProgressIndicator(
        progress = { if (progress.total == 0) 0f else progress.learned.toFloat() / progress.total },
        modifier = Modifier.fillMaxWidth(),
        drawStopIndicator = {},
    )
    Spacer(Modifier.height(4.dp))
    Text(
        pluralStringResource(R.plurals.learn_progress, progress.total, progress.learned, progress.total),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SideDot(side: Side) {
    Box(
        Modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(if (side == Side.WHITE) Color.White else Color.Black)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

/** The name of a course in the app's language, or of one's own repertoire as given. */
@Composable
fun repertoireName(repertoire: io.github.wizard302.chesswise.core.openings.Repertoire): String {
    repertoire.name?.let { return it }
    val text = COURSE_TEXTS[repertoire.id.removePrefix(io.github.wizard302.chesswise.core.openings.Repertoire.COURSE_PREFIX)]
    return text?.let { stringResource(it.name) } ?: repertoire.id
}

/** All the app's courses, for White and for Black. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseCatalogScreen(state: LearnUiState, onCourse: (String) -> Unit, onClose: () -> Unit) {
    var side by rememberSaveable { mutableStateOf(Side.WHITE) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.learn_courses)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(UiR.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Side.entries.forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = side == choice,
                        onClick = { side = choice },
                        shape = SegmentedButtonDefaults.itemShape(index, Side.entries.size),
                    ) {
                        Text(stringResource(if (choice == Side.WHITE) R.string.course_side_white else R.string.course_side_black))
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(state.courses.filter { it.side == side }, key = { it.id }) { summary ->
                    CatalogRow(summary, onClick = { onCourse(summary.id) })
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(summary: RepertoireSummary, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                repertoireName(summary.repertoire),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (summary.started) {
                Icon(
                    painterResource(UiR.drawable.ic_check),
                    contentDescription = stringResource(R.string.course_started),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        summary.courseId?.let { COURSE_TEXTS[it] }?.let { text ->
            Text(
                stringResource(text.about),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            courseSize(summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun courseSize(summary: RepertoireSummary): String {
    val moves = summary.progress.total
    val lines = summary.repertoire.lines.size
    return pluralStringResource(R.plurals.course_moves, moves, moves) + " · " + pluralStringResource(R.plurals.course_lines, lines, lines)
}

/** One course or repertoire: what it is, how far one has got, and the ways to practise it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseScreen(
    summary: RepertoireSummary?,
    onLearn: () -> Unit,
    onReview: () -> Unit,
    onPlay: () -> Unit,
    onOpenTree: () -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(summary?.let { repertoireName(it.repertoire) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(UiR.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (summary != null) {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(painterResource(UiR.drawable.ic_more_vert), stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.course_open_tree)) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenTree()
                                    },
                                )
                                if (summary.courseId == null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.course_delete)) },
                                        onClick = {
                                            menuOpen = false
                                            confirmDelete = true
                                        },
                                    )
                                } else if (summary.started) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.course_leave)) },
                                        onClick = {
                                            menuOpen = false
                                            onLeave()
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (summary == null) return@Scaffold
        val progress = summary.progress
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val tabiya = summary.repertoire.tabiya
            ChessBoard(
                position = tabiya.position,
                onMove = {},
                modifier = Modifier.fillMaxWidth(0.72f).align(Alignment.CenterHorizontally),
                orientation = summary.side,
                lastMove = tabiya.move,
                interactive = false,
                showCoordinates = false,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SideDot(summary.side)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (summary.side == Side.WHITE) R.string.course_side_white else R.string.course_side_black),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.width(12.dp))
                Text(courseSize(summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            summary.courseId?.let { COURSE_TEXTS[it] }?.let { text ->
                Text(stringResource(text.about), style = MaterialTheme.typography.bodyLarge)
            }
            if (summary.started) {
                Column {
                    ProgressLine(summary)
                    val next = progress.nextDueAt
                    if (progress.due == 0 && next != null) {
                        Text(
                            stringResource(R.string.course_next_due, relativeTime(next)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (progress.due > 0) {
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(
                        pluralStringResource(R.plurals.course_review, progress.due, progress.due),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (progress.newLines > 0) {
                val learnText = stringResource(if (summary.started) R.string.course_learn else R.string.course_start)
                if (progress.due > 0) {
                    OutlinedButton(onClick = onLearn, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(learnText) }
                } else {
                    Button(onClick = onLearn, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text(learnText, style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    pluralStringResource(R.plurals.course_new_lines, progress.newLines, progress.newLines),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            } else {
                Text(
                    stringResource(R.string.course_all_learned),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onPlay, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Icon(painterResource(UiR.drawable.ic_smart_toy), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.course_play_bot))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (confirmDelete && summary != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
            text = { Text(stringResource(R.string.course_delete_confirm, repertoireName(summary.repertoire))) },
        )
    }
}

/** Naming an imported repertoire and choosing the side it is for. */
@Composable
private fun ImportDialog(pending: PendingImport, onConfirm: (String, Side) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(pending) { mutableStateOf(pending.name) }
    var side by rememberSaveable(pending) { mutableStateOf(pending.side) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.learn_import)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    pluralStringResource(R.plurals.learn_import_moves, pending.moves, pending.moves),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.learn_import_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.learn_import_side), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (choice in Side.entries) {
                        FilterChip(
                            selected = side == choice,
                            onClick = { side = choice },
                            label = { Text(stringResource(if (choice == Side.WHITE) R.string.side_white else R.string.side_black)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, side) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
