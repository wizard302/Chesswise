package io.github.wizard302.chesswise.feature.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.wizard302.chesswise.R
import java.text.NumberFormat
import kotlin.math.roundToInt

/** The column titles of [OpeningMoveRow]. */
@Composable
fun OpeningMoveHeader(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(R.string.explorer_column_move), style = style, color = color, modifier = Modifier.width(MOVE_WIDTH))
        Text(
            stringResource(R.string.explorer_column_games),
            style = style,
            color = color,
            textAlign = TextAlign.End,
            modifier = Modifier.width(GAMES_WIDTH),
        )
        Text(
            stringResource(R.string.explorer_column_results),
            style = style,
            color = color,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
    }
}

/** One move of the opening explorer: its name, how often it was played, how those games ended. */
@Composable
fun OpeningMoveRow(move: ExplorerMove, totalGames: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val stats = move.stats
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(move.san, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(MOVE_WIDTH))
        Column(Modifier.width(GAMES_WIDTH), horizontalAlignment = Alignment.End) {
            Text(formatCount(stats.games), style = MaterialTheme.typography.bodyMedium)
            if (totalGames > 0) {
                Text(
                    "${(stats.games * 100.0 / totalGames).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ResultBar(stats.white, stats.draws, stats.black, Modifier.weight(1f).padding(start = 12.dp))
    }
}

/** White wins, draws and Black wins as one bar, with the shares written on the parts wide enough. */
@Composable
fun ResultBar(white: Int, draws: Int, black: Int, modifier: Modifier = Modifier) {
    val total = (white + draws + black).coerceAtLeast(1)
    Row(modifier.height(22.dp).clip(RoundedCornerShape(4.dp))) {
        Segment(white, total, Color(0xFFEDEDED), Color(0xFF202020))
        Segment(draws, total, Color(0xFF8A8A8A), Color.White)
        Segment(black, total, Color(0xFF262626), Color(0xFFEDEDED))
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Segment(count: Int, total: Int, color: Color, textColor: Color) {
    if (count == 0) return
    val share = count.toFloat() / total
    Box(
        Modifier.weight(share).fillMaxHeight().background(color),
        contentAlignment = Alignment.Center,
    ) {
        val percent = (share * 100).roundToInt()
        if (percent >= MIN_LABELLED_PERCENT) {
            Text("$percent%", style = MaterialTheme.typography.labelSmall, color = textColor, maxLines = 1)
        }
    }
}

/** A game count with the digits grouped as usual in the app's language. */
fun formatCount(count: Int): String = NumberFormat.getIntegerInstance().format(count)

private val MOVE_WIDTH = 64.dp
private val GAMES_WIDTH = 72.dp
private const val MIN_LABELLED_PERCENT = 12
