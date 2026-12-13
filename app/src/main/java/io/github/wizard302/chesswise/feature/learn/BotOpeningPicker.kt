package io.github.wizard302.chesswise.feature.learn

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.chess.NamedLine
import io.github.wizard302.chesswise.core.chess.Openings
import io.github.wizard302.chesswise.core.openings.Repertoire
import io.github.wizard302.chesswise.core.ui.R as UiR
import kotlinx.coroutines.flow.Flow

/** Where the opening chooser of a game against the computer finds its choices. */
class OpeningChoices(
    val courses: suspend () -> List<Repertoire>,
    val mine: Flow<List<Repertoire>>,
    val openings: suspend () -> Openings,
)

/** Null where no choices are offered, as in screen tests. */
val LocalOpeningChoices = staticCompositionLocalOf<OpeningChoices?> { null }

/** The name of a book key in the app's language; "any" for null. */
@Composable
fun botOpeningName(key: String?): String {
    val choices = LocalOpeningChoices.current
    if (key == null || choices == null) return stringResource(R.string.bot_opening_any)
    val courses by produceState<List<Repertoire>>(emptyList()) { value = choices.courses() }
    val mine by choices.mine.collectAsState(emptyList())
    val lineName by produceState<String?>(null, key) {
        val pgn = key.removePrefix(BotOpenings.LINE_PREFIX)
        value = choices.openings().lines.firstOrNull { it.pgn == pgn }?.opening?.name ?: pgn
    }
    if (key.startsWith(BotOpenings.LINE_PREFIX)) return lineName.orEmpty()
    return (mine + courses).firstOrNull { it.id == key }?.let { repertoireName(it) } ?: stringResource(R.string.bot_opening_any)
}

/** Choosing the opening the computer keeps to: a course, one's own repertoire or a named opening. */
@Composable
fun BotOpeningPicker(selected: String?, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val choices = LocalOpeningChoices.current ?: return
    val courses by produceState<List<Repertoire>>(emptyList()) { value = choices.courses() }
    val openings by produceState<Openings?>(null) { value = choices.openings() }
    val mine by (choices.mine).collectAsState(emptyList())
    var query by rememberSaveable { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.85f),
        ) {
            Column(Modifier.padding(top = 20.dp)) {
                Text(
                    stringResource(R.string.bot_opening_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.explorer_search_hint)) },
                    leadingIcon = { Icon(painterResource(UiR.drawable.ic_search), contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
                val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
                // Names are matched in the app's language for courses and in English for openings.
                val courseNames = (mine + courses.filter { course -> mine.none { it.id == course.id } }).map { it to repertoireName(it) }
                val matchingCourses = courseNames.filter { (_, name) -> words.all { it in name.lowercase() } }
                val matchingLines: List<NamedLine> = if (words.isEmpty()) {
                    emptyList()
                } else {
                    openings?.lines.orEmpty().filter { line ->
                        val text = "${line.opening.eco} ${line.opening.name}".lowercase()
                        words.all { it in text }
                    }.take(MAX_LINES)
                }
                LazyColumn(Modifier.weight(1f)) {
                    if (words.isEmpty()) {
                        item {
                            Choice(
                                title = stringResource(R.string.bot_opening_any),
                                subtitle = stringResource(R.string.bot_opening_any_description),
                                selected = selected == null,
                                onClick = { onPick(null) },
                            )
                        }
                    }
                    items(matchingCourses, key = { it.first.id }) { (repertoire, name) ->
                        Choice(
                            title = name,
                            subtitle = stringResource(
                                if (repertoire.side == io.github.wizard302.chesswise.core.chess.Side.WHITE) R.string.course_side_white
                                else R.string.course_side_black,
                            ),
                            selected = selected == repertoire.id,
                            onClick = { onPick(repertoire.id) },
                        )
                    }
                    items(matchingLines) { line ->
                        val key = BotOpenings.line(line.pgn)
                        Choice(
                            title = "${line.opening.eco} ${line.opening.name}",
                            subtitle = line.pgn,
                            selected = selected == key,
                            onClick = { onPick(key) },
                        )
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(8.dp)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}

@Composable
private fun Choice(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(UiR.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private const val MAX_LINES = 60
