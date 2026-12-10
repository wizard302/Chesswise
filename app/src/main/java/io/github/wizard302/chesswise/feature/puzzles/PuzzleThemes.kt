package io.github.wizard302.chesswise.feature.puzzles

import androidx.annotation.StringRes
import io.github.wizard302.chesswise.R

/** How the themes are grouped in the list. */
enum class ThemeGroup(@StringRes val title: Int, val themes: List<String>) {
    MOTIFS(
        R.string.puzzle_group_motifs,
        listOf(
            "fork", "pin", "skewer", "discoveredAttack", "discoveredCheck", "doubleCheck", "sacrifice", "deflection",
            "attraction", "clearance", "interference", "intermezzo", "capturingDefender", "hangingPiece", "trappedPiece",
            "xRayAttack", "quietMove", "defensiveMove", "zugzwang", "exposedKing", "kingsideAttack", "queensideAttack",
            "attackingF2F7", "advancedPawn", "collinearMove",
        ),
    ),
    MATES(R.string.puzzle_group_mates, listOf("mate", "mateIn1", "mateIn2", "mateIn3", "mateIn4")),
    MATE_PATTERNS(
        R.string.puzzle_group_mate_patterns,
        listOf(
            "backRankMate", "smotheredMate", "anastasiaMate", "arabianMate", "balestraMate", "blindSwineMate", "bodenMate",
            "cornerMate", "doubleBishopMate", "dovetailMate", "epauletteMate", "hookMate", "killBoxMate", "morphysMate",
            "operaMate", "pillsburysMate", "swallowstailMate", "triangleMate", "vukovicMate",
        ),
    ),
    SPECIAL_MOVES(R.string.puzzle_group_special_moves, listOf("castling", "enPassant", "promotion", "underPromotion")),
    PHASES(
        R.string.puzzle_group_phases,
        listOf(
            "opening", "middlegame", "endgame", "pawnEndgame", "knightEndgame", "bishopEndgame", "rookEndgame",
            "queenEndgame", "queenRookEndgame",
        ),
    ),
    GOALS(R.string.puzzle_group_goals, listOf("crushing", "advantage", "equality")),
    LENGTH(R.string.puzzle_group_length, listOf("oneMove", "short", "long", "veryLong")),
    ORIGIN(R.string.puzzle_group_origin, listOf("master", "masterVsMaster", "superGM")),
}

/** The name of a Lichess puzzle theme, or null for one the app does not know. */
@StringRes
fun themeName(theme: String): Int? = when (theme) {
    "advancedPawn" -> R.string.theme_advanced_pawn
    "advantage" -> R.string.theme_advantage
    "anastasiaMate" -> R.string.theme_anastasia_mate
    "arabianMate" -> R.string.theme_arabian_mate
    "attackingF2F7" -> R.string.theme_attacking_f2f7
    "attraction" -> R.string.theme_attraction
    "backRankMate" -> R.string.theme_back_rank_mate
    "balestraMate" -> R.string.theme_balestra_mate
    "bishopEndgame" -> R.string.theme_bishop_endgame
    "blindSwineMate" -> R.string.theme_blind_swine_mate
    "bodenMate" -> R.string.theme_boden_mate
    "capturingDefender" -> R.string.theme_capturing_defender
    "castling" -> R.string.theme_castling
    "clearance" -> R.string.theme_clearance
    "collinearMove" -> R.string.theme_collinear_move
    "cornerMate" -> R.string.theme_corner_mate
    "crushing" -> R.string.theme_crushing
    "defensiveMove" -> R.string.theme_defensive_move
    "deflection" -> R.string.theme_deflection
    "discoveredAttack" -> R.string.theme_discovered_attack
    "discoveredCheck" -> R.string.theme_discovered_check
    "doubleBishopMate" -> R.string.theme_double_bishop_mate
    "doubleCheck" -> R.string.theme_double_check
    "dovetailMate" -> R.string.theme_dovetail_mate
    "enPassant" -> R.string.theme_en_passant
    "endgame" -> R.string.theme_endgame
    "epauletteMate" -> R.string.theme_epaulette_mate
    "equality" -> R.string.theme_equality
    "exposedKing" -> R.string.theme_exposed_king
    "fork" -> R.string.theme_fork
    "hangingPiece" -> R.string.theme_hanging_piece
    "hookMate" -> R.string.theme_hook_mate
    "interference" -> R.string.theme_interference
    "intermezzo" -> R.string.theme_intermezzo
    "killBoxMate" -> R.string.theme_kill_box_mate
    "kingsideAttack" -> R.string.theme_kingside_attack
    "knightEndgame" -> R.string.theme_knight_endgame
    "long" -> R.string.theme_long
    "master" -> R.string.theme_master
    "masterVsMaster" -> R.string.theme_master_vs_master
    "mate" -> R.string.theme_mate
    "mateIn1" -> R.string.theme_mate_in_1
    "mateIn2" -> R.string.theme_mate_in_2
    "mateIn3" -> R.string.theme_mate_in_3
    "mateIn4" -> R.string.theme_mate_in_4
    "middlegame" -> R.string.theme_middlegame
    "morphysMate" -> R.string.theme_morphys_mate
    "oneMove" -> R.string.theme_one_move
    "opening" -> R.string.theme_opening
    "operaMate" -> R.string.theme_opera_mate
    "pawnEndgame" -> R.string.theme_pawn_endgame
    "pillsburysMate" -> R.string.theme_pillsburys_mate
    "pin" -> R.string.theme_pin
    "promotion" -> R.string.theme_promotion
    "queenEndgame" -> R.string.theme_queen_endgame
    "queenRookEndgame" -> R.string.theme_queen_rook_endgame
    "queensideAttack" -> R.string.theme_queenside_attack
    "quietMove" -> R.string.theme_quiet_move
    "rookEndgame" -> R.string.theme_rook_endgame
    "sacrifice" -> R.string.theme_sacrifice
    "short" -> R.string.theme_short
    "skewer" -> R.string.theme_skewer
    "smotheredMate" -> R.string.theme_smothered_mate
    "superGM" -> R.string.theme_super_gm
    "swallowstailMate" -> R.string.theme_swallowstail_mate
    "trappedPiece" -> R.string.theme_trapped_piece
    "triangleMate" -> R.string.theme_triangle_mate
    "underPromotion" -> R.string.theme_under_promotion
    "veryLong" -> R.string.theme_very_long
    "vukovicMate" -> R.string.theme_vukovic_mate
    "xRayAttack" -> R.string.theme_x_ray_attack
    "zugzwang" -> R.string.theme_zugzwang
    else -> null
}
