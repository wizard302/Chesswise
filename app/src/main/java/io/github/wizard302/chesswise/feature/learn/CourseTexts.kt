package io.github.wizard302.chesswise.feature.learn

import androidx.annotation.StringRes
import io.github.wizard302.chesswise.R

/** A course's name and description in the app's languages. */
class CourseText(@StringRes val name: Int, @StringRes val about: Int)

/**
 * Texts of the app's courses by course id (as in tools/openings/courses.tsv). Kept as explicit
 * references so that resource shrinking keeps them.
 */
val COURSE_TEXTS: Map<String, CourseText> = mapOf(
    "italian" to CourseText(R.string.course_italian, R.string.course_italian_about),
    "ruy-lopez" to CourseText(R.string.course_ruy_lopez, R.string.course_ruy_lopez_about),
    "scotch" to CourseText(R.string.course_scotch, R.string.course_scotch_about),
    "vienna" to CourseText(R.string.course_vienna, R.string.course_vienna_about),
    "kings-gambit" to CourseText(R.string.course_kings_gambit, R.string.course_kings_gambit_about),
    "vs-petrov" to CourseText(R.string.course_vs_petrov, R.string.course_vs_petrov_about),
    "vs-philidor" to CourseText(R.string.course_vs_philidor, R.string.course_vs_philidor_about),
    "open-sicilian" to CourseText(R.string.course_open_sicilian, R.string.course_open_sicilian_about),
    "alapin" to CourseText(R.string.course_alapin, R.string.course_alapin_about),
    "vs-french" to CourseText(R.string.course_vs_french, R.string.course_vs_french_about),
    "vs-caro-kann" to CourseText(R.string.course_vs_caro_kann, R.string.course_vs_caro_kann_about),
    "vs-scandinavian" to CourseText(R.string.course_vs_scandinavian, R.string.course_vs_scandinavian_about),
    "vs-pirc" to CourseText(R.string.course_vs_pirc, R.string.course_vs_pirc_about),
    "vs-alekhine" to CourseText(R.string.course_vs_alekhine, R.string.course_vs_alekhine_about),
    "queens-gambit" to CourseText(R.string.course_queens_gambit, R.string.course_queens_gambit_about),
    "london" to CourseText(R.string.course_london, R.string.course_london_about),
    "catalan" to CourseText(R.string.course_catalan, R.string.course_catalan_about),
    "vs-kings-indian" to CourseText(R.string.course_vs_kings_indian, R.string.course_vs_kings_indian_about),
    "vs-grunfeld" to CourseText(R.string.course_vs_grunfeld, R.string.course_vs_grunfeld_about),
    "vs-nimzo-indian" to CourseText(R.string.course_vs_nimzo_indian, R.string.course_vs_nimzo_indian_about),
    "vs-dutch" to CourseText(R.string.course_vs_dutch, R.string.course_vs_dutch_about),
    "vs-benoni" to CourseText(R.string.course_vs_benoni, R.string.course_vs_benoni_about),
    "english" to CourseText(R.string.course_english, R.string.course_english_about),
    "reti" to CourseText(R.string.course_reti, R.string.course_reti_about),
    "sicilian-najdorf" to CourseText(R.string.course_sicilian_najdorf, R.string.course_sicilian_najdorf_about),
    "sicilian-dragon" to CourseText(R.string.course_sicilian_dragon, R.string.course_sicilian_dragon_about),
    "sicilian-sveshnikov" to CourseText(R.string.course_sicilian_sveshnikov, R.string.course_sicilian_sveshnikov_about),
    "sicilian-accelerated-dragon" to CourseText(R.string.course_sicilian_accelerated_dragon, R.string.course_sicilian_accelerated_dragon_about),
    "open-games-black" to CourseText(R.string.course_open_games_black, R.string.course_open_games_black_about),
    "petrov" to CourseText(R.string.course_petrov, R.string.course_petrov_about),
    "french" to CourseText(R.string.course_french, R.string.course_french_about),
    "caro-kann" to CourseText(R.string.course_caro_kann, R.string.course_caro_kann_about),
    "scandinavian" to CourseText(R.string.course_scandinavian, R.string.course_scandinavian_about),
    "pirc" to CourseText(R.string.course_pirc, R.string.course_pirc_about),
    "alekhine" to CourseText(R.string.course_alekhine, R.string.course_alekhine_about),
    "queens-gambit-declined" to CourseText(R.string.course_queens_gambit_declined, R.string.course_queens_gambit_declined_about),
    "slav" to CourseText(R.string.course_slav, R.string.course_slav_about),
    "queens-gambit-accepted" to CourseText(R.string.course_queens_gambit_accepted, R.string.course_queens_gambit_accepted_about),
    "kings-indian" to CourseText(R.string.course_kings_indian, R.string.course_kings_indian_about),
    "grunfeld" to CourseText(R.string.course_grunfeld, R.string.course_grunfeld_about),
    "nimzo-indian" to CourseText(R.string.course_nimzo_indian, R.string.course_nimzo_indian_about),
    "queens-indian" to CourseText(R.string.course_queens_indian, R.string.course_queens_indian_about),
    "dutch" to CourseText(R.string.course_dutch, R.string.course_dutch_about),
    "benko" to CourseText(R.string.course_benko, R.string.course_benko_about),
    "vs-london" to CourseText(R.string.course_vs_london, R.string.course_vs_london_about),
    "vs-english" to CourseText(R.string.course_vs_english, R.string.course_vs_english_about),
    "vs-reti" to CourseText(R.string.course_vs_reti, R.string.course_vs_reti_about),
)
