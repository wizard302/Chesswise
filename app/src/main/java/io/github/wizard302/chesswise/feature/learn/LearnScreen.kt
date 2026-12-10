package io.github.wizard302.chesswise.feature.learn

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.ui.PlaceholderScreen

@Composable
fun LearnScreen() {
    PlaceholderScreen(
        title = stringResource(R.string.nav_learn),
        description = stringResource(R.string.learn_placeholder),
    )
}
