package io.github.wizard302.chesswise.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.wizard302.chesswise.R
import io.github.wizard302.chesswise.core.ui.R as UiR
import kotlinx.serialization.Serializable

@Serializable data object PlayRoute
@Serializable data object PuzzlesRoute
@Serializable data object LearnRoute
@Serializable data object AnalysisRoute
@Serializable data object MoreRoute

/**
 * A game on this device. [minutes] of 0 means no clock. With [botGame] the computer plays
 * the side opposite to [humanIsWhite] at [botElo], where 0 is its full strength. With [resume]
 * the stored game in progress is continued and the other fields are ignored.
 */
@Serializable
data class GameRoute(
    val fen: String? = null,
    val chess960: Boolean = false,
    val minutes: Int = 0,
    val incrementSeconds: Int = 0,
    val faceToFace: Boolean = false,
    val botGame: Boolean = false,
    val humanIsWhite: Boolean = true,
    val botElo: Int = 0,
    val botEngine: String = "STOCKFISH",
    /** The opening the computer keeps to, as in BotSetup.opening. */
    val opening: String? = null,
    val resume: Boolean = false,
)

/** The position editor, starting from [fen] or the usual position. */
@Serializable
data class EditorRoute(val fen: String? = null)

/** The analysis board, showing what the analysis store holds; with [review] it reviews the game at once. */
@Serializable
data class AnalysisBoardRoute(val review: Boolean = false)

/** Solving puzzles in a [io.github.wizard302.chesswise.feature.puzzles.PuzzleMode], by its name. */
@Serializable
data class PuzzleRoute(val mode: String, val theme: String? = null, val setId: Long = 0)

@Serializable data object PuzzleThemesRoute

@Serializable data object PuzzleSetsRoute

/** The opening explorer, at the position after [moves] (UCI, separated by spaces). */
@Serializable
data class OpeningExplorerRoute(val moves: String = "")

/** All the app's courses. */
@Serializable data object CourseCatalogRoute

/** One course or repertoire of one's own, by its id. */
@Serializable
data class CourseRoute(val id: String)

/**
 * The opening trainer: learning new lines of the repertoire [id], or reviewing what is due in it
 * (with a null [id], in all of one's repertoires).
 */
@Serializable
data class OpeningTrainerRoute(val id: String? = null, val learn: Boolean = false)

@Serializable data object SettingsRoute

/** Downloadable networks for the engines. */
@Serializable data object DownloadsRoute

/** The sections of the bottom navigation bar, in display order. */
enum class TopLevelDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    PLAY(PlayRoute, R.string.nav_play, UiR.drawable.ic_chess_pawn),
    PUZZLES(PuzzlesRoute, R.string.nav_puzzles, UiR.drawable.ic_extension),
    LEARN(LearnRoute, R.string.nav_learn, UiR.drawable.ic_school),
    ANALYSIS(AnalysisRoute, R.string.nav_analysis, UiR.drawable.ic_analytics),
    MORE(MoreRoute, R.string.nav_more, UiR.drawable.ic_more_horiz),
}
