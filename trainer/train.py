"""PyTorch SCReLU NNUE trainer for ARCHON (CUDA / ROCm / MPS / CPU auto-detect).

Reads 32-byte BulletFormat shards produced by `archon-cli datagen`,
`ingest_lichess.py`, and `mine_mistakes.py` (with optional mistake shard weighting).
Exports quantized "ARCH" v1 `.nnue` files via `export_nnue.py`.
"""

from __future__ import annotations

import argparse
import math
import os
import sys
import time
from typing import List, Tuple

import numpy as np
import torch
import torch.nn as nn
from torch.utils.data import DataLoader, Dataset

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from bullet_format import RECORD_SIZE
from export_nnue import (
    HIDDEN_SIZE,
    INPUT_SIZE,
    OUTPUT_BUCKETS,
    QA,
    QB,
    SCALE,
    export_from_torch,
)


def pick_device(requested: str = "auto") -> torch.device:
    if requested != "auto":
        return torch.device(requested)
    if torch.cuda.is_available():
        return torch.device("cuda")
    if hasattr(torch.backends, "mps") and torch.backends.mps.is_available():
        return torch.device("mps")
    return torch.device("cpu")


class BulletDataset(Dataset):
    """Memory-mapped 32-byte BulletFormat dataset with fast NumPy unpacking."""

    def __init__(self, paths: List[str], max_records: int = 0) -> None:
        self.arrays: List[np.ndarray] = []
        self.offsets: List[int] = [0]
        total = 0
        for p in paths:
            if not os.path.exists(p):
                raise FileNotFoundError(p)
            size = os.path.getsize(p)
            n = size // RECORD_SIZE
            if n <= 0:
                continue
            arr = np.memmap(p, dtype=np.uint8, mode="r", shape=(n, RECORD_SIZE))
            if max_records > 0 and total + n > max_records:
                arr = arr[: max_records - total]
                n = len(arr)
            self.arrays.append(arr)
            total += n
            self.offsets.append(total)
            if max_records > 0 and total >= max_records:
                break
        self.total = total

    def __len__(self) -> int:
        return self.total

    def __getitem__(self, idx: int) -> Tuple[np.ndarray, np.ndarray, int, float, float]:
        # Binary/linear lookup across typically 1..10 shard files.
        shard = 0
        for i in range(len(self.arrays)):
            if idx < self.offsets[i + 1]:
                shard = i
                break
        row = self.arrays[shard][idx - self.offsets[shard]]
        occ = int.from_bytes(row[0:8].tobytes(), "little")
        pcs = row[8:24]
        score = int.from_bytes(row[24:26].tobytes(), "little", signed=True)
        result = float(row[26]) / 2.0  # 0=L -> 0.0, 1=D -> 0.5, 2=W -> 1.0

        stm_idx = np.full(32, -1, dtype=np.int64)
        nstm_idx = np.full(32, -1, dtype=np.int64)
        tmp = occ
        k = 0
        while tmp and k < 32:
            lsb = tmp & -tmp
            sq = lsb.bit_length() - 1
            tmp ^= lsb
            byte = int(pcs[k >> 1])
            nib = (byte & 0x0F) if (k & 1) == 0 else ((byte >> 4) & 0x0F)
            rel_c = (nib >> 3) & 1
            pt = nib & 0x07
            stm_idx[k] = rel_c * 384 + pt * 64 + sq
            nstm_idx[k] = (1 - rel_c) * 384 + pt * 64 + (sq ^ 56)
            k += 1

        bucket = max(0, min(OUTPUT_BUCKETS - 1, (k - 2) // 4))
        return stm_idx, nstm_idx, bucket, float(score), result


class ArchonNNUE(nn.Module):
    """Dual-perspective (768 -> 512) x 2 -> 1 SCReLU with 8 output buckets."""

    def __init__(self) -> None:
        super().__init__()
        self.ft = nn.EmbeddingBag(INPUT_SIZE + 1, HIDDEN_SIZE, mode="sum", padding_idx=INPUT_SIZE)
        self.ft_bias = nn.Parameter(torch.zeros(HIDDEN_SIZE))
        self.out_weight = nn.Parameter(torch.empty(OUTPUT_BUCKETS, HIDDEN_SIZE * 2))
        self.out_bias = nn.Parameter(torch.zeros(OUTPUT_BUCKETS))
        nn.init.normal_(self.ft.weight[:-1], mean=0.0, std=1.0 / math.sqrt(INPUT_SIZE))
        nn.init.zeros_(self.ft.weight[-1])
        nn.init.normal_(self.out_weight, mean=0.0, std=1.0 / math.sqrt(HIDDEN_SIZE * 2))

    def forward(
        self,
        stm_idx: torch.Tensor,
        nstm_idx: torch.Tensor,
        bucket: torch.Tensor,
    ) -> torch.Tensor:
        # Map padding -1 -> INPUT_SIZE
        s_in = torch.where(stm_idx >= 0, stm_idx, torch.full_like(stm_idx, INPUT_SIZE))
        n_in = torch.where(nstm_idx >= 0, nstm_idx, torch.full_like(nstm_idx, INPUT_SIZE))

        stm_h = self.ft(s_in) + self.ft_bias
        nstm_h = self.ft(n_in) + self.ft_bias

        # SCReLU(x) = clamp(x, 0, 1)^2 (matches quantized clamp(x, 0, QA)^2 / QA^2)
        stm_a = torch.clamp(stm_h, 0.0, 1.0).square()
        nstm_a = torch.clamp(nstm_h, 0.0, 1.0).square()
        cat = torch.cat([stm_a, nstm_a], dim=-1)  # (B, 1024)

        w = self.out_weight[bucket]  # (B, 1024)
        b = self.out_bias[bucket]    # (B,)
        return (cat * w).sum(dim=-1) + b

    def export_state_dict(self) -> dict:
        return {
            "ft.weight": self.ft.weight[:-1].detach().T.contiguous(),
            "ft.bias": self.ft_bias.detach().contiguous(),
            "out_weight": self.out_weight.detach().contiguous(),
            "out_bias": self.out_bias.detach().contiguous(),
        }

    def load_from_nnue_file(self, nnue_path: str) -> None:
        from parity_check import load_nnue
        ft_w, ft_b, out_w, out_b = load_nnue(nnue_path)
        with torch.no_grad():
            fw = torch.tensor(ft_w, dtype=torch.float32).reshape(INPUT_SIZE, HIDDEN_SIZE) / QA
            self.ft.weight[:-1].copy_(fw)
            self.ft.weight[-1].zero_()
            self.ft_bias.copy_(torch.tensor(ft_b, dtype=torch.float32) / QA)
            ow = torch.tensor(out_w, dtype=torch.float32).reshape(OUTPUT_BUCKETS, HIDDEN_SIZE * 2) / QB
            self.out_weight.copy_(ow)
            self.out_bias.copy_(torch.tensor(out_b, dtype=torch.float32) / (QA * QB))


def main() -> None:
    parser = argparse.ArgumentParser(description="Train ARCHON SCReLU NNUE")
    parser.add_argument("--data", nargs="+", required=True, help="BulletFormat .bin shard paths")
    parser.add_argument("--init-nnue", default="", help="Optional .nnue file to warm-start from")
    parser.add_argument("--resume", default="", help="Optional .pt checkpoint to resume")
    parser.add_argument("--out-pt", default="archon-ckpt.pt", help="Output PyTorch checkpoint")
    parser.add_argument("--out-nnue", default="archon-gen.nnue", help="Output quantized .nnue file")
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--batch-size", type=int, default=4096)
    parser.add_argument("--lr", type=float, default=1e-3)
    parser.add_argument("--wdl-lambda", type=float, default=0.75, help="Weight on eval sigmoid vs game result")
    parser.add_argument("--eval-scale", type=float, default=400.0)
    parser.add_argument("--max-records", type=int, default=0)
    parser.add_argument("--workers", type=int, default=2)
    parser.add_argument("--device", default="auto")
    args = parser.parse_args()

    device = pick_device(args.device)
    print(f"Device: {device} | Loading shards: {args.data}")

    dataset = BulletDataset(args.data, max_records=args.max_records)
    if len(dataset) == 0:
        raise RuntimeError("No records found in provided shards")
    print(f"Loaded {len(dataset):,} BulletFormat records")

    loader = DataLoader(
        dataset,
        batch_size=args.batch_size,
        shuffle=True,
        num_workers=args.workers,
        pin_memory=(device.type == "cuda"),
    )

    model = ArchonNNUE().to(device)
    if args.resume and os.path.exists(args.resume):
        ckpt = torch.load(args.resume, map_location=device)
        model.load_state_dict(ckpt["model"])
        print(f"Resumed from {args.resume}")
    elif args.init_nnue and os.path.exists(args.init_nnue):
        model.load_from_nnue_file(args.init_nnue)
        print(f"Warm-started from {args.init_nnue}")

    optimizer = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=1e-4)
    scheduler = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, T_max=max(1, args.epochs))

    for epoch in range(1, args.epochs + 1):
        model.train()
        t0 = time.time()
        running_loss = 0.0
        steps = 0

        for stm_idx, nstm_idx, bucket, score_cp, game_res in loader:
            stm_idx = stm_idx.to(device, non_blocking=True)
            nstm_idx = nstm_idx.to(device, non_blocking=True)
            bucket = bucket.to(device, non_blocking=True)
            score_cp = score_cp.to(device, dtype=torch.float32, non_blocking=True)
            game_res = game_res.to(device, dtype=torch.float32, non_blocking=True)

            target_eval = torch.sigmoid(score_cp / args.eval_scale)
            target = args.wdl_lambda * target_eval + (1.0 - args.wdl_lambda) * game_res

            pred_raw = model(stm_idx, nstm_idx, bucket) * SCALE
            pred_wdl = torch.sigmoid(pred_raw / args.eval_scale)
            loss = torch.mean((pred_wdl - target) ** 2)

            optimizer.zero_grad(set_to_none=True)
            loss.backward()
            optimizer.step()

            # QAT clamp so output weights always fit fast NEON int16_t product (<= 127/QB = 1.98).
            with torch.no_grad():
                model.out_weight.clamp_(-127.0 / QB, 127.0 / QB)
                model.ft.weight[-1].zero_()

            running_loss += float(loss.item())
            steps += 1

        scheduler.step()
        avg_loss = running_loss / max(1, steps)
        dt = time.time() - t0
        print(f"Epoch {epoch:2d}/{args.epochs} | loss={avg_loss:.6f} | lr={scheduler.get_last_lr()[0]:.6f} | {dt:.1f}s")

        torch.save({"model": model.state_dict(), "state_dict": model.export_state_dict(), "epoch": epoch}, args.out_pt)

    torch.save({"model": model.state_dict(), "state_dict": model.export_state_dict(), "epoch": args.epochs}, args.out_pt)
    crc = export_from_torch(args.out_pt, args.out_nnue)
    print(f"Exported quantized NNUE -> {args.out_nnue} (crc=0x{crc:08x})")


if __name__ == "__main__":
    main()
