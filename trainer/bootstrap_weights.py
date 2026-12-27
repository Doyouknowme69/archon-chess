"""Pure Python stdlib bootstrap generator for archon-default.nnue.

Distills ARCHON's exact PeSTO tapered MG/EG material + PST tables into the
(768 -> 512) x 2 -> 1 SCReLU architecture with 8 output buckets using the exact
linear identity:
    SCReLU(128 + d) - SCReLU(128 - d) = 512 * d   for all |d| <= 127.

Zero PyTorch/numpy required — runs directly on Android/Termux.
"""

from __future__ import annotations

import argparse
import os
import random
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from export_nnue import (
    EXPECTED_FILE_SIZE,
    HIDDEN_SIZE,
    INPUT_SIZE,
    OUTPUT_BUCKETS,
    QA,
    QB,
    SCALE,
    write_nnue,
)

# Exact PeSTO values from engine/src/eval.cpp (indexed a8=0 .. h1=63).
MG_VALUE = [82, 337, 365, 477, 1025, 0]
EG_VALUE = [94, 281, 297, 512, 936, 0]

MG_PST = [
    [
          0,   0,   0,   0,   0,   0,   0,   0,
         98, 134,  61,  95,  68, 126,  34, -11,
         -6,   7,  26,  31,  65,  56,  25, -20,
        -14,  13,   6,  21,  23,  12,  17, -23,
        -27,  -2,  -5,  12,  17,   6,  10, -25,
        -26,  -4,  -4, -10,   3,   3,  33, -12,
        -35,  -1, -20, -23, -15,  24,  38, -22,
          0,   0,   0,   0,   0,   0,   0,   0,
    ],
    [
        -167, -89, -34, -49,  61, -97, -15, -107,
         -73, -41,  72,  36,  23,  62,   7,  -17,
         -47,  60,  37,  65,  84, 129,  73,   44,
          -9,  17,  19,  53,  37,  69,  18,   22,
         -13,   4,  16,  13,  28,  19,  21,   -8,
         -23,  -9,  12,  10,  19,  17,  25,  -16,
         -29, -53, -12,  -3,  -1,  18, -14,  -19,
        -105, -21, -58, -33, -17, -28, -19,  -23,
    ],
    [
        -29,   4, -82, -37, -25, -42,   7,  -8,
        -26,  16, -18, -13,  30,  59,  18, -47,
        -16,  37,  43,  40,  35,  50,  37,  -2,
         -4,   5,  19,  50,  37,  37,   7,  -2,
         -6,  13,  13,  26,  34,  12,  10,   4,
          0,  15,  15,  15,  14,  27,  18,  10,
          4,  15,  16,   0,   7,  21,  33,   1,
        -33,  -3, -14, -21, -13, -12, -39, -21,
    ],
    [
         32,  42,  32,  51,  63,   9,  31,  43,
         27,  32,  58,  62,  80,  67,  26,  44,
         -5,  19,  26,  36,  17,  45,  61,  16,
        -24, -11,   7,  26,  24,  35,  -8, -20,
        -36, -26, -12,  -1,   9,  -7,   6, -23,
        -45, -25, -16, -17,   3,   0,  -5, -33,
        -44, -16, -20,  -9,  -1,  11,  -6, -71,
        -19, -13,   1,  17,  16,   7, -37, -26,
    ],
    [
        -28,   0,  29,  12,  59,  44,  43,  45,
        -24, -39,  -5,   1, -16,  57,  28,  54,
        -13, -17,   7,   8,  29,  56,  47,  57,
        -27, -27, -16, -16,  -1,  17,  -2,   1,
         -9, -26,  -9, -10,  -2,  -4,   3,  -3,
        -14,   2, -11,  -2,  -5,   2,  14,   5,
        -35,  -8,  11,   2,   8,  15,  -3,   1,
         -1, -18,  -9,  10, -15, -25, -31, -50,
    ],
    [
        -65,  23,  16, -15, -56, -34,   2,  13,
         29,  -1, -20,  -7,  -8,  -4, -38, -29,
         -9,  24,   2, -16, -20,   6,  22, -22,
        -17, -20, -12, -27, -30, -25, -14, -36,
        -49,  -1, -27, -39, -46, -44, -33, -51,
        -14, -14, -22, -46, -44, -30, -15, -27,
          1,   7,  -8, -64, -43, -16,   9,   8,
        -15,  36,  12, -54,   8, -28,  24,  14,
    ],
]

EG_PST = [
    [
          0,   0,   0,   0,   0,   0,   0,   0,
        178, 173, 158, 134, 147, 132, 165, 187,
         94, 100,  85,  67,  56,  53,  82,  84,
         32,  24,  13,   5,  -2,   4,  17,  17,
         13,   9,  -3,  -7,  -7,  -8,   3,  -1,
          4,   7,  -6,   1,   0,  -5,  -1,  -8,
         13,   8,   8,  10,  13,   0,   2,  -7,
          0,   0,   0,   0,   0,   0,   0,   0,
    ],
    [
        -58, -38, -13, -28, -31, -27, -63, -99,
        -25,  -8, -25,  -2,  -9, -25, -24, -52,
        -24, -20,  10,   9,  -1,  -9, -19, -41,
        -17,   3,  22,  22,  22,  11,   8, -18,
        -18,  -6,  16,  25,  16,  17,   4, -18,
        -23,  -3,  -1,  15,  10,  -3, -20, -22,
        -42, -20, -10,  -5,  -2, -20, -23, -44,
        -29, -51, -23, -15, -22, -18, -50, -64,
    ],
    [
        -14, -21, -11,  -8,  -7,  -9, -17, -24,
         -8,  -4,   7, -12,  -3, -13,  -4, -14,
          2,  -8,   0,  -1,  -2,   6,   0,   4,
         -3,   9,  12,   9,  14,  10,   3,   2,
         -6,   3,  13,  19,   7,  10,  -3,  -9,
        -12,  -3,   8,  10,  13,   3,  -7, -15,
        -14, -18,  -7,  -1,   4,  -9, -15, -27,
        -23,  -9, -23,  -5,  -9, -16,  -5, -17,
    ],
    [
         13,  10,  18,  15,  12,  12,   8,   5,
         11,  13,  13,  11,  -3,   3,   8,   3,
          7,   7,   7,   5,   4,  -3,  -5,  -3,
          4,   3,  13,   1,   2,   1,  -1,   2,
          3,   5,  8,   4,  -5,  -6,  -8, -11,
         -4,   0,  -5,  -1,  -7, -12,  -8, -16,
         -6,  -6,   0,   2,  -9,  -9, -11,  -3,
         -9,   2,   3,  -1,  -5, -13,   4, -20,
    ],
    [
         -9,  22,  22,  27,  27,  19,  10,  20,
        -17,  20,  32,  41,  58,  25,  30,   0,
        -20,   6,   9,  49,  47,  35,  19,   9,
          3,  22,  24,  45,  57,  40,  57,  36,
        -18,  28,  19,  47,  31,  34,  39,  23,
        -16, -27,  15,   6,   9,  17,  10,   5,
        -22, -23, -30, -16, -16, -23, -36, -32,
        -33, -28, -22, -43,  -5, -32, -20, -41,
    ],
    [
        -74, -35, -18, -18, -11,  15,   4, -17,
        -12,  17,  14,  17,  17,  38,  23,  11,
         10,  17,  23,  15,  20,  45,  44,  13,
         -8,  22,  24,  27,  26,  33,  26,   3,
        -18,  -4,  21,  24,  27,  23,   9, -11,
        -19,  -3,  11,  21,  23,  16,   7,  -9,
        -27, -11,   4,  13,  14,   4,  -5, -17,
        -53, -34, -21, -11, -28, -14, -24, -43,
    ],
]

# Pair allocations for material units (div = 2 cp/unit -> zero saturation for normal material).
MAT_PAIR_COUNTS = [4, 4, 4, 6, 10, 0]  # P, N, B, R, Q, K -> sum = 28 pairs (56 neurons) per phase


def split_int(total: int, chunks: int) -> list[int]:
    base, rem = divmod(total, chunks)
    return [base + (1 if i < rem else 0) for i in range(chunks)]


def build_pesto_nnue(out_path: str) -> int:
    ft_weights = [0] * (INPUT_SIZE * HIDDEN_SIZE)
    ft_bias = [0] * HIDDEN_SIZE
    out_weights = [0] * (OUTPUT_BUCKETS * HIDDEN_SIZE * 2)
    out_bias = [0] * OUTPUT_BUCKETS

    def set_ft(feat: int, neuron: int, val: int) -> None:
        ft_weights[feat * HIDDEN_SIZE + neuron] = val

    def set_out(bucket: int, neuron: int, val: int) -> None:
        out_weights[bucket * (HIDDEN_SIZE * 2) + neuron] = val

    # 1. MG square-PST pairs: neurons 0..127 (64 pairs)
    # 2. EG square-PST pairs: neurons 128..255 (64 pairs)
    for sq in range(64):
        ft_bias[2 * sq] = 128
        ft_bias[2 * sq + 1] = 128
        ft_bias[128 + 2 * sq] = 128
        ft_bias[128 + 2 * sq + 1] = 128

    for pt in range(6):
        for rel_sq in range(64):
            feat = pt * 64 + rel_sq  # rel_color = 0 (own pieces)
            pesto_idx = rel_sq ^ 56  # PeSTO tables indexed a8=0..h1=63
            mg_d = round(MG_PST[pt][pesto_idx] / 2.0)
            eg_d = round(EG_PST[pt][pesto_idx] / 2.0)
            mg_pos = 2 * rel_sq
            eg_pos = 128 + 2 * rel_sq
            set_ft(feat, mg_pos, mg_d)
            set_ft(feat, mg_pos + 1, -mg_d)
            set_ft(feat, eg_pos, eg_d)
            set_ft(feat, eg_pos + 1, -eg_d)

    # 3. MG material pairs: neurons 256..311 (28 pairs)
    # 4. EG material pairs: neurons 312..367 (28 pairs)
    mg_mat_neurons: list[tuple[int, int]] = []
    eg_mat_neurons: list[tuple[int, int]] = []
    cursor_mg = 256
    cursor_eg = 312
    for pt in range(5):
        n_pairs = MAT_PAIR_COUNTS[pt]
        mg_parts = split_int(round(MG_VALUE[pt] / 2.0), n_pairs)
        eg_parts = split_int(round(EG_VALUE[pt] / 2.0), n_pairs)
        for k in range(n_pairs):
            pm, nm = cursor_mg + 2 * k, cursor_mg + 2 * k + 1
            pe, ne = cursor_eg + 2 * k, cursor_eg + 2 * k + 1
            ft_bias[pm] = ft_bias[nm] = 128
            ft_bias[pe] = ft_bias[ne] = 128
            mg_mat_neurons.append((pm, nm))
            eg_mat_neurons.append((pe, ne))
            for rel_sq in range(64):
                feat = pt * 64 + rel_sq
                set_ft(feat, pm, mg_parts[k])
                set_ft(feat, nm, -mg_parts[k])
                set_ft(feat, pe, eg_parts[k])
                set_ft(feat, ne, -eg_parts[k])
        cursor_mg += 2 * n_pairs
        cursor_eg += 2 * n_pairs

    assert cursor_mg == 312 and cursor_eg == 368

    # 5. Spare trainable neurons 368..511: tiny zero-mean symmetry-breaking init, out_w = 0.
    rng = random.Random(20261227)
    for feat in range(INPUT_SIZE):
        base = feat * HIDDEN_SIZE
        for n in range(368, HIDDEN_SIZE):
            ft_weights[base + n] = rng.randint(-4, 4)

    # 6. Output weights across 8 piece-count buckets (t=0 endgame .. t=1 opening).
    # Exact scale for div = 2 cp/unit: w_full = 2 * QA * QA * QB / (512 * SCALE) = 40.64453125
    w_full = (2.0 * QA * QA * QB) / (512.0 * SCALE)
    tempo_bias = round(12.0 * QA * QB / SCALE)  # +12 cp tempo

    for b in range(OUTPUT_BUCKETS):
        t = b / float(OUTPUT_BUCKETS - 1)
        mg_w = round(w_full * t)
        eg_w = round(w_full * (1.0 - t))

        # PST pairs
        for sq in range(64):
            mp, mn = 2 * sq, 2 * sq + 1
            ep, en = 128 + 2 * sq, 128 + 2 * sq + 1
            set_out(b, mp, mg_w)
            set_out(b, mn, -mg_w)
            set_out(b, HIDDEN_SIZE + mp, -mg_w)
            set_out(b, HIDDEN_SIZE + mn, mg_w)

            set_out(b, ep, eg_w)
            set_out(b, en, -eg_w)
            set_out(b, HIDDEN_SIZE + ep, -eg_w)
            set_out(b, HIDDEN_SIZE + en, eg_w)

        # Material pairs
        for pm, nm in mg_mat_neurons:
            set_out(b, pm, mg_w)
            set_out(b, nm, -mg_w)
            set_out(b, HIDDEN_SIZE + pm, -mg_w)
            set_out(b, HIDDEN_SIZE + nm, mg_w)
        for pe, ne in eg_mat_neurons:
            set_out(b, pe, eg_w)
            set_out(b, ne, -eg_w)
            set_out(b, HIDDEN_SIZE + pe, -eg_w)
            set_out(b, HIDDEN_SIZE + ne, eg_w)

        out_bias[b] = tempo_bias

    return write_nnue(out_path, ft_weights, ft_bias, out_weights, out_bias)


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate bootstrap PeSTO-distilled archon-default.nnue")
    parser.add_argument(
        "--out",
        default="android/app/src/main/assets/archon-default.nnue",
        help="Output .nnue path",
    )
    args = parser.parse_args()
    crc = build_pesto_nnue(args.out)
    print(f"Generated {args.out} ({EXPECTED_FILE_SIZE} bytes, crc=0x{crc:08x})")


if __name__ == "__main__":
    main()
