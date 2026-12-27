"""Exact 32-byte BulletFormat encoder/decoder (pure Python stdlib).

Layout (little-endian, 32 bytes exact):
  - occ     : uint64  (8B)  occupied bitboard, rank-flipped if original STM is Black
  - pcs     : uint8[16] (16B) 4-bit piece nibbles (color_bit<<3 | piece_type),
                              ordered by ascending set bit of `occ` (color 0=STM, 1=NSTM;
                              piece_type 0=P, 1=N, 2=B, 3=R, 4=Q, 5=K)
  - score   : int16   (2B)  centipawns from STM perspective
  - result  : uint8   (1B)  0=loss, 1=draw, 2=win from STM perspective
  - ksq     : uint8   (1B)  STM king square (rank-flipped if Black)
  - opp_ksq : uint8   (1B)  NSTM king square (rank-flipped if Black)
  - extra   : uint8[3] (3B) metadata / reserved
"""

from __future__ import annotations

import struct
from typing import Iterator, List, Tuple

RECORD_STRUCT = struct.Struct("<Q16shBBB3B")
RECORD_SIZE = 32
assert RECORD_STRUCT.size == RECORD_SIZE

PIECE_MAP = {
    "P": (0, 0), "N": (0, 1), "B": (0, 2), "R": (0, 3), "Q": (0, 4), "K": (0, 5),
    "p": (1, 0), "n": (1, 1), "b": (1, 2), "r": (1, 3), "q": (1, 4), "k": (1, 5),
}
CHAR_FROM_PIECE = "PNBRQKpnbrqk"


def parse_fen_pieces(fen: str) -> Tuple[int, List[Tuple[int, int, int]]]:
    """Returns (stm: 0=white,1=black, list of (color, piece_type, square 0..63))."""
    parts = fen.strip().split()
    if len(parts) < 2:
        raise ValueError(f"Invalid FEN: {fen!r}")
    board_str, stm_str = parts[0], parts[1]
    stm = 0 if stm_str == "w" else 1
    pieces: List[Tuple[int, int, int]] = []
    rank = 7
    file_idx = 0
    for ch in board_str:
        if ch == "/":
            rank -= 1
            file_idx = 0
        elif "1" <= ch <= "8":
            file_idx += int(ch)
        else:
            color, pt = PIECE_MAP[ch]
            pieces.append((color, pt, (rank << 3) | file_idx))
            file_idx += 1
    return stm, pieces


def encode_record(fen: str, score_cp: int, stm_result: int, ply: int = 0) -> bytes:
    """Packs a FEN + STM centipawn score + STM result (0=L,1=D,2=W) into 32 bytes."""
    stm, pieces = parse_fen_pieces(fen)
    flip = stm == 1

    occ = 0
    by_sq = {}
    ksq = 0
    opp_ksq = 0
    for color, pt, sq in pieces:
        enc_sq = (sq ^ 56) if flip else sq
        rel_color = 0 if color == stm else 1
        occ |= 1 << enc_sq
        by_sq[enc_sq] = (rel_color << 3) | pt
        if pt == 5:
            if rel_color == 0:
                ksq = enc_sq
            else:
                opp_ksq = enc_sq

    pcs = bytearray(16)
    tmp = occ
    idx = 0
    while tmp:
        lsb = tmp & -tmp
        sq = lsb.bit_length() - 1
        tmp ^= lsb
        nibble = by_sq[sq]
        if (idx & 1) == 0:
            pcs[idx >> 1] = nibble
        else:
            pcs[idx >> 1] |= nibble << 4
        idx += 1

    clamped_score = max(-10000, min(10000, int(score_cp)))
    clamped_res = max(0, min(2, int(stm_result)))
    return RECORD_STRUCT.pack(
        occ, bytes(pcs), clamped_score, clamped_res, ksq, opp_ksq,
        min(255, max(0, int(ply))), 0, 0
    )


def decode_record(raw: bytes) -> Tuple[List[int], int, int, int]:
    """Unpacks a 32-byte record -> (stm_features[0..767], nstm_features[0..767], score, result).

    Wait: returns (stm_features, nstm_features, score_cp, result_0_1_2) tuple of length 4.
    """
    occ, pcs, score, result, _ksq, _opp_ksq, _e0, _e1, _e2 = RECORD_STRUCT.unpack(raw)
    stm_feats: List[int] = []
    nstm_feats: List[int] = []
    tmp = occ
    idx = 0
    while tmp:
        lsb = tmp & -tmp
        sq = lsb.bit_length() - 1
        tmp ^= lsb
        byte = pcs[idx >> 1]
        nibble = (byte & 0x0F) if (idx & 1) == 0 else ((byte >> 4) & 0x0F)
        rel_color = (nibble >> 3) & 1
        pt = nibble & 0x07
        stm_feats.append(rel_color * 384 + pt * 64 + sq)
        nstm_feats.append((1 - rel_color) * 384 + pt * 64 + (sq ^ 56))
        idx += 1
    return stm_feats, nstm_feats, score, result


def iter_records(path: str) -> Iterator[bytes]:
    with open(path, "rb") as f:
        while True:
            chunk = f.read(RECORD_SIZE)
            if len(chunk) < RECORD_SIZE:
                break
            yield chunk
