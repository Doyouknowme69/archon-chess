# ARCHON Chess (Android) — v1.0

**ARCHON Chess** is a free, open-source, offline-first **Android chess engine, coach, puzzle trainer, and opening studio** built natively with **Kotlin + Jetpack Compose (Material 3)** and an original **C++20 + ARM NEON NNUE engine (`libarchon.so`)**.

Engineered to fly at **60 FPS** on mid-range Android 12+ devices (`minSdk 26`, `targetSdk 35`, `arm64-v8a`, safe `2` threads / `32 MB` Hash defaults, `16 KB` page-aligned for Android 15+).

---

## Direct Download (No Login Required)

1. Open the **[Releases](../../releases/latest)** page on GitHub.
2. Tap **`ArchonChess-arm64.apk`** to download directly onto your Android phone.
3. Open the downloaded file, allow **Install unknown apps** if prompted, and tap **Install**.

> Developers can also download CI artifacts from **Actions → Build ARCHON Chess APK** (`archive: false`, direct `.apk`). Push a version tag (`git tag v1.0.0 && git push origin v1.0.0`) to publish a public Release automatically.

---

## What's Inside v1.0

### Original C++20 + ARM NEON NNUE Engine (`libarchon.so`)
- Magic Bitboards (`~43–46M NPS` Perft on arm64 phones), PVS/Alpha-Beta, Quiescence + SEE, NMP/RFP/LMR/Singular Extensions, Lockless 4-bucket TT, Lazy SMP, PeSTO HCE fallback, and optional MIT Fathom Syzygy probing.
- Dual-perspective `(768 -> 512) x 2 -> 1` **SCReLU NNUE** with 8 piece-count output buckets and baseline ARMv8-A `asimd` NEON SIMD (`0 cp` parity error vs Python reference).
- Live `.nnue` brain swapping straight from phone storage.

### World Opening Encyclopedia (3,865+ Playable Lines) + 78 Curated Courses
- **3,865 CC0 World Opening Encyclopedia entries** (`assets/eco_openings.json`, verified `0` illegal moves in `archon-cli`) — browseable at 60 FPS with instant search, `White / Black`, `Opening / Gambit / Trap / Defense / Attack`, and **ECO A–E** filters.
- **Every single Encyclopedia entry is playable** in both **Learn Mode** (smart auto-generated move explanations via `ChessPosition` + `TacticalMotifDetector`) and **Rating-Controlled Practice** (`600–2800`, Strict Drill / Live Sparring).
- **78 Hand-Annotated Flagship Courses** (`assets/curated_openings.json`, `40W / 38B`, `91` lines, `902` plies) featuring **Alien Gambit**, **Stafford Gambit**, **Eric Rosen Stafford Trap**, **Lasker Underpromotion Trap**, **Tennison (ICBM)**, **Halloween**, **Jerome**, **Muzio**, **Nakhmanson**, **Traxler**, **Siberian**, **Cow Opening**, **Jobava London**, **Fried Liver**, **Legal's Mate**, **Noah's Ark**, **Marshall Attack**, and more.

### Flagship Training, Coach & Analysis Modes
- **Play With Coach:** 6 selectable personas (*Coach Levy*, *Coach Danny*, *Coach Magnus*, *Coach Judit*, *Coach Vishy*, *Coach ARCHON*) with real-time move badges, fixed non-jumping feedback bar, **Smart Blunder Pause** (`Take Back & Retry` vs `Play On`), and **Ask Coach** red-threat / gold-plan arrows.
- **20 Bots & Non-Repeating Dialogue:** 5 categories (*Casual*, *Club & Gambits*, *Creators*, *Legends*, *Boss*) with 20 bespoke multi-color portraits and a 6-line non-repeating ring buffer across 20 reaction triggers (*Barnaby 300* → *ARCHON Unchained*, *Levy*, *Andrea & Alexandra Botez*, *Hikaru*, *Magnus*, *Tal*, *Judit*, *Vishy*, *Fischer*, *Kasparov*, *Rico*).
- **Pass & Play (Local 2-Player):** **Face-to-Face 180°** tabletop rotation, **Auto-Flip**, and **Fixed** modes with dual increment clocks (`1+0`–`15+10` + Unlimited), pause, draw offers, and 1-tap Review This Match.
- **Puzzles Hub:** **54 verified offline tactical puzzles** (`600–2400` Elo across 10 themes), **Lichess & Chess.com Daily/Random** puzzles cached in SQLite, **Puzzle Rush** (`3-Min Blitz` & `3-Strikes Survival`), and **Your Mistake Drills**.
- **Game Review & Bulletproof PGN/FEN Paster:** Multi-PV 3 classification (`Book`, `Brilliant !!`, `Great !`, `Best`, `Excellent`, `Good`, `Inaccuracy ?!`, `Mistake ?`, `Blunder ??`, `Miss ✕`), Expected Points accuracy %, Interactive Eval Graph, tactical Coach explanations, Show Best Line, and Retry Mistakes.
- **Hybrid Online / Offline Analysis:** Local NEON engine + bundled 3,865 ECO Explorer, plus **Lichess 7-Piece Tablebase** (`pieces <= 7`), optional **Cloud Eval**, and optional read-only **Lichess Token (`lip_...`)** Opening Explorer.

### Autonomous Self-Learning & Personal Mistake Analytics
- **ARCHON Auto-Learner:** Fetches public top GM games from Chess.com Leaderboards and Lichess rapid/blitz top players (no login required, HTTP `429 Retry-After` backoff), deduplicates via SQLite, reinforces `archon.exp` with good opening patterns and `>= 150 cp` blunder refutations, writes `archon_auto_corpus.pgn` / `archon_auto_train.jsonl`, and supports optional **Wi-Fi-only WorkManager** scheduling.
- **Your Mistakes Hub:** Incremental Lichess & Chess.com sync with **local timezone timestamps** (e.g. `27 Dec • 7:24 PM IST`), remaining clock `<30s` / `<10s` pressure badges, pattern insights, filter chips, 1-tap **Drill Now**, and Colab export.

---

## Train Stronger `.nnue` Brains on Google Colab
1. Export your mined mistake PGNs or auto-learned GM corpus from the **Brain & Auto-Learner** screen.
2. Open [`trainer/archon_colab_train.ipynb`](trainer/archon_colab_train.ipynb) in [Google Colab](https://colab.research.google.com/) (free **T4 GPU** works right from your phone browser).
3. Download the trained `archon-genX.nnue` and load it directly in **Brain → Import `.nnue`**.

---

## Build Locally (Optional)
```bash
# C++20 engine CLI & verification suite
cmake -S "engine" -B "engine/build" -DCMAKE_BUILD_TYPE=Release -DARCHON_BUILD_CLI=ON -DARCHON_BUILD_JNI=OFF
cmake --build "engine/build" -j
"engine/build/archon-cli" selftest
"engine/build/archon-cli" test
"engine/build/archon-cli" nnue-check "android/app/src/main/assets/archon-default.nnue"
"engine/build/archon-cli" bench 7 "android/app/src/main/assets/archon-default.nnue"

# Android Release APK (requires JDK 17, Gradle 8.11+, Android SDK 35, NDK 27.1.12297006)
cd android && gradle testDebugUnitTest assembleRelease
```

---

## Project Layout
- `engine/` — Pure C++20 core, Magic Bitboards, Search, TT, Lazy SMP, ARM NEON NNUE, `archon.exp`, Fathom Syzygy, `archon-cli`, and `jni_bridge.cpp`.
- `android/` — Native Kotlin + Jetpack Compose Material 3 app, 60 FPS Canvas board, Game Review, Puzzles, Play Coach, Auto-Learner, SQLite history, assets (`curated_openings.json`, `eco_openings.json`, `archon-default.nnue`), and JUnit tests.
- `trainer/` — 32-byte `BulletFormat` pipeline (`ingest_lichess.py`, `mine_mistakes.py`, `train.py`, `export_nnue.py`, `bootstrap_weights.py`, `parity_check.py`, `archon_colab_train.ipynb`).
- `.github/workflows/build-apk.yml` — Automated engine checks, JUnit suite, R8 Release APK build, and automatic GitHub Release publisher on `v*` tags.

## Credits & Licenses
- **ARCHON Chess:** [MIT License](LICENSE).
- **World Opening Encyclopedia (`eco_openings.json`):** CC0 1.0 Public Domain via [`lichess-org/chess-openings`](https://github.com/lichess-org/chess-openings).
- **Syzygy Tablebase Probing:** MIT [`jdart1/Fathom`](engine/third_party/fathom/LICENSE).
- **Bootstrap HCE & NNUE Distillation:** PeSTO tapered piece-square tables.
