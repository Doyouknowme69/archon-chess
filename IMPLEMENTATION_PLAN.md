# ARCHON Chess (Android) — Implementation Plan

> **Workspace root:** `/data/user/0/ai.antigem/files/home/chess engine/` (contains a space — **every** path in shell commands, CMake, Gradle, and CI YAML is double-quoted; no extra nested wrapper directory).
> **Status:** Awaiting user approval before creating or editing any source code files.

---

## Environment Audit (Measured On-Device)

| Item | Measured Value | Impact on Plan |
|---|---|---|
| OS / ABI | `aarch64 Android` (kernel `4.14.113`, 8 cores) | Native `arm64-v8a` builds & tests run directly on phone |
| CPU SIMD | `fp asimd evtstrm aes pmull sha1 sha2 crc32 cpuid` | **ARM NEON (`asimd`) supported; NO `dotprod`/`i8mm`/`sve`.** NEON NNUE kernel must target baseline ARMv8-A `int16x8_t` / `int32x4_t` intrinsics only |
| Memory / Disk | `5.4 GiB` RAM (`~1.9 GiB` available), `51 GiB` free disk | Safe defaults: `Threads = 2`, `Hash = 32 MB`, `org.gradle.jvmargs=-Xmx2048m` |
| Native Tools | `clang++ 21.1.8`, `g++`, `cmake 4.5.2`, `make`, `git` | Milestones 1–3 (`archon-cli`) compile and pass all gates locally |
| Python | `Python 3.14.11` (stdlib only; `numpy`/`torch`/`datasets`/`requests` missing) | `bootstrap_weights.py`, `export_nnue.py`, and Gate 3 parity verifier use **pure Python stdlib**; `train.py` & `ingest_lichess.py` run full ML pipelines on Colab/PC |
| Android/JVM Tools | `java`, `javac`, `gradle`, `kotlinc`, `ninja`, Android SDK/NDK **not installed** | Milestones 4–6 Kotlin/Compose/NDK builds & JUnit tests execute in GitHub Actions (`.github/workflows/build-apk.yml`) |
| Repo State | Contains `GEMINI.md` only (`README.md` absent, not yet a git repo) | No existing files to migrate |

---

## User Review Required & Open Questions

> [!IMPORTANT]
> **1. External Public-Domain Assets (Zero-Stub Policy):**
> - **ECO Openings (`eco_openings.json`, 3,000+ lines):** Please confirm whether we may download CC0 `lichess-org/chess-openings` (`a.tsv`–`e.tsv`, ~3,500 genuine ECO lines) during Milestone 4 to generate `android/app/src/main/assets/eco_openings.json` instead of hand-authoring partial data.
> - **Syzygy Tablebase Probing (`Fathom`):** Please confirm whether we may vendor official MIT-licensed `jdart1/Fathom` (`tbprobe.h`/`tbprobe.c`) into `/engine/third_party/fathom/` during Milestone 2 (skips probing cleanly when no `.rtbw`/`.rtbz` folder is selected on Android).

> [!WARNING]
> **2. Verification Split (No JDK / Android SDK / NDK on Phone):**
> Milestones 1–3 will be compiled and verified locally via `clang++` and pure-Python stdlib. Milestones 4–5 (Kotlin JUnit + Jetpack Compose + NDK `libarchon.so`) and Milestone 6 APK packaging will be verified by GitHub Actions (`.github/workflows/build-apk.yml`), since installing OpenJDK + Android SDK/NDK + PyTorch on Termux would consume multiple GB of RAM/storage. No system packages will be installed without your explicit approval.

> [!NOTE]
> **3. APK Signing Default:**
> The GitHub Actions workflow defaults to producing a directly installable debug-signed `ArchonChess-arm64.apk` (zero keystore secrets required, tap-to-install on Android) with optional GitHub Secret hooks if you want release signing later.

---

## Architecture & Repository Layout

```text
chess engine/
├── GEMINI.md
├── IMPLEMENTATION_PLAN.md
├── PROGRESS.md                          # Updated after every passing gate
├── README.md                            # Build, install, and Colab training guide
├── .github/
│   └── workflows/
│       └── build-apk.yml                # Host engine tests + Gradle JUnit + ArchonChess-arm64.apk
├── engine/
│   ├── CMakeLists.txt                   # Builds archon-cli (host) & libarchon.so (Android NDK)
│   ├── third_party/fathom/              # MIT Fathom Syzygy prober (pending approval)
│   └── src/
│       ├── types.hpp                    # Squares, Pieces, 16-bit Move, Score, Constants
│       ├── bitboard.{hpp,cpp}           # Attack tables + verified Magic Bitboards (~860 KB)
│       ├── zobrist.{hpp,cpp}            # Deterministic SplitMix64 piece/castle/ep/side/pawn keys
│       ├── position.{hpp,cpp}           # Bitboards + [64] mailbox, undo stack, FEN, draws, SEE
│       ├── movegen.{hpp,cpp}            # Staged legal/pseudo-legal move gen (captures/quiets/evasions)
│       ├── notation.{hpp,cpp}           # UCI & SAN formatting/parsing with disambiguation, +, #
│       ├── perft.{hpp,cpp}              # Bulk-counting Perft + divide
│       ├── tt.{hpp,cpp}                 # Lockless 4-entry 64-byte cache-line bucketed TT
│       ├── eval.{hpp,cpp}               # PeSTO tapered HCE + pawn/king/rook features + NNUE dispatch
│       ├── nnue.{hpp,cpp}               # (768->512)x2->1, 8 buckets, SCReLU, ARMv8-A NEON + scalar
│       ├── experience.{hpp,cpp}         # Binary archon.exp ("AEXP" + CRC32) mistake memory
│       ├── syzygy.{hpp,cpp}             # Clean Fathom WDL/DTZ wrapper (no-op when unconfigured)
│       ├── search.{hpp,cpp}             # PVS/Aspiration/QSearch/NMP/LMR/SE/Lazy SMP/MultiPV/WDL/Elo
│       ├── uci.{hpp,cpp}                # Full UCI + bench/perft/eval/learn CLI commands
│       ├── engine_api.{hpp,cpp}         # Thread-safe C++ facade shared by CLI & JNI
│       ├── jni_bridge.cpp               # Android JNI entrypoints for libarchon.so
│       └── main.cpp                     # Standalone archon-cli test & UCI binary
├── trainer/
│   ├── bullet_format.py                 # Exact 32-byte BulletFormat encoder/decoder (stdlib)
│   ├── bootstrap_weights.py             # Pure-stdlib PeSTO-distilled archon-default.nnue generator
│   ├── export_nnue.py                   # "ARCH" .nnue serializer + CRC32 + stdlib parity runner
│   ├── train.py                         # PyTorch SCReLU trainer (AdamW, cosine LR, WDL MSE, QAT clamp)
│   ├── ingest_lichess.py                # Streams Lichess HF evals & puzzles into BulletFormat shards
│   ├── mine_mistakes.py                 # Scans lost/blundered PGNs, re-searches, 4x oversampling
│   └── archon_colab_train.ipynb         # 1-click Google Colab free T4 GPU notebook
└── android/
    ├── settings.gradle.kts
    ├── build.gradle.kts
    ├── gradle.properties                # org.gradle.jvmargs=-Xmx2048m, AndroidX, Compose
    └── app/
        ├── build.gradle.kts             # minSdk=26, targetSdk=35, arm64-v8a, NDK 27.1.12297006
        ├── proguard-rules.pro           # R8/ProGuard keep rules for NativeEngine JNI bridge
        └── src/
            ├── main/
            │   ├── AndroidManifest.xml
            │   ├── assets/
            │   │   ├── archon-default.nnue
            │   │   └── eco_openings.json
            │   ├── res/                 # Vector chess pieces, subtle WAV sound cues, dark theme
            │   └── java/com/archon/chess/
            │       ├── MainActivity.kt
            │       ├── ArchonApp.kt
            │       ├── core/            # Pure Kotlin board/FEN/SAN/Zobrist/SEE helpers
            │       ├── engine/          # NativeEngine JNI bridge + EngineRepository (StateFlow)
            │       ├── analysis/        # PgnFenParser, EcoOpeningTrie, ExpectedPoints, MoveClassifier,
            │       │                    # AccuracyCalculator, TacticalMotifDetector, GameReviewEngine,
            │       │                    # OnlineGameImporter (Chess.com & Lichess)
            │       ├── data/            # Room DB (games/reviews/mistakes) + DataStore prefs
            │       └── ui/
            │           ├── theme/       # Obsidian-Slate Material 3 dark palette & typography
            │           ├── board/       # 60 FPS Canvas board, drag/tap, Multi-PV arrows, badges
            │           ├── navigation/  # 5-tab bottom bar (edge-to-edge WindowInsets)
            │           └── screens/     # PasteImport, GameReview, PlayBots, Analysis, BrainSettings
            └── test/java/com/archon/chess/
                ├── PgnFenParserTest.kt
                ├── MoveClassifierTest.kt
                └── AccuracyAndMotifTest.kt
```

```mermaid
flowchart LR
    UI["Compose M3 Dark UI (5 Tabs)"] --> VM["StateFlow ViewModels / GameReviewEngine"]
    VM --> CORE["Pure Kotlin core & analysis"]
    VM --> DB["Room DB + DataStore + archon.exp"]
    VM --> REPO["EngineRepository (Coroutines)"]
    REPO --> JNI["jni_bridge.cpp (libarchon.so)"]
    JNI --> SEARCH["C++20 Search / Lazy SMP / TT / HCE"]
    SEARCH --> NNUE["ARMv8-A NEON NNUE (int16/int32 SCReLU)"]
    SEARCH --> EXP["archon.exp Experience Table"]
    SEARCH --> TB["Optional Fathom Syzygy"]
    TRAIN["trainer/ (Colab GPU + Lichess + Mistake Miner)"] -. ".nnue export" .-> NNUE
    DB -. "Export mistake PGNs" .-> TRAIN
```

---

## Milestone Breakdown & Verification Gates

### Milestone 1: C++20 Chess Core & Perft Verification (`/engine`)
- **Compiler Flags:** `-std=c++20 -O3 -Wall -Wextra -Wpedantic -DNDEBUG -march=armv8-a -pthread` (zero warnings required). Also builds via `CMakeLists.txt` for Android NDK (`-O3 -fno-exceptions` avoided only where JNI needs safety; engine core stays exception-free).
- **Board & Representation:**
  - 64-bit bitboards per piece/color + occupancy + `[64]` mailbox for O(1) piece lookup.
  - Magic Bitboards for bishops (`5,248` entries) and rooks (`102,400` entries), queens via `bishop | rook`. Uses verified fixed magic seeds initialized at startup (< 5 ms) and validated against slow ray attacks in debug/self-test.
  - Precomputed Knight, King, Pawn attack, `between_bb`, and `line_bb` tables.
- **Position State & Rules:**
  - Undo stack (`StateInfo`) storing castling rights, en passant square, halfmove clock, captured piece, Zobrist key, pawn Zobrist key, checkers, pinned bitboards, and ply-indexed NNUE dirty-piece delta record.
  - Full FEN parser & serializer, threefold repetition (walking history to last irreversible move), 50-move rule, insufficient material draw (KvK, KBvK, KNvK, KBvKB same-color bishops), and check/checkmate/stalemate detection.
  - Legal move generator supporting `ALL`, `CAPTURES`, `QUIETS`, and `EVASIONS`, correctly handling pinned pieces and rare horizontal en-passant discovered checks.
  - Full UCI & SAN conversion (disambiguation, captures, promotions, `+`, `#`).
- **Gate 1 (`archon-cli perft` compiled natively via `clang++`):** Exact node counts required:
  - Startpos: D5 = `4,865,609`, D6 = `119,060,324`
  - Kiwipete (`r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1`): D4 = `4,085,603`, D5 = `193,690,690`
  - EP pin (`8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1`): D5 = `674,624`
  - Promo/castle (`r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1`): D5 = `15,833,292`

---

### Milestone 2: Search Engine, Experience Memory & UCI/JNI Core (`/engine`)
- **Search Pipeline:**
  - Iterative Deepening + Aspiration Windows (widening on fail-high/low).
  - Principal Variation Search (PVS) with triangular PV table.
  - Quiescence Search with stand-pat, Delta Pruning, MVV-LVA, and Static Exchange Evaluation (`SEE`).
  - Pruning & Reductions: Null Move Pruning (with non-pawn zugzwang guard + verification at high depth), Reverse Futility Pruning, Razoring, Futility Pruning, precomputed logarithmic LMR table (`ln(d)*ln(m)` adjusted by PV/improving/check/history), Check Extensions, Singular Extensions (excluded-move search).
  - Staged Move Ordering: TT Hash Move → Good Captures (`SEE >= 0`) → 2 Killer Moves/ply → Countermove → Quiet & Continuation History (1-ply & 2-ply with gravity decay) → Bad Captures.
- **Mobile-Tuned TT & Lazy SMP:**
  - Lockless **4-entry bucketed Transposition Table**, `alignas(64)` (16 bytes/entry × 4 = 64 bytes exact cache line). Each entry uses XOR-keyed `atomic<uint64_t>` key + 64-bit packed payload (`move16`, `score16`, `eval16`, `depth8`, `genBound8`) — race-free across Lazy SMP threads, mate-ply adjusted.
  - Defaults tuned for 6 GB RAM phones: `Threads = 2` (range `1–4`), `Hash = 32 MB` (range `16–256 MB`).
- **Bootstrap HCE (`eval.cpp`):**
  - PeSTO tapered Middlegame/Endgame piece-square tables, pawn structure (isolated, doubled, passed pawns, chains/phalanx), king safety (pawn shield, enemy attack zone), bishop pair, open/semi-open file rooks, rook on 7th, and piece mobility.
- **Syzygy Support (`syzygy.cpp`):**
  - Optional Fathom integration probing WDL/DTZ at root & interior nodes when a valid directory containing `.rtbw`/`.rtbz` files is configured; zero overhead and clean bypass when absent.
- **Instant On-Device Mistake Learning (`archon.exp`):**
  - Compact binary format: `"AEXP"` magic (4B) + version (4B) + count (4B) + CRC32 (4B) + sorted/hash-indexed records (`uint64_t key`, `uint16_t move`, `int16_t score`, `uint8_t depth`, `uint8_t flags`, `uint16_t count` = 16 bytes/entry).
  - Written atomically (`archon.exp.tmp` → `fsync` → `rename`) in Android `filesDir/archon.exp`.
  - Root search probes `archon.exp` to boost/guide verified deep corrections; `teachFromGame(moves, side, depth)` scans eval cliffs, re-searches mistake positions deeper, and saves corrected best moves immediately.
- **Calibrated Elo Bots, WDL & MultiPV:**
  - `UCI_LimitStrength` & `UCI_Elo` (`400–2800+`) using calibrated MultiPV softmax temperature sampling + node-limit scaling.
  - `UCI_ShowWDL` logistic model producing exact integer `W + D + L == 1000`.
  - `MultiPV` (`1–5`) via root excluded-move loop sorted strictly descending by score.
  - Atomic `stop` flag checked every 1,024 nodes for `< 50 ms` stop latency.
- **UCI & JNI Facade:**
  - Complete `uci.cpp` + `engine_api.cpp` + `jni_bridge.cpp` exposing search streaming callbacks, memory-byte NNUE loading, file NNUE loading, `archon.exp` load/save/learn, Syzygy path config, and NPS bench.
- **Gate 2 (`archon-cli test`):**
  - Pass automated 24-position tactical & mate-in-1..4 suite (exact best moves / forced mates).
  - Verify `MultiPV 3` strictly sorted output.
  - Verify `stop` halt latency `< 50 ms`.
  - Verify `W + D + L == 1000` across diverse winning/equal/losing positions.
  - Verify `archon.exp` avoids a scripted tactical trap on replay after learning and persists across reload.

---

### Milestone 3: ARM NEON NNUE + Mistake-Learning & Colab Training Kit (`/engine` + `/trainer`)
- **NNUE Architecture:**
  - Dual-perspective `(768 -> 512) x 2 -> 1`, **8 piece-count output buckets** (`bucket = clamp((popcount(all) - 2) / 4, 0, 7)`), **SCReLU** (`clamp(x, 0, QA)^2`).
  - Quantization: `QA = 255`, `QB = 64`, `SCALE = 400`.
  - **Overflow-Safe Integer Math:**
    - `v_clamped = clamp(acc, 0, 255)` in `int16_t`.
    - Output weights clamped to `[-127, 127]` during export so `v_clamped * w_out` fits `int16_t` (`<= 32,385`).
    - Multiply-accumulate into `int32x4_t` in chunks of 64 lanes promoted/reduced into `int64_t` (mathematically impossible to overflow `int32_t` even under worst-case weights: `64 * 255 * 255 * 127 = 528M < INT32_MAX`).
    - Final output: `((sum / QA) + out_bias[bucket]) * SCALE / (QA * QB)` using explicit C++/Python-matched integer truncation-toward-zero division.
  - **Binary `.nnue` Format (~785 KB):** `"ARCH"` magic (4B), version `1` (4B), config header (`768, 512, 8, 255, 64, 400, flags` = 28B), CRC32 checksum (4B), followed by little-endian `ft_weights[768*512]`, `ft_bias[512]`, `out_weights[8*1024]`, `out_bias[8]` (all `int16_t`). Loadable identically from Android `AssetManager` memory bytes or user-imported file path.
  - **Incremental Accumulator Stack:** `alignas(16) int16_t acc[MAX_PLY][2][512]` synchronized O(1) on `make_move`/`unmake_move` (handling quiet, capture, ep, castle, promotion), plus `refresh_accumulator()` helper.
  - **ARMv8-A NEON Kernel (`#if defined(__ARM_NEON)`):** Baseline `asimd` intrinsics (`vld1q_s16`, `vmaxq_s16`, `vminq_s16`, `vmulq_s16`, `vmlal_s16`, `vmlal_high_s16`, `vaddvq_s32`) plus portable scalar fallback with identical arithmetic.
- **Trainer & Data Scaling Kit (`/trainer`):**
  - `bullet_format.py`: Exact 32-byte `BulletFormat` (`occ: u64`, `pcs: 16B`, `score: i16`, `result: u8`, `ksq: u8`, `opp_ksq: u8`, `extra: 3B`), compatible with PyTorch and `jw1912/bullet`.
  - `bootstrap_weights.py`: **Pure Python 3 stdlib** generator producing `android/app/src/main/assets/archon-default.nnue` using exact paired-neuron SCReLU identity `(128 + d)^2 - (128 - d)^2 = 512 * d` (bounded so every neuron stays strictly inside `[0, 255]` for all legal positions), encoding real PeSTO MG/EG PSTs + material + bucketed phase interpolation + bishop/pawn priors so NNUE plays strong chess offline on first install.
  - `export_nnue.py`: Exports checkpoints or raw tensors to `.nnue` with CRC32, plus pure-stdlib reference evaluator verifying exact parity against `archon-cli`.
  - `train.py`: PyTorch training loop with `BulletFormat` streaming loader, AdamW + cosine schedule, WDL-blended sigmoid MSE loss, QAT weight clamping, mistake-oversampled shards, and checkpointing.
  - `ingest_lichess.py`: Streams & filters Hugging Face `Lichess/chess-position-evaluations` and `Lichess/chess-puzzles` into `BulletFormat` shards (mate/cp filtering, deduplication, quiet/tactical balance).
  - `mine_mistakes.py`: Parses exported Android PGNs, invokes `archon-cli` to detect eval cliffs (`>= 150 cp`), re-searches deeper, emits `BulletFormat` records with `4x` oversampling for hard examples.
  - `archon_colab_train.ipynb`: Valid Google Colab free T4 GPU notebook runnable from a phone browser: installs deps, uploads mistake PGNs, pulls Lichess data, compiles `archon-cli`, mines mistakes, trains `archon-genX.nnue`, checks parity, and triggers browser download.
- **Gate 3 (`archon-cli nnue-check` + `export_nnue.py --verify-cpp`):**
  - 50 diverse FENs Python-vs-C++ parity: `max_abs_err <= 3 cp` (target `0–1 cp`).
  - 1,000-move incremental-accumulator-vs-full-refresh check: `0` error on every ply.
  - `android/app/src/main/assets/archon-default.nnue` generated, checksum-validated, and loaded from raw memory bytes in `archon-cli`.

---

### Milestone 4: Bulletproof PGN Paster & Flagship Game Review Engine (`/android`)
- **Pure Kotlin Core & Analysis Layer (`com.archon.chess.core` + `.analysis`):**
  - Pure Kotlin board/FEN/SAN/Zobrist/SEE core enables fast JVM JUnit tests without requiring host-compiled `libarchon.so`; production runtime executes search/eval/MultiPV exclusively through `libarchon.so` via `AnalysisEngine` interface (zero fake/stub evals).
  - **`PgnFenParser.kt`:** Handles Chess.com, Lichess, ChessBase, and chat pastes — strips/retains `[%clk ...]`, `[%eval ...]`, `{comments}`, nested `(RAV sub-variations)`, NAG glyphs (`$1`–`$6`, `!`, `??`, etc.), multi-game pastes (returns list for selector), bare move lists without headers, single FEN strings, and odd whitespace/Unicode dashes.
  - **`EcoOpeningTrie.kt`:** Parses bundled `assets/eco_openings.json` (3,000+ genuine ECO A00–E99 lines) into a compact move-sequence Trie for O(ply) book matching + opening explorer continuations.
  - **`ExpectedPoints.kt`:** `EP(cp) = 1 / (1 + exp(-0.00368208 * cp))` from mover's perspective, plus strictly monotonic forced-mate mapping (`M1 > M2 > ... > +∞ cp`).
  - **`MoveClassifier.kt` (`MultiPV 3` per ply):**
    - **Book:** Matched in ECO Trie.
    - **Brilliant (`!!`):** ALL 4 required: (1) `EP_loss <= 0.02`, (2) sacrifices/leaves a non-pawn piece tactically en prise verified by material delta + SEE, (3) `EP_before < 0.85`, (4) uniquely critical (`EP_best - EP_second >= 0.08`).
    - **Great (`!`):** Non-sacrifice, `EP_best - EP_second >= 0.12`, `EP_loss <= 0.02`.
    - **Best (`★`):** PV #1 or `EP_loss <= 0.015`.
    - **Excellent:** `<= 0.04` | **Good:** `<= 0.08` | **Inaccuracy (`?!`):** `<= 0.14` | **Mistake (`?`):** `<= 0.24` | **Blunder (`??`):** `> 0.24` or allows/blows forced mate.
    - **Miss (`✕`):** Prior opponent move had `opp_EP_loss >= 0.14` and mover failed to punish (`EP_loss >= 0.10`).
  - **`AccuracyCalculator.kt`:** Per-move `103.1668 * exp(-0.04354 * delta_win_pct) - 3.1669` clamped `[0, 100]`, volatility-weighted overall Accuracy %, Opening/Middlegame/Endgame grades, and Estimated Elo.
  - **`TacticalMotifDetector.kt`:** Fork, Pin, Skewer, Discovered Check/Attack, Hanging Piece, Back-Rank Mate, Trapped Piece, Passed Pawn, King Safety → crisp Coach explanations + **"Show Best Line"** + **"Retry Your Mistakes"** drill controller.
  - **`GameReviewEngine.kt`:** Coroutine + `StateFlow` pipeline calling `libarchon.so` (`MultiPV 3`), cancellable, persisted in Room DB.
  - **`OnlineGameImporter.kt`:** Chess.com Public API + Lichess API username fetchers with proper headers, timeouts, rate-limit handling, and friendly offline errors.
- **Gate 4 (JUnit Test Suite via CI `./gradlew testDebugUnitTest`):**
  - Messy Chess.com/Lichess PGNs (`[%clk]`, `[%eval]`, nested RAVs, NAGs, bare move lists, multi-game pastes) + valid/invalid FEN parsing.
  - 10+ crafted chess positions verifying exact `Brilliant`, `Great`, `Book`, `Blunder`, `Miss`, and calibrated Accuracy %.

---

### Milestone 5: Native Jetpack Compose Material 3 Android UI (`/android`)
- **Design System:** Obsidian-Slate dark theme (`#0B0F17` background, `#131A26` surface, `#1C2536` card), semantic classification palette, `enableEdgeToEdge()` with safe `WindowInsets`, one-handed thumb-zone navigation.
- **60 FPS Custom `Canvas` Chessboard (`ChessBoardCanvas.kt`):**
  - Drag-and-drop (raised vertical finger offset so thumb never hides the piece) **and** tap-to-move, smooth move animations, legal move dots, capture rings, last-move highlight, check glow, promotion bottom sheet, flip, coordinates, 4 themes (Obsidian, Emerald, Walnut, Midnight).
  - Crisp vector chess pieces (`res/drawable/`), subtle bundled WAV sound cues (`SoundPool`), and haptic feedback.
  - Overlay layer: color-coded Multi-PV arrows, user touch-toggleable annotation arrows, and crisp floating classification badges (`!!`, `!`, `★`, `?!`, `?`, `??`, `✕`) pinned to top-right of the destination square.
- **5 Bottom-Navigation Tabs:**
  1. **Paste / Import (Home Hub):** PGN/FEN text box, 1-tap **Paste from Clipboard**, auto-detect badge (`PGN Detected` / `FEN Detected` / `N Games Found`), 1-tap **Analyze & Review**, SAF `.pgn` file picker, Chess.com & Lichess username importer, and Room-backed Saved Games & Review History.
  2. **Game Review:** Animated Eval Bar + toggleable Interactive Eval Graph (tap/scrub any ply), Coach Card + classification badge + explanation + **Show Best Line** + **Retry Mistakes** interactive drill, horizontal move strip, and swipeable Report Card (Accuracy %, Est. Rating, `!!`–`??` counts, phase grades).
  3. **Play Bots:** 6 presets (Beginner 600, Club 1200, Tactician 1600, Master 2100, GM 2500, Archon Unchained) + custom Elo slider, time controls, hints, takeback, live Coach toggle, post-game **Review Game** + **Save to ARCHON Memory**.
  4. **Analysis Board:** Free board with live Multi-PV (1–3 lines, tappable to explore), depth, NPS, WDL bar, offline **ECO Opening Explorer**, FEN copy/paste bar, and optional Syzygy readout.
  5. **Brain & Settings:** Active `.nnue` metadata, live ARM NEON NPS benchmark, `archon.exp` learned-positions count + **Learn From Saved Losses Now**, SAF **Import Custom `.nnue` Brain** (validates `"ARCH"` magic & CRC32 before swap), **Export Mistake PGNs for Training** share intent, Threads (`1–4`, default `2`) & Hash (`16–256 MB`, default `32 MB`) sliders, theme/sound/haptic toggles, and optional Syzygy SAF folder picker.
- **Gate 5:** Zero compile errors, JNI ProGuard rules intact, and unit tests green in CI.

---

### Milestone 6: Android Packaging, GitHub Actions APK Builder & Final Report
- **Gradle & NDK:** `AGP 8.7.3`, `Kotlin 2.0.21` (Compose compiler plugin), `JDK 21`, `compileSdk = 35`, `minSdk = 26`, `targetSdk = 35`, `NDK 27.1.12297006`, `abiFilters += listOf("arm64-v8a")`, `org.gradle.jvmargs=-Xmx2048m`, R8/ProGuard keep rules for `com.archon.chess.engine.NativeEngine`.
- **CI Workflow (`.github/workflows/build-apk.yml`):**
  - Job 1 (`engine-checks`): Compiles `archon-cli`, runs Perft spot-check + Gate 2 tactical/MultiPV/WDL/`archon.exp` tests + Gate 3 Python-vs-C++ parity & memory-load test.
  - Job 2 (`build-apk`): Sets up JDK 21, Android SDK, NDK `27.1.12297006`, CMake, runs `./gradlew testDebugUnitTest assembleDebug` via `gradle/actions/setup-gradle`, copies APK to `ArchonChess-arm64.apk`, and uploads artifact.
- **Docs & Final Verification:** Complete `README.md` (build/install/Colab retraining steps), run final `archon-cli bench` on phone, finalize `PROGRESS.md`, and emit the 5-line **Final Gate Card**.

---

## Execution Protocol & Verification Commands

After approval, execute strictly **one milestone at a time**, updating `PROGRESS.md` and outputting a 5-line **Gate Card** after each milestone:

```bash
# Milestone 1 (local phone clang++)
cmake -S "engine" -B "engine/build" -DCMAKE_BUILD_TYPE=Release && cmake --build "engine/build" -j4
"engine/build/archon-cli" perft

# Milestone 2 (local phone clang++)
"engine/build/archon-cli" test

# Milestone 3 (local phone clang++ + pure Python stdlib)
python3 "trainer/bootstrap_weights.py" --out "android/app/src/main/assets/archon-default.nnue"
python3 "trainer/export_nnue.py" --verify-cpp "engine/build/archon-cli" "android/app/src/main/assets/archon-default.nnue"
"engine/build/archon-cli" nnue-check "android/app/src/main/assets/archon-default.nnue"

# Milestones 4–6 (GitHub Actions CI — or locally if JDK/SDK/NDK added later)
cd "android" && ./gradlew testDebugUnitTest assembleDebug

# Milestone 6 final benchmark (local phone clang++)
"engine/build/archon-cli" bench
```

### Manual Verification Checklist (On-Device After Installing `ArchonChess-arm64.apk`)
1. Paste messy Chess.com PGN (with `[%clk]`, `[%eval]`, comments) → confirm auto-detect badge, Game Review classifications, Eval Bar/Graph, Best Line preview, and Retry Mistakes drill.
2. Play a bot game, blunder a tactic intentionally, tap **Save to ARCHON Memory**, verify `archon.exp` count increments and trap is avoided on rematch.
3. Run live ARM NEON NPS benchmark, confirm safe `2 threads / 32 MB Hash` defaults, export mistake PGNs, and import a custom `.nnue` file via picker.
4. Load a real Chess.com/Lichess username and test offline fallback when disconnected.
