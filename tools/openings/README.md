# Opening data

Makes the app's opening assets. None of this goes into the APK.

| Asset | Made by |
|---|---|
| `app/src/main/assets/openings.tsv` | `fetch.py` — opening names from lichess chess-openings (CC0), pinned commit |
| `app/src/main/assets/opening_stats.bin` | `opening-builder count` + `stats` — move statistics from the Lichess game database (CC0) |
| `app/src/main/assets/courses.pgn` | `opening-builder courses` — course trees from the statistics, checked by Stockfish |

## Opening names

    python3 tools/openings/fetch.py

## Move statistics

The Gradle module `:tools:opening-builder` (this directory) is a command-line tool on `:core:chess`.

    ./gradlew :tools:opening-builder:installDist
    B=tools/openings/build/install/opening-builder/bin/opening-builder

1. Count the moves of the first few gigabytes of a monthly dump. The dump is a series of
   zstd frames, so any prefix of it decompresses; the last game may be cut, which is fine.

       curl -r 0-2999999999 https://database.lichess.org/standard/lichess_db_standard_rated_2026-11.pgn.zst \
         | zstd -dc | $B count edges.bin

   Only standard games from the starting position count, rated, with an average rating of
   1800 and up (`--min-elo`) and an estimated duration of at least three minutes (no bullet),
   the first 30 plies of each (`--max-plies`). Counts are kept per (position, move), positions
   by Zobrist hash, so transpositions meet. Memory stays bounded by lossy counting.

2. Write the asset, keeping moves played at least `--min-games` times:

       $B stats edges.bin app/src/main/assets/opening_stats.bin   # --min-games 5

   The format ("CWOS", version 1) is a depth-first tree of moves with their white/draw/black
   counts; positions are not stored but replayed when the file is read
   (`core/openings/OpeningStats.kt`).

## Courses

`courses.tsv` lists the courses: id, side, and the moves that lead into each (one or more
prefixes, separated by `|`). Names and descriptions are in `app/src/main/res/values*/strings_courses.xml`
and `app/.../feature/learn/CourseTexts.kt`, keyed by id.

    $B courses app/src/main/assets/opening_stats.bin tools/openings/courses.tsv app/src/main/assets/courses.pgn \
      --engine /path/to/stockfish --cache evals.tsv --depth 16

For the side that learns, the tool picks the most played move (of those played at least 30 times)
that Stockfish rates no more than
0.3 pawns worse than its best; for the opponent, every reply with at least 10 % of the games
(up to four), while the line keeps at least 1 % of the games reaching the course's start, up to
22 plies (`CourseShape` in `core/openings/CourseBuilder.kt`). Evaluations are cached by position
in `--cache`, so a second run is quick.

Any UCI Stockfish for the PC works, such as a distribution's package. The bundled courses were
built at depth 16 with the same Stockfish the app carries (`sf_19` with the small-network patch),
compiled for the PC with `ARCH=x86-64-avx2`, the way `engines/stockfish/build.gradle.kts` does
it for Android (apply the patch in a copy outside this repository: see the note on
`GIT_CEILING_DIRECTORIES` there).
