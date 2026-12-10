package io.github.wizard302.chesswise.feature.puzzles

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.ui.R as UiR
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetKind
import io.github.wizard302.chesswise.data.puzzles.PuzzleSetSummary

/** The themes, in groups, with how many puzzles each has. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzleThemesScreen(themes: List<ThemeCount>, onTheme: (String) -> Unit, onClose: () -> Unit) {
    val counts = themes.associate { it.theme to it.count }
    Scaffold(topBar = { BackTopBar(stringResource(R.string.puzzles_themes), onClose) }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            for (group in ThemeGroup.entries) {
                val present = group.themes.filter { (counts[it] ?: 0) > 0 }
                if (present.isEmpty()) continue
                item(key = group.name) {
                    Text(
                        stringResource(group.title),
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                items(present, key = { it }) { theme ->
                    ListItem(
                        headlineContent = { Text(themeName(theme)?.let { stringResource(it) } ?: theme) },
                        trailingContent = {
                            Text(
                                (counts[theme] ?: 0).toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        modifier = Modifier.clickable { onTheme(theme) },
                    )
                }
            }
        }
    }
}

/** The player's own sets: import, open, delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PuzzleSetsScreen(
    state: PuzzlesHomeUiState,
    onImport: (String) -> Unit,
    onDismissOutcome: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImport(uri.toString())
    }
    var deleting by remember { mutableStateOf<PuzzleSetSummary?>(null) }
    val sets = state.sets.filter { it.kind == PuzzleSetKind.IMPORTED.name || it.total > 0 }

    Scaffold(topBar = { BackTopBar(stringResource(R.string.puzzles_sets), onClose) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
        ) {
            item {
                Button(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    enabled = !state.importing,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(52.dp),
                ) {
                    if (state.importing) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.puzzle_sets_importing))
                    } else {
                        Icon(painterResource(UiR.drawable.ic_folder_open), contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.puzzle_sets_import), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Text(
                    stringResource(R.string.puzzle_sets_formats),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
            }
            if (sets.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.puzzle_sets_empty),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(sets, key = { it.id }) { set ->
                ListItem(
                    headlineContent = {
                        Text(if (set.kind == PuzzleSetKind.MISTAKES.name) stringResource(R.string.puzzles_mistakes) else set.name)
                    },
                    supportingContent = { Text(pluralStringResource(R.plurals.puzzles_solved_of, set.total, set.total, set.solved)) },
                    trailingContent = {
                        IconButton(onClick = { deleting = set }) {
                            Icon(painterResource(UiR.drawable.ic_delete), stringResource(R.string.puzzle_sets_delete))
                        }
                    },
                    modifier = Modifier.clickable(enabled = set.total > 0) { onOpen(set.id) },
                )
            }
        }
    }

    deleting?.let { set ->
        val name = if (set.kind == PuzzleSetKind.MISTAKES.name) stringResource(R.string.puzzles_mistakes) else set.name
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(stringResource(R.string.puzzle_sets_delete_confirm, name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    onDelete(set.id)
                }) { Text(stringResource(R.string.puzzle_sets_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    state.importOutcome?.let { outcome ->
        AlertDialog(
            onDismissRequest = onDismissOutcome,
            text = { Text(importText(outcome)) },
            confirmButton = { TextButton(onClick = onDismissOutcome) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

@Composable
private fun importText(outcome: ImportOutcome): String = when (outcome) {
    is ImportOutcome.Imported -> buildList {
        add(pluralStringResource(R.plurals.puzzle_sets_imported, outcome.count, outcome.count, outcome.name))
        if (outcome.skipped > 0) add(pluralStringResource(R.plurals.puzzle_sets_skipped, outcome.skipped, outcome.skipped))
        if (outcome.truncated) add(stringResource(R.string.puzzle_sets_truncated))
    }.joinToString(" ")
    ImportOutcome.Empty -> stringResource(R.string.puzzle_sets_import_empty)
    ImportOutcome.Unreadable -> stringResource(R.string.puzzle_sets_import_unreadable)
    ImportOutcome.TooLarge -> stringResource(R.string.puzzle_sets_import_too_large)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackTopBar(title: String, onClose: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(painterResource(UiR.drawable.ic_arrow_back), stringResource(R.string.action_back))
            }
        },
    )
}

