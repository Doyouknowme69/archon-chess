"""Streams Lichess open datasets from Hugging Face into 32-byte BulletFormat shards.

Supports:
  - Lichess/chess-position-evaluations (cp / mate filtered, deduplicated)
  - Lichess/chess-puzzles (tactical positions weighted with mate/cp bounds)

Requires `datasets` in Colab/PC: `pip install datasets`
"""

from __future__ import annotations

import argparse
import os
import sys
from typing import Optional

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bullet_format import encode_record


def score_to_result(score_cp: int) -> int:
    if score_cp >= 200:
        return 2
    if score_cp <= -200:
        return 0
    return 1


def extract_eval_cp(row: dict) -> Optional[int]:
    """Extracts STM-perspective centipawns from Lichess position-evaluations rows."""
    fen = row.get("fen", "")
    parts = fen.split()
    if len(parts) < 2:
        return None
    stm_white = parts[1] == "w"

    cp = row.get("cp")
    mate = row.get("mate")
    if cp is None and mate is None:
        # Handle nested evals list if present in schema variant.
        evals = row.get("evals")
        if evals and isinstance(evals, list):
            pvs = evals[0].get("pvs") or []
            if pvs:
                cp = pvs[0].get("cp")
                mate = pvs[0].get("mate")

    if mate is not None:
        # Drop forced mates too extreme for quiet eval stability unless within practical clamp.
        return None
    if cp is None:
        return None
    val = int(cp)
    if abs(val) > 2500:
        return None
    return val if stm_white else -val


def ingest_evals(out_path: str, max_records: int, min_depth: int) -> int:
    from datasets import load_dataset

    ds = load_dataset("Lichess/chess-position-evaluations", split="train", streaming=True)
    seen = set()
    written = 0

    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, "wb") as f:
        for row in ds:
            if written >= max_records:
                break
            fen = row.get("fen")
            if not fen:
                continue
            depth = row.get("depth")
            if depth is not None and int(depth) < min_depth:
                continue
            board_key = " ".join(fen.split()[:2])
            if board_key in seen:
                continue
            cp_stm = extract_eval_cp(row)
            if cp_stm is None:
                continue
            seen.add(board_key)
            if len(seen) > 2_000_000:
                seen.clear()
            f.write(encode_record(fen, cp_stm, score_to_result(cp_stm)))
            written += 1
            if written % 50_000 == 0:
                print(f"  [evals] {written:,}/{max_records:,}")
    return written


def ingest_puzzles(out_path: str, max_records: int, min_rating: int) -> int:
    from datasets import load_dataset

    ds = load_dataset("Lichess/chess-puzzles", split="train", streaming=True)
    written = 0

    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, "wb") as f:
        for row in ds:
            if written >= max_records:
                break
            fen = row.get("FEN") or row.get("fen")
            if not fen:
                continue
            rating = int(row.get("Rating") or row.get("rating") or 0)
            if rating < min_rating:
                continue
            # Tactical winning puzzle positions favor the side to move (after blunder).
            f.write(encode_record(fen, 350, 2))
            written += 1
            if written % 25_000 == 0:
                print(f"  [puzzles] {written:,}/{max_records:,}")
    return written


def main() -> None:
    parser = argparse.ArgumentParser(description="Stream Lichess HF data into BulletFormat shards")
    parser.add_argument("--source", choices=["evals", "puzzles"], required=True)
    parser.add_argument("--out", required=True, help="Output .bin shard path")
    parser.add_argument("--max-records", type=int, default=200_000)
    parser.add_argument("--min-depth", type=int, default=16, help="Min eval depth (evals source)")
    parser.add_argument("--min-rating", type=int, default=1500, help="Min puzzle rating (puzzles source)")
    args = parser.parse_args()

    if args.source == "evals":
        n = ingest_evals(args.out, args.max_records, args.min_depth)
    else:
        n = ingest_puzzles(args.out, args.max_records, args.min_rating)
    print(f"Wrote {n:,} records ({n * 32:,} bytes) -> {args.out}")


if __name__ == "__main__":
    main()
