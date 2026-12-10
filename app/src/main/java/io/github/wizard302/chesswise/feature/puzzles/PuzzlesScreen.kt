package io.github.wizard302.chesswise.feature.puzzles

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.ui.PlaceholderScreen

@Composable
fun PuzzlesScreen() {
    PlaceholderScreen(
        title = stringResource(R.string.nav_puzzles),
        description = stringResource(R.string.puzzles_placeholder),
    )
}
