"""Exports ARCHON NNUE networks to the "ARCH" v1 binary format (pure Python stdlib)."""

from __future__ import annotations

import argparse
import os
import struct
import zlib
from typing import Sequence

INPUT_SIZE = 768
HIDDEN_SIZE = 512
OUTPUT_BUCKETS = 8
QA = 255
QB = 64
SCALE = 400
FORMAT_VERSION = 1

HEADER_STRUCT = struct.Struct("<4s9I")
assert HEADER_STRUCT.size == 40

BODY_COUNT = (
    INPUT_SIZE * HIDDEN_SIZE
    + HIDDEN_SIZE
    + OUTPUT_BUCKETS * (HIDDEN_SIZE * 2)
    + OUTPUT_BUCKETS
)
EXPECTED_FILE_SIZE = HEADER_STRUCT.size + BODY_COUNT * 2


def clamp_i16(val: int) -> int:
    if val < -32768:
        return -32768
    if val > 32767:
        return 32767
    return val


def clamp_out_w(val: int) -> int:
    """Clamps output weights to [-127, 127] so v_clamped * w fits int16_t in fast NEON."""
    if val < -127:
        return -127
    if val > 127:
        return 127
    return val


def write_nnue(
    out_path: str,
    ft_weights: Sequence[int],
    ft_bias: Sequence[int],
    out_weights: Sequence[int],
    out_bias: Sequence[int],
) -> int:
    assert len(ft_weights) == INPUT_SIZE * HIDDEN_SIZE
    assert len(ft_bias) == HIDDEN_SIZE
    assert len(out_weights) == OUTPUT_BUCKETS * HIDDEN_SIZE * 2
    assert len(out_bias) == OUTPUT_BUCKETS

    body = bytearray()
    body += struct.pack(f"<{len(ft_weights)}h", *(clamp_i16(int(v)) for v in ft_weights))
    body += struct.pack(f"<{len(ft_bias)}h", *(clamp_i16(int(v)) for v in ft_bias))
    body += struct.pack(f"<{len(out_weights)}h", *(clamp_out_w(int(v)) for v in out_weights))
    body += struct.pack(f"<{len(out_bias)}h", *(clamp_i16(int(v)) for v in out_bias))

    crc = zlib.crc32(body) & 0xFFFFFFFF
    header = HEADER_STRUCT.pack(
        b"ARCH",
        FORMAT_VERSION,
        INPUT_SIZE,
        HIDDEN_SIZE,
        OUTPUT_BUCKETS,
        QA,
        QB,
        SCALE,
        0,
        crc,
    )

    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    tmp_path = out_path + ".tmp"
    with open(tmp_path, "wb") as f:
        f.write(header)
        f.write(body)
    os.replace(tmp_path, out_path)
    return crc


def export_from_torch(pt_path: str, out_path: str) -> int:
    import torch  # Deferred import so stdlib scripts work without PyTorch on phone.

    state = torch.load(pt_path, map_location="cpu")
    if isinstance(state, dict) and "state_dict" in state:
        state = state["state_dict"]

    ft_w = torch.round(state["ft.weight"].detach().float().T * QA).clamp(-32768, 32767).to(torch.int16)
    ft_b = torch.round(state["ft.bias"].detach().float() * QA).clamp(-32768, 32767).to(torch.int16)
    out_w = torch.round(state["out_weight"].detach().float() * QB).clamp(-127, 127).to(torch.int16)
    out_b = torch.round(state["out_bias"].detach().float() * (QA * QB)).clamp(-32768, 32767).to(torch.int16)

    return write_nnue(
        out_path,
        ft_w.reshape(-1).tolist(),
        ft_b.reshape(-1).tolist(),
        out_w.reshape(-1).tolist(),
        out_b.reshape(-1).tolist(),
    )


def main() -> None:
    parser = argparse.ArgumentParser(description="Export PyTorch ARCHON NNUE checkpoint to .nnue")
    parser.add_argument("--checkpoint", required=True, help="Path to .pt checkpoint")
    parser.add_argument("--out", required=True, help="Destination .nnue file path")
    args = parser.parse_args()
    crc = export_from_torch(args.checkpoint, args.out)
    print(f"Exported {args.out} ({EXPECTED_FILE_SIZE} bytes, crc=0x{crc:08x})")


if __name__ == "__main__":
    main()
