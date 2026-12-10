#!/usr/bin/env python3
"""Builds the puzzle asset from the Lichess puzzle database (CC0).

Usage (from the repository root; needs only the Python standard library and the `zstd` tool):

    curl -O https://database.lichess.org/lichess_db_puzzle.csv.zst
    python3 tools/puzzles/build.py lichess_db_puzzle.csv.zst app/src/main/assets/puzzles.tsv

The dump changes every month, so the script prints its SHA-256: write it, with the dump's date,
into THIRD_PARTY_NOTICES.md together with the new asset.

Selection, in the spirit of MoveAPiece's PUZZLE_PROVENANCE.md:
  * well-established puzzles: rating deviation <= 80, played >= 500 times, popularity >= 85,
    at most 4 moves for the solver, rating 400-2999;
  * an equal number from every 100-point rating band (the cap is chosen to reach TARGET),
    picked by the SHA-256 of the puzzle id so that reruns on newer dumps change little;
  * bands that run short (the easy end) are topped up from a looser filter, and so is every
    theme with fewer than MIN_PER_THEME puzzles.

Output: a header line "#themes<TAB>name name ..." (all themes, alphabetical), then one puzzle per
line, sorted by rating: "id<TAB>FEN<TAB>moves<TAB>rating<TAB>theme indices". As in the dump, the
FEN is the position before the opponent's move and the UCI moves start with that move.
"""
import csv
import collections
import hashlib
import io
import subprocess
import sys
from pathlib import Path

TARGET = 100_000
MIN_PER_THEME = 200
MIN_RATING, MAX_RATING = 400, 2999
MAX_PLIES = 8  # the opponent's move plus four moves of the solver and three replies


def strict(p):
    return p["rd"] <= 80 and p["plays"] >= 500 and p["popularity"] >= 85


def loose(p):
    return p["rd"] <= 110 and p["plays"] >= 100 and p["popularity"] >= 70


def read(path):
    with subprocess.Popen(["zstd", "-dc", str(path)], stdout=subprocess.PIPE) as zstd:
        for row in csv.DictReader(io.TextIOWrapper(zstd.stdout, encoding="utf-8", newline="")):
            moves = row["Moves"].split()
            rating = int(row["Rating"])
            if len(moves) > MAX_PLIES or len(moves) % 2 or not MIN_RATING <= rating <= MAX_RATING:
                continue
            yield {
                "id": row["PuzzleId"],
                "fen": row["FEN"],
                "moves": row["Moves"],
                "rating": rating,
                "rd": int(row["RatingDeviation"]),
                "popularity": int(row["Popularity"]),
                "plays": int(row["NbPlays"]),
                "themes": row["Themes"].split(),
                "key": hashlib.sha256(row["PuzzleId"].encode()).digest(),
            }
        if zstd.wait() != 0:
            sys.exit("zstd failed")


def main() -> None:
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    dump, out = Path(sys.argv[1]), Path(sys.argv[2])
    digest = hashlib.sha256(dump.read_bytes()).hexdigest()

    good, fallback = collections.defaultdict(list), collections.defaultdict(list)
    all_themes = set()
    for p in read(dump):
        all_themes.update(p["themes"])
        band = p["rating"] // 100
        if strict(p):
            good[band].append(p)
        elif loose(p):
            fallback[band].append(p)
    for bands in (good, fallback):
        for puzzles in bands.values():
            puzzles.sort(key=lambda p: p["key"])

    def take(cap):
        chosen = {}
        for band in set(good) | set(fallback):
            pool = good[band][:cap]
            pool += fallback[band][: cap - len(pool)]
            for p in pool:
                chosen[p["id"]] = p
        return chosen

    low, high = 1, 50_000
    while low < high:  # the smallest cap that reaches TARGET
        mid = (low + high) // 2
        if len(take(mid)) >= TARGET:
            high = mid
        else:
            low = mid + 1
    cap = low
    chosen = take(cap)

    counts = collections.Counter(t for p in chosen.values() for t in p["themes"])
    ordered = [sorted((p for ps in bands.values() for p in ps), key=lambda p: p["key"]) for bands in (good, fallback)]
    topped = 0
    for theme in sorted(all_themes):
        missing = MIN_PER_THEME - counts[theme]
        for p in (p for puzzles in ordered for p in puzzles):
            if missing <= 0:
                break
            if theme in p["themes"] and p["id"] not in chosen:
                chosen[p["id"]] = p
                counts.update(p["themes"])
                missing -= 1
                topped += 1

    themes = sorted(all_themes)
    index = {t: i for i, t in enumerate(themes)}
    rows = sorted(chosen.values(), key=lambda p: (p["rating"], p["key"]))
    out.parent.mkdir(parents=True, exist_ok=True)
    with out.open("w", encoding="utf-8", newline="\n") as f:
        f.write("#themes\t" + " ".join(themes) + "\n")
        for p in rows:
            ids = " ".join(str(index[t]) for t in sorted(p["themes"], key=index.get))
            f.write(f"{p['id']}\t{p['fen']}\t{p['moves']}\t{p['rating']}\t{ids}\n")

    print(f"dump sha256 {digest}")
    print(f"{len(rows)} puzzles ({topped} added for rare themes), cap {cap} per 100-point band")
    print("bands:", " ".join(f"{b * 100}:{n}" for b, n in sorted(collections.Counter(p['rating'] // 100 for p in rows).items())))
    print("rarest themes:", ", ".join(f"{t} {counts[t]}" for t in sorted(themes, key=counts.get)[:8]))


if __name__ == "__main__":
    main()
