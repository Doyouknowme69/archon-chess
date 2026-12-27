"""Pure Python stdlib Gate 3 parity verifier (Python reference vs C++ SIMD archon-cli)."""

from __future__ import annotations

import argparse
import os
import struct
import subprocess
import sys
import zlib
from typing import List, Tuple

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bullet_format import parse_fen_pieces
from export_nnue import (
    EXPECTED_FILE_SIZE,
    FORMAT_VERSION,
    HEADER_STRUCT,
    HIDDEN_SIZE,
    INPUT_SIZE,
    OUTPUT_BUCKETS,
    QA,
    QB,
    SCALE,
)

# 50 diverse FENs covering openings, middlegames, endgames, castling, EP, promos, checks, imbalances.
PARITY_FENS = [
    "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1",
    "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1",
    "rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq c6 0 2",
    "rnbqkbnr/pp1ppppp/8/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq - 1 2",
    "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3",
    "r1bqkb1r/pppp1ppp/2n2n2/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4",
    "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R b KQkq - 0 5",
    "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
    "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
    "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
    "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
    "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10",
    "2rr3k/pp3pp1/1nnqbN1p/3pN3/2pP4/2P3Q1/PPB4P/R4RK1 w - - 0 1",
    "8/k7/3p4/p2P1p2/P2P1P2/8/8/K7 w - - 0 1",
    "r1bqk2r/pp2bppp/2n1pn2/3p4/2PP4/2N2NP1/PP2PPBP/R1BQK2R w KQkq - 2 7",
    "6k1/5ppp/4p3/8/8/2B5/5PPP/6K1 w - - 0 1",
    "r2q1rk1/1b2bppp/p2ppn2/1p6/3NPP2/2N1B3/PPPQ2PP/R3KB1R w KQ - 0 11",
    "4k3/8/3p4/3P4/8/8/4K3/8 w - - 0 1",
    "4k3/8/8/8/8/8/3Q4/4K3 w - - 0 1",
    "4k3/8/8/8/8/8/4Q3/4K3 b - - 0 1",
    "4k3/8/8/8/8/4N3/8/4K3 w - - 0 1",
    "4k3/8/8/8/8/4N3/8/4K3 b - - 0 1",
    "4k3/8/8/8/4P3/8/8/4K3 w - - 0 1",
    "4k3/8/8/8/4P3/8/8/4K3 b - - 0 1",
    "4k3/8/8/8/8/8/8/4K2R w - - 0 1",
    "4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1",
    "r3k2r/8/8/8/8/8/8/4K3 b kq - 0 1",
    "4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1",
    "4k3/8/8/8/3pP3/8/8/4K3 b - e3 0 1",
    "4k3/P7/8/8/8/8/7p/4K3 w - - 0 1",
    "r2q1rk1/ppp2ppp/2n5/3pPb2/1b1P4/2NB1N2/PPP2PPP/R1BQ1RK1 b - - 0 9",
    "r1b2rk1/pp1p1ppp/2n1pn2/q7/1bPP4/2N1PN2/PP3PPP/R1BQKB1R w KQ - 2 7",
    "r2qkb1r/pp2pppp/2n2n2/2pp4/3P1B2/2N1PN2/PPP2PPP/R2QKB1R b KQkq - 3 6",
    "3r2k1/pp3ppp/2n1b3/8/2B5/2P2N2/PP3PPP/3RR1K1 w - - 0 16",
    "2r2rk1/1p2qppp/p2pbn2/4p3/4P3/1NN1B3/PPP1QPPP/R2R2K1 b - - 0 14",
    "r1bq1rk1/ppp1bppp/2np1n2/4p3/2B1P3/2NP1N2/PPP2PPP/R1BQ1RK1 w - - 0 7",
    "5rk1/pp3ppp/2p5/8/2B5/4P3/PP3PPP/3R2K1 b - - 0 19",
    "8/5pk1/6p1/3R4/8/2r5/5PPP/6K1 w - - 0 32",
    "8/8/4kpp1/3p3p/3P3P/4KPP1/8/8 w - - 0 40",
    "2r3k1/5p1p/p2p2p1/1p1P4/1P2P3/P4P2/5KPP/2R5 w - - 0 28",
    "r4rk1/pbpn1ppp/1p2pn2/3p4/2PP4/2N1PN2/PPQ2PPP/R1B2RK1 w - - 0 10",
    "r1b1k2r/ppqn1ppp/2p1pn2/3p4/1bPP4/2N1PN2/PPQB1PPP/R3KB1R w KQkq - 4 8",
    "6k1/pp3p2/6p1/3p4/3P4/2P3P1/PP2QK1P/3q4 w - - 0 29",
    "1rbq1rk1/p1p2ppp/2p5/2b1P3/4Q3/2N5/PPP2PPP/R1B1K2R b KQ - 0 12",
    "r1bqk2r/ppp2ppp/2n5/3np3/1bB5/2N2N2/PPPP1PPP/R1BQK2R w KQkq - 0 7",
    "r3kb1r/pp3ppp/2n1bn2/2pp4/4P3/2N2N2/PPPPBPPP/R1BQ1RK1 w kq - 0 8",
    "4rrk1/1pp2ppp/p1np4/4p3/2B1P1b1/2NP1N2/PPP2PPP/R2QR1K1 w - - 0 11",
    "8/1p3k2/p4p2/3R4/3r4/P4P2/1P4K1/8 b - - 0 35",
    "4k3/8/1Q6/8/8/6q1/8/4K3 w - - 0 1",
    "r1b1kb1r/pppp1ppp/2n2n2/4p3/2B1P2q/2N5/PPPP1PPP/R1BQK1NR w KQkq - 4 5",
]
assert len(PARITY_FENS) == 50


def c_div_trunc(a: int, b: int) -> int:
    if a < 0:
        return -((-a) // b)
    return a // b


def load_nnue(path: str) -> Tuple[List[int], List[int], List[int], List[int]]:
    with open(path, "rb") as f:
        data = f.read()
    if len(data) != EXPECTED_FILE_SIZE:
        raise ValueError(f"Unexpected file size: {len(data)} != {EXPECTED_FILE_SIZE}")
    magic, ver, inp, hid, nb, qa, qb, scale, _flags, stored_crc = HEADER_STRUCT.unpack_from(data, 0)
    if (magic, ver, inp, hid, nb, qa, qb, scale) != (
        b"ARCH", FORMAT_VERSION, INPUT_SIZE, HIDDEN_SIZE, OUTPUT_BUCKETS, QA, QB, SCALE
    ):
        raise ValueError("Header mismatch")
    body = data[HEADER_STRUCT.size:]
    calc_crc = zlib.crc32(body) & 0xFFFFFFFF
    if calc_crc != stored_crc:
        raise ValueError(f"CRC mismatch: calc=0x{calc_crc:08x} stored=0x{stored_crc:08x}")

    off = 0
    n_ft_w = INPUT_SIZE * HIDDEN_SIZE
    ft_w = list(struct.unpack_from(f"<{n_ft_w}h", body, off)); off += n_ft_w * 2
    ft_b = list(struct.unpack_from(f"<{HIDDEN_SIZE}h", body, off)); off += HIDDEN_SIZE * 2
    n_out_w = OUTPUT_BUCKETS * HIDDEN_SIZE * 2
    out_w = list(struct.unpack_from(f"<{n_out_w}h", body, off)); off += n_out_w * 2
    out_b = list(struct.unpack_from(f"<{OUTPUT_BUCKETS}h", body, off))
    return ft_w, ft_b, out_w, out_b


def eval_fen_py(fen: str, net: Tuple[List[int], List[int], List[int], List[int]]) -> int:
    ft_w, ft_b, out_w, out_b = net
    stm, pieces = parse_fen_pieces(fen)
    nstm = 1 - stm

    acc = [list(ft_b), list(ft_b)]
    for color, pt, sq in pieces:
        for persp in (0, 1):
            rel_c = 0 if color == persp else 1
            rel_sq = sq if persp == 0 else (sq ^ 56)
            feat = rel_c * 384 + pt * 64 + rel_sq
            row_off = feat * HIDDEN_SIZE
            dst = acc[persp]
            for i in range(HIDDEN_SIZE):
                dst[i] += ft_w[row_off + i]

    pc = len(pieces)
    bucket = max(0, min(OUTPUT_BUCKETS - 1, (pc - 2) // 4))
    w_off = bucket * (HIDDEN_SIZE * 2)

    total = 0
    stm_acc = acc[stm]
    nstm_acc = acc[nstm]
    for i in range(HIDDEN_SIZE):
        v = stm_acc[i]
        if v < 0:
            v = 0
        elif v > QA:
            v = QA
        total += (v * v) * out_w[w_off + i]
    for i in range(HIDDEN_SIZE):
        v = nstm_acc[i]
        if v < 0:
            v = 0
        elif v > QA:
            v = QA
        total += (v * v) * out_w[w_off + HIDDEN_SIZE + i]

    eval_raw = c_div_trunc(total, QA) + out_b[bucket]
    scaled = c_div_trunc(eval_raw * SCALE, QA * QB)
    if scaled < -28000:
        return -28000
    if scaled > 28000:
        return 28000
    return scaled


def main() -> None:
    parser = argparse.ArgumentParser(description="Verify Python-vs-C++ NNUE parity across 50 FENs")
    parser.add_argument("--cli", required=True, help="Path to archon-cli binary")
    parser.add_argument("--nnue", required=True, help="Path to .nnue file")
    parser.add_argument("--max-err", type=int, default=3, help="Maximum allowed abs cp error")
    args = parser.parse_args()

    net = load_nnue(args.nnue)
    proc = subprocess.run(
        [args.cli, "nnue-eval-batch", args.nnue],
        input="\n".join(PARITY_FENS) + "\n",
        text=True,
        capture_output=True,
        check=True,
    )
    cpp_scores = [int(line.strip()) for line in proc.stdout.strip().splitlines() if line.strip()]
    if len(cpp_scores) != len(PARITY_FENS):
        raise RuntimeError(f"Expected {len(PARITY_FENS)} scores, got {len(cpp_scores)}")

    max_err = 0
    worst_info = ""
    for fen, cpp_s in zip(PARITY_FENS, cpp_scores):
        py_s = eval_fen_py(fen, net)
        err = abs(py_s - cpp_s)
        if err > max_err:
            max_err = err
            worst_info = f"{fen} (py={py_s} cpp={cpp_s})"

    ok = max_err <= args.max_err
    status = "PASS" if ok else "FAIL"
    print(f"[{status}] Python-vs-C++ parity over {len(PARITY_FENS)} FENs: max_abs_err={max_err} cp (limit={args.max_err})")
    if worst_info:
        print(f"       Worst: {worst_info}")
    print(f"       Sample: startpos py={eval_fen_py(PARITY_FENS[0], net)} cpp={cpp_scores[0]}, +Q={cpp_scores[18]}, +N={cpp_scores[20]}, +P={cpp_scores[22]}")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
