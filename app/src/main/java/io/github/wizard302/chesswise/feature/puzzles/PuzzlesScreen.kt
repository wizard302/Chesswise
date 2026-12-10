package io.github.wizard302.chesswise.feature.puzzles

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.analysis.MoveClass
import io.github.wizard302.chesswise.core.ui.R as UiR
import io.github.wizard302.chesswise.feature.analysis.styleOf
import io.github.wizard302.chesswise.settings.PuzzleDifficulty
import io.github.wizard302.chesswise.ui.ModeCard
import kotlin.math.roundToInt

/** The Puzzles section: the rating and the ways into puzzles. */
@Composable
fun PuzzlesScreen(
    state: PuzzlesHomeUiState,
    difficulty: PuzzleDifficulty,
    onDifficulty: (PuzzleDifficulty) -> Unit,
    onSolve: () -> Unit,
    onThemes: () -> Unit,
    onRepeat: () -> Unit,
    onStreak: () -> Unit,
    onStorm: () -> Unit,
    onSet: (Long) -> Unit,
    onSets: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(R.string.nav_puzzles),
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
        RatingCard(state, difficulty, onDifficulty, onSolve)
        ModeCard(
            iconRes = UiR.drawable.ic_category,
            title = stringResource(R.string.puzzles_themes),
            description = stringResource(R.string.puzzles_themes_description),
            onClick = onThemes,
        )
        ModeCard(
            iconRes = UiR.drawable.ic_replay,
            title = stringResource(R.string.puzzles_repeat),
            description = if (state.repeatCount > 0) {
                pluralStringResource(R.plurals.puzzles_repeat_count, state.repeatCount, state.repeatCount)
            } else {
                stringResource(R.string.puzzles_repeat_none)
            },
            onClick = { if (state.repeatCount > 0) onRepeat() },
        )
        ModeCard(
            iconRes = UiR.drawable.ic_local_fire_department,
            title = stringResource(R.string.puzzles_streak),
            description = withBest(stringResource(R.string.puzzles_streak_description), state.bestStreak),
            onClick = onStreak,
        )
        ModeCard(
            iconRes = UiR.drawable.ic_timer,
            title = stringResource(R.string.puzzles_storm),
            description = withBest(stringResource(R.string.puzzles_storm_description), state.bestStorm),
            onClick = onStorm,
        )
        val mistakes = state.mistakes
        ModeCard(
            iconRes = UiR.drawable.ic_trending_up,
            title = stringResource(R.string.puzzles_mistakes),
            description = if (mistakes != null && mistakes.total > 0) {
                pluralStringResource(R.plurals.puzzles_solved_of, mistakes.total, mistakes.total, mistakes.solved)
            } else {
                stringResource(R.string.puzzles_mistakes_none)
            },
            onClick = { if (mistakes != null && mistakes.total > 0) onSet(mistakes.id) },
        )
        val imported = state.imported
        ModeCard(
            iconRes = UiR.drawable.ic_folder_open,
            title = stringResource(R.string.puzzles_sets),
            description = if (imported.isEmpty()) {
                stringResource(R.string.puzzles_sets_description)
            } else {
                pluralStringResource(R.plurals.puzzles_sets_count, imported.size, imported.size)
            },
            onClick = onSets,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun withBest(description: String, best: Int?): String =
    if (best != null && best > 0) description + "\n" + stringResource(R.string.puzzles_best, best) else description

@Composable
private fun RatingCard(
    state: PuzzlesHomeUiState,
    difficulty: PuzzleDifficulty,
    onDifficulty: (PuzzleDifficulty) -> Unit,
    onSolve: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.puzzles_rating),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ratingText(state.rating.rating.roundToInt(), state.rating.provisional),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
                RecentResults(state.recent)
            }
            if (state.rating.provisional && state.recent.isNotEmpty()) {
                Text(
                    stringResource(R.string.puzzles_rating_provisional_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onSolve, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.puzzles_solve), style = MaterialTheme.typography.titleMedium)
            }
            DifficultyChooser(difficulty, onDifficulty)
        }
    }
}

/** The latest rated results as dots, the newest on the right. */
@Composable
private fun RecentResults(results: List<Boolean>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (solved in results.takeLast(10)) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(styleOf(if (solved) MoveClass.BEST else MoveClass.BLUNDER).color),
            )
        }
    }
}

@Composable
private fun DifficultyChooser(difficulty: PuzzleDifficulty, onDifficulty: (PuzzleDifficulty) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(stringResource(R.string.puzzles_difficulty, difficultyName(difficulty)))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (choice in PuzzleDifficulty.entries) {
                DropdownMenuItem(
                    text = { Text(difficultyName(choice)) },
                    trailingIcon = {
                        if (choice == difficulty) Icon(painterResource(UiR.drawable.ic_check), contentDescription = null)
                    },
                    onClick = {
                        open = false
                        onDifficulty(choice)
                    },
                )
            }
        }
    }
}

@Composable
private fun difficultyName(difficulty: PuzzleDifficulty): String = stringResource(
    when (difficulty) {
        PuzzleDifficulty.EASIEST -> R.string.puzzle_difficulty_easiest
        PuzzleDifficulty.EASIER -> R.string.puzzle_difficulty_easier
        PuzzleDifficulty.NORMAL -> R.string.puzzle_difficulty_normal
        PuzzleDifficulty.HARDER -> R.string.puzzle_difficulty_harder
        PuzzleDifficulty.HARDEST -> R.string.puzzle_difficulty_hardest
    },
)
