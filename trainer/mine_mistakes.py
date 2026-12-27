"""Mistake miner (pure Python stdlib + archon-cli).

Scans PGN files (exported from ARCHON Android app or any standard PGN),
evaluates each position with `archon-cli`, flags eval cliffs >= threshold cp
(default 150 cp), re-searches deeper for the corrected best move & score, and
writes 32-byte BulletFormat records with 4x oversampling for hard mistakes.
"""

from __future__ import annotations

import argparse
import os
import re
import subprocess
import sys
from typing import List, Tuple

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bullet_format import encode_record

TAG_RE = re.compile(r'\[([A-Za-z0-9_]+)\s+"([^"]*)"\]')
COMMENT_RE = re.compile(r"\{[^}]*\}")
NAG_RE = re.compile(r"\$\d+")
RESULT_TOKENS = {"1-0", "0-1", "1/2-1/2", "*"}
MOVE_NUM_RE = re.compile(r"^\d+\.+$")


def strip_variations(text: str) -> str:
    out: List[str] = []
    depth = 0
    for ch in text:
        if ch == "(":
            depth += 1
        elif ch == ")":
            depth = max(0, depth - 1)
        elif depth == 0:
            out.append(ch)
    return "".join(out)


def parse_pgn_games(pgn_text: str) -> List[Tuple[dict, List[str]]]:
    games: List[Tuple[dict, List[str]]] = []
    blocks = re.split(r'\n\s*\n(?=\[)', pgn_text.strip())
    for block in blocks:
        block = block.strip()
        if not block:
            continue
        headers = {k: v for k, v in TAG_RE.findall(block)}
        movetext = TAG_RE.sub(" ", block)
        movetext = COMMENT_RE.sub(" ", movetext)
        movetext = strip_variations(movetext)
        movetext = NAG_RE.sub(" ", movetext)
        tokens: List[str] = []
        for raw in movetext.split():
            tok = raw.strip()
            if not tok or tok in RESULT_TOKENS or MOVE_NUM_RE.match(tok):
                continue
            # Strip attached move numbers like "1.e4" or "12...Nf6"
            tok = re.sub(r"^\d+\.+", "", tok)
            tok = tok.rstrip("!?")
            if tok and tok not in RESULT_TOKENS:
                tokens.append(tok)
        if tokens:
            games.append((headers, tokens))
    return games


def san_tokens_to_fens_and_uci(cli: str, start_fen: str, tokens: List[str]) -> List[Tuple[str, str]]:
    args = [cli, "pgn-to-uci"]
    if start_fen:
        args.append(start_fen)
    proc = subprocess.run(
        args,
        input=" ".join(tokens) + "\n",
        text=True,
        capture_output=True,
        check=True,
    )
    pairs: List[Tuple[str, str]] = []
    for line in proc.stdout.splitlines():
        if "\t" not in line:
            continue
        fen, uci = line.split("\t", 1)
        pairs.append((fen.strip(), uci.strip()))
    return pairs


def uci_search_score(cli_proc: subprocess.Popen, fen: str, depth: int) -> Tuple[str, int]:
    assert cli_proc.stdin and cli_proc.stdout
    cli_proc.stdin.write(f"position fen {fen}\ngo depth {depth}\n")
    cli_proc.stdin.flush()

    last_cp = 0
    best_move = "0000"
    while True:
        line = cli_proc.stdout.readline()
        if not line:
            break
        parts = line.strip().split()
        if not parts:
            continue
        if parts[0] == "info" and "score" in parts:
            s_idx = parts.index("score")
            if s_idx + 2 < len(parts):
                kind, val_s = parts[s_idx + 1], parts[s_idx + 2]
                if kind == "cp":
                    last_cp = int(val_s)
                elif kind == "mate":
                    m = int(val_s)
                    last_cp = 3000 if m > 0 else -3000
        elif parts[0] == "bestmove":
            if len(parts) >= 2:
                best_move = parts[1]
            break
    return best_move, last_cp


def result_for_stm(fen: str, pgn_result: str, fallback_cp: int) -> int:
    stm_white = fen.split()[1] == "w"
    if pgn_result == "1-0":
        return 2 if stm_white else 0
    if pgn_result == "0-1":
        return 0 if stm_white else 2
    if pgn_result == "1/2-1/2":
        return 1
    if fallback_cp >= 200:
        return 2
    if fallback_cp <= -200:
        return 0
    return 1


def mine_mistakes(
    cli: str,
    pgn_path: str,
    out_path: str,
    nnue_path: str = "",
    threshold_cp: int = 150,
    scan_depth: int = 5,
    research_depth: int = 7,
    oversample: int = 4,
) -> Tuple[int, int]:
    with open(pgn_path, "r", encoding="utf-8", errors="replace") as f:
        games = parse_pgn_games(f.read())
    if not games:
        print("No games parsed from PGN")
        return 0, 0

    proc = subprocess.Popen(
        [cli, "uci"],
        stdin=subprocess.PIPE,
        stdout=subprocess.PIPE,
        text=True,
        bufsize=1,
    )
    assert proc.stdin and proc.stdout
    proc.stdin.write("uci\nsetoption name Threads value 1\nsetoption name Hash value 32\n")
    if nnue_path:
        proc.stdin.write(f"setoption name EvalFile value {nnue_path}\nsetoption name UseNNUE value true\n")
    proc.stdin.write("isready\n")
    proc.stdin.flush()
    while True:
        line = proc.stdout.readline()
        if not line or "readyok" in line:
            break

    mistakes_found = 0
    records_written = 0
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, "wb") as out_f:
        for headers, tokens in games:
            start_fen = headers.get("FEN", "")
            pgn_res = headers.get("Result", "*")
            plies = san_tokens_to_fens_and_uci(cli, start_fen, tokens)
            if len(plies) < 2:
                continue

            for idx in range(len(plies) - 1):
                fen_before, _played_uci = plies[idx]
                fen_after, _ = plies[idx + 1]

                best_m, best_cp = uci_search_score(proc, fen_before, scan_depth)
                if best_m == "0000":
                    continue
                _, after_opp_cp = uci_search_score(proc, fen_after, max(2, scan_depth - 1))
                played_cp = -after_opp_cp
                drop = best_cp - played_cp

                if drop >= threshold_cp:
                    # Re-search deeper to confirm corrected score.
                    _, deep_cp = uci_search_score(proc, fen_before, research_depth)
                    stm_res = result_for_stm(fen_before, pgn_res, deep_cp)
                    rec = encode_record(fen_before, deep_cp, stm_res, ply=idx)
                    for _ in range(max(1, oversample)):
                        out_f.write(rec)
                        records_written += 1
                    mistakes_found += 1

    proc.stdin.write("quit\n")
    proc.stdin.flush()
    proc.wait(timeout=10)
    return mistakes_found, records_written


def main() -> None:
    parser = argparse.ArgumentParser(description="Mine >=150 cp mistakes from PGN into 4x oversampled BulletFormat shard")
    parser.add_argument("--cli", required=True, help="Path to archon-cli")
    parser.add_argument("--pgn", required=True, help="Input PGN file")
    parser.add_argument("--out", required=True, help="Output .bin shard path")
    parser.add_argument("--nnue", default="", help="Optional .nnue file for eval")
    parser.add_argument("--threshold", type=int, default=150, help="Eval cliff threshold in cp")
    parser.add_argument("--scan-depth", type=int, default=5)
    parser.add_argument("--research-depth", type=int, default=7)
    parser.add_argument("--oversample", type=int, default=4)
    args = parser.parse_args()

    mistakes, written = mine_mistakes(
        args.cli,
        args.pgn,
        args.out,
        nnue_path=args.nnue,
        threshold_cp=args.threshold,
        scan_depth=args.scan_depth,
        research_depth=args.research_depth,
        oversample=args.oversample,
    )
    print(f"[PASS] mine_mistakes: found={mistakes} cliffs (>= {args.threshold} cp), wrote={written} records ({written * 32} bytes) -> {args.out}")


if __name__ == "__main__":
    main()
