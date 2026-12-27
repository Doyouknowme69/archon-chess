# ARCHON Chess (Android)

**ARCHON Chess** is a native, offline-capable Android chess engine and Game Review app built with **Kotlin + Jetpack Compose (Material 3)** and an original **C++20 + ARM NEON NNUE engine (`libarchon.so`)**.

Tuned for mid-range Android 12+ phones (`minSdk 26`, `targetSdk 35`, `arm64-v8a`, default `2` threads / `32 MB` Hash, `16 KB` page-aligned for Android 15+).

## Key Features
- **Custom C++20 Chess Engine (`libarchon.so`):** Magic Bitboards, PVS/Alpha-Beta, Quiescence with SEE, NMP/RFP/LMR/Singular Extensions, Lockless 4-bucket TT, Lazy SMP, PeSTO HCE fallback, and optional MIT Fathom Syzygy probing.
- **ARM NEON SCReLU NNUE:** Dual-perspective `(768 -> 512) x 2 -> 1` with 8 piece-count output buckets, baseline ARMv8-A `asimd` vectorization, bundled `archon-default.nnue` (`~786 KB`), and custom `.nnue` import.
- **On-Device Mistake Learning (`archon.exp`):** Compact Zobrist experience table saved inside app storage so ARCHON avoids repeating blunders on the very next game.
- **Flagship Game Review:** Multi-PV 3 classification (`Book`, `Brilliant !!`, `Great !`, `Best`, `Excellent`, `Good`, `Inaccuracy ?!`, `Mistake ?`, `Blunder ??`, `Miss ✕`), Expected Points accuracy %, phase grades, tactical motif Coach, Show Best Line, and Retry Mistakes drill.
- **Bulletproof PGN / FEN Paster & Importers:** Paste messy Chess.com/Lichess/chat PGNs (`[%clk]`, `[%eval]`, nested variations, NAGs, multi-game pastes, bare move lists, FENs), pick `.pgn` files, or fetch recent Chess.com / Lichess games by username.
- **Offline ECO Opening Explorer:** `3,865` CC0 named lines bundled in `android/app/src/main/assets/eco_openings.json`.
- **60 FPS Compose Canvas Board:** Drag-and-drop (raised thumb offset) + tap-to-move, Multi-PV & user annotation arrows, floating move badges, 4 board themes, Staunton vector pieces, haptics, and synthesized WAV sound cues.

---

## 1. Build & Download `ArchonChess-arm64.apk` (GitHub Actions)
1. Create a GitHub repository and push the contents of this `chess engine` folder to it.
2. Open the **Actions** tab → **Build ARCHON Chess APK**. (It runs automatically on every push, or tap **Run workflow** manually.)
3. Wait for both jobs to turn green:
   - `Native C++20 Engine Checks` (`selftest`, Gate 2 tactics/MultiPV/stop/WDL/`archon.exp`, `nnue-check`, Python-vs-C++ parity, NNUE `bench 7`)
   - `Build arm64-v8a Android APK` (`gradle testDebugUnitTest` + `gradle assembleDebug` compiling `libarchon.so` for `arm64-v8a`)
4. Under **Artifacts**, tap **`ArchonChess-arm64.apk`** — it uploads with `archive: false`, so it downloads straight as an installable `.apk` with no unzipping needed.

> **Optional Release Signing:** Add repository secrets `ARCHON_KEYSTORE_BASE64`, `ARCHON_KEYSTORE_PASSWORD`, `ARCHON_KEY_ALIAS`, and `ARCHON_KEY_PASSWORD` to switch CI output automatically to a shrunk, release-signed APK. Without those secrets, CI outputs a ready-to-install debug-signed APK.

---

## 2. Install on Samsung Galaxy M31 Prime (or any arm64-v8a Android phone)
1. Tap the downloaded `ArchonChess-arm64.apk` in your browser Downloads or **My Files**.
2. If prompted, allow **Install unknown apps** for your browser / Files app.
3. Tap **Install**, then launch **ARCHON Chess**.
4. Safe defaults are preconfigured for 6 GB RAM phones (`2` threads, `32 MB` Hash). You can adjust them anytime in the **Brain** tab.

---

## 3. Paste PGNs & Use Game Review
1. Open the **Paste** tab and tap **Paste from Clipboard** (or load a `.pgn` file / fetch a Chess.com or Lichess username).
2. Confirm the auto-detect pill (`PGN`, `FEN`, or `N Games Found`). For multi-game pastes, pick the game you want.
3. Tap **Analyze & Review** to run offline Multi-PV 3 review in the **Review** tab.
4. Tap any point on the **Eval Graph** or move strip to jump, tap **Show Best Line** to preview the engine's refutation, and tap **Retry Mistakes** to drill your blunders interactively.
5. After playing bots in the **Play** tab, tap **Save to ARCHON Memory** (or **Learn From Saved Losses Now** in **Brain**) to update `archon.exp`.

---

## 4. Train Stronger `.nnue` Brains on Google Colab
1. Open the **Brain** tab and tap **Export Mistake PGNs for Training** to share your saved losses (`archon_mistakes.pgn`).
2. Open [`trainer/archon_colab_train.ipynb`](trainer/archon_colab_train.ipynb) in [Google Colab](https://colab.research.google.com/) (free **T4 GPU** runtime works right from your phone browser).
3. Run the notebook cells to stream Lichess open-data evaluations/puzzles, mine your uploaded mistake PGNs (`4x` cliff oversampling via `mine_mistakes.py`), train in PyTorch on 32-byte `BulletFormat` shards, verify C++ parity (`max_abs_err <= 3 cp`), and download `archon-genX.nnue`.
4. Back in ARCHON Chess → **Brain** → **Import Custom `.nnue` Brain**, select the downloaded `.nnue` file to activate it immediately offline.

---

## Local Engine Verification (`clang++`)
To test the C++20 engine directly on Android (Termux) or Linux/macOS:
```bash
cmake -S "engine" -B "engine/build" -DCMAKE_BUILD_TYPE=Release -DARCHON_BUILD_CLI=ON -DARCHON_BUILD_JNI=OFF
cmake --build "engine/build" -j
"engine/build/archon-cli" selftest
"engine/build/archon-cli" perft
"engine/build/archon-cli" test
"engine/build/archon-cli" nnue-check "android/app/src/main/assets/archon-default.nnue"
"engine/build/archon-cli" bench 7 "android/app/src/main/assets/archon-default.nnue"
```

## Project Layout
- `engine/` — Pure C++20 core, Magic Bitboards, Search, TT, Lazy SMP, ARM NEON NNUE, `archon.exp`, Fathom Syzygy, `archon-cli`, and `jni_bridge.cpp`.
- `android/` — Kotlin + Jetpack Compose Material 3 app, Canvas board, Game Review engine, ECO trie, PGN/FEN parser, SQLite history, assets, and JUnit tests.
- `trainer/` — 32-byte `BulletFormat` pipeline (`ingest_lichess.py`, `mine_mistakes.py`, `train.py`, `export_nnue.py`, `bootstrap_weights.py`, `parity_check.py`, `archon_colab_train.ipynb`).
- `.github/workflows/build-apk.yml` — Automated engine checks, JUnit tests, and `ArchonChess-arm64.apk` builder.

## Credits & Licenses
- Syzygy probing: vendored MIT [`jdart1/Fathom`](engine/third_party/fathom/LICENSE).
- ECO Opening Book: CC0 [`lichess-org/chess-openings`](https://github.com/lichess-org/chess-openings).
- Bootstrap HCE & NNUE distillation: PeSTO tapered piece-square tables.
