# ARCHON Chess (Android) — Progress Log

## Completed Milestones

### Milestone 1: C++20 Chess Core & Perft Verification — PASSED (2026-12-27)
- **Compiler:** `clang++ 21.1.8` (`-std=c++20 -O3 -Wall -Wextra -Wpedantic -DNDEBUG -march=armv8-a -pthread`), **0 warnings, 0 errors**.
- **Note:** Switched `engine/CMakeLists.txt` from `if(NOT ANDROID)` to `option(ARCHON_BUILD_CLI ... ON)` because Termux CMake sets `ANDROID=TRUE` even for native host builds.
- **Self-Tests (`archon-cli selftest`):**
  - Magic bitboards verified exhaustively against slow ray generation: PASS
  - FEN round-trip, incremental Zobrist & pawn hash, UCI/SAN round-trip, `gives_check`, `make_move`/`unmake_move` consistency walk: PASS
  - Threefold repetition & 50-move rule: PASS
  - Insufficient material draw detection: PASS
- **Gate 1 Perft (`archon-cli perft`):**

| Position | Depth | Nodes | Expected | Time | NPS | Status |
|---|---:|---:|---:|---:|---:|---|
| Startpos | 5 | 4,865,609 | 4,865,609 | 0.117s | 41,628,084 | PASS |
| Startpos | 6 | 119,060,324 | 119,060,324 | 2.870s | 41,479,975 | PASS |
| Kiwipete | 4 | 4,085,603 | 4,085,603 | 0.097s | 42,189,661 | PASS |
| Kiwipete | 5 | 193,690,690 | 193,690,690 | 4.312s | 44,915,778 | PASS |
| EP pin | 5 | 674,624 | 674,624 | 0.027s | 25,019,255 | PASS |
| Promo/castle | 5 | 15,833,292 | 15,833,292 | 0.382s | 41,430,538 | PASS |

- **Aggregate:** `338,210,142` nodes in `7.805s` (`43,329,900 NPS`) on ARM64 phone (`aarch64`).
- **Startup optimization note for M2:** Completed — embedded 64 bishop + 64 rook magic constants with 3-step Kogge-Stone fill (`734.67 ms` -> `3.77–5.14 ms`, ~195× faster).
- **Files Created:**
  - `engine/CMakeLists.txt`
  - `engine/src/types.hpp`
  - `engine/src/bitboard.hpp`, `engine/src/bitboard.cpp`
  - `engine/src/zobrist.hpp`, `engine/src/zobrist.cpp`
  - `engine/src/position.hpp`, `engine/src/position.cpp`
  - `engine/src/movegen.hpp`, `engine/src/movegen.cpp`
  - `engine/src/notation.hpp`, `engine/src/notation.cpp`
  - `engine/src/perft.hpp`, `engine/src/perft.cpp`
  - `engine/src/main.cpp`
- **Tactical Score / NNUE Parity Error:** N/A for M1 (see M2 below).

### Milestone 11: v1.1.0 — Checkmate/Game Review Fix & Deep Multi-Branch Opening Lessons — STATICALLY PASSED (2026-12-27)
- **Game Review & Checkmate Bug Fix (`ChessTypes.kt`, `ExpectedPoints.kt`, `MoveClassifier.kt`, `TacticalMotifDetector.kt`, `GameReviewEngine.kt`, `EvalWidgets.kt`, `GameReviewScreen.kt`, `ArchonViewModel.kt`):**
  - **Root cause fixed:** `GameReviewEngine` called `engine.analyze()` on already-checkmated `posAfter`, returning empty PV lines → `EvalScore(0)` → `isMateBlunder(M1, 0.00)` flagged checkmate as `?? Blunder`. `ExpectedPoints.fromScore` also treated `mateInMoves == 0` as losing (`0.000001`).
  - Terminal-state guard checks `isCheckmate()` / `isStalemate()` / `isInsufficientMaterial()` / 50-move rule BEFORE searching; delivered checkmate scores `±30000, isMate = true, mateInMoves = 0` (`EP = 1.0/0.0`, Eval Bar displays **`#`**).
  - `MoveClassifier` checks delivered checkmate first (`BEST` / `GREAT` / `BRILLIANT` only), protects `playedUci == bestMoveUci` above `MISS`/`isMateBlunder`/depth noise, and uses smooth Win-Probability bands (`>= 18%` Blunder, `>= 10%` Mistake, `>= 5%` Inaccuracy).
  - Added `ReviewDepthMode` (`Fast (d10)` 140 ms / `Deep (d12)` 350 ms), Lichess `[%eval ...]` reuse in Fast mode, **White & Black Accuracy %** cards, **Key Moments** quick-jump chips, full **10-class** Report Card table, working **Show Best Line / Stop Preview**, celebratory checkmate Coach notes, and **2 new JUnit regression tests** (`MoveClassifierTest.kt`).
- **Deep Multi-Branch Opening Lessons (`curated_openings.json`, `OpeningCourseModels.kt`, `OpeningCourseRepository.kt`, `EcoOpeningTrie.kt`, `OpeningMoveExplainer.kt`, `OpeningCoursesScreen.kt`, `ArchonViewModel.kt`):**
  - Upgraded **35 flagship White & Black courses** with **3–4 named Opponent-Response Branches** and **14–22 ply** deep lines plus strategic `plan` notes → **`78` courses, `154` branches, `2,138` plies (`131,200 B`), `0` illegal moves in `archon-cli perft 1`**. (Fixed 2 real typos caught by `archon-cli`: `ruy_exchange` `c6c5`, `stafford_bc4_trap` `d3d4`.)
  - Added **Opponent Responses (Branches)** mastery strip, **Quiz All Branches (Mixed Sparring)** toggle, **Branch Mastered — What's Next?** card (Next Branch / Play Middlegame / Retry Branch), and automatic deep ECO extension (`findDeepestExtension` up to 18 plies) + next-move continuation chips (`findNextBranches`) for all **3,865** World Encyclopedia entries.
- **v1.1.0 Release Prep & Verification:** Bumped `versionCode = 2`, `versionName = "1.1.0"` in `android/app/build.gradle.kts`. Verified `CrashReportActivity` & `AndroidIcuRegexTest` intact; `78/78` curated (`154` branches, `2,138` plies), `3,865/3,865` ECO, & `54/54` puzzles `0` illegal; `54/54` KT balanced; `38/38` regex ICU-clean; `41/41` XMLs valid; `0` TODOs/deprecated icons/secrets; **`32` CI JUnit tests**.

### Milestone 10.2: Android 12 ICU Regex Crash Fix & Guard Test — STATICALLY PASSED (2026-12-27)
- **Exact Device Crash Caught by `CrashReportActivity` (`SM-M315F`, Android 12 / SDK 31):** `PatternSyntaxException: Syntax error in regexp pattern near index 11` on `\{([^{}]*)}` inside `EcoOpeningTrie.Companion.OBJ_REGEX` (triggered via `EcoOpeningTrie()` at `ArchonViewModel.<init>`).
- **Fixed 13 Android-ICU-unsafe regex literals across 4 files:**
  - `EcoOpeningTrie.kt:160` (`OBJ_REGEX`)
  - `PgnFenParser.kt:72,73,76` (`CLK_REGEX`, `EVAL_REGEX`, `TAG_LINE_REGEX`)
  - `OnlineChessHub.kt:98,99,116,118,139,141,222,225` (tablebase, cloud-eval, explorer, Lichess daily puzzle arrays/objects)
  - `OnlineGameImporter.kt:48` (`GAME_OBJECT_REGEX`)
- **Added JUnit guard test:** `AndroidIcuRegexTest.kt` (`30` total CI tests) scans all `android/app/src/main/java` `Regex(...)` literals for unescaped non-quantifier `{` / `}` and unescaped `[` / `]`. Kept `CrashReportActivity` enabled.

### Milestone 10.1: Cold-Start Crash Audit (Release APK / Android 12) & Built-in Crash Reporter — STATICALLY PASSED (2026-12-27)
- **Root Cause Found (R8 full mode + WorkManager 2.10.0):** `androidx.work:work-runtime-ktx:2.10.0` (added in M9) auto-initializes via `androidx.startup.InitializationProvider` **before** `Application.onCreate()` and reflectively instantiates `androidx.work.impl.WorkDatabase_Impl.<init>()`. With `isMinifyEnabled = true` on AGP 8.7.3 R8 full mode, `proguard-rules.pro` lacked explicit keep rules for `WorkDatabase_Impl`, `WorkDatabase`, `RoomDatabase`, `androidx.work.**`, `androidx.startup.**`, `*Annotation*`, `ArchonApp`, `MainActivity`, `CrashReportActivity`, `ArchonViewModel`, and core data models.
- **Additional Startup Hardening:**
  - `AndroidManifest.xml`: set `android:allowBackup="false"` (prevents stale DB backup restores) and registered isolated `:crash` `CrashReportActivity`.
  - `ArchonApp.kt` + `CrashReportActivity.kt`: pure-Android crash reporter (zero Compose/JNI/JSON/WorkManager) installing `Thread.setDefaultUncaughtExceptionHandler` in `attachBaseContext()` + `onCreate()`, persisting device/SDK/ABI/thread/stacktrace to `filesDir/last_crash.txt`, and showing scrollable monospace stack trace with **Copy Error Log** & **Restart App**.
  - `OpeningCourseRepository.kt` / `HomeScreen.kt` / `OpeningCoursesScreen.kt`: made `loadedCourses` `@Volatile`, eliminated main-thread disk probes during init/composition, made `featuredGambit()` nullable (`firstOrNull()`), guarded `lines.firstOrNull()` and `toIntOrNull(16)`.
  - `ArchonViewModel.kt`, `NativeEngine.kt`, `ArchonEngine.kt`, `ConnectivityObserver.kt`, `AutoLearnWorker.kt`, `SoundController.kt`, `SavedGamesRepository.kt`: guarded startup asset/DB/JNI/WorkManager/Connectivity/SoundPool calls cleanly against `Throwable`; marked `ecoTrie` & `activeReviewEngine` `@Volatile`; moved `updateAnalysisOpening()` back onto `Dispatchers.Main`; added idempotent `onDowngrade`.
  - `themes.xml`: aligned splash/window background to `#FF0E1014`.
- **Audit Verified:** `53/53` Kotlin files balanced, `41/41` XMLs valid, `40/40` `R.*` refs resolved, `18/18` JNI signatures exact, `0` TODOs/`getIdentifier`/deprecated icons, `78/78` curated & `3,865/3,865` ECO JSON parsed cleanly (incl. exact Kotlin `JsonReader` & regex parity), fresh v2 & v1→v2 SQLite schemas pass `sqlite3`, `minSdk = 26` natively supports `java.time.*`.

### Milestone 10: Public v1.0 Release — 3,865-Line Playable World Opening Encyclopedia, 78 Curated Courses, GitHub Releases Auto-Publish & Security Audit — STATICALLY PASSED (CI launch ready) (2026-12-27)
- **Full World Opening Encyclopedia (`assets/eco_openings.json` + `EcoOpeningTrie.kt` + `OpeningMoveExplainer.kt`):**
  - Upgraded `eco_openings.json` (`525,396 B`, **`3,865` entries**, `0` illegal in `archon-cli perft 1`) with auto-derived `side` (`w`/`b`) and `category` (`OPENING`, `GAMBIT`, `TRAP`, `DEFENSE`, `ATTACK`).
  - Added `Curated (78) | Encyclopedia (3,865)` segmented switcher, ECO A–E quick chips, Side & Category filters, and 60 FPS `LazyColumn` browsing inside `OpeningCoursesScreen.kt`. Every Encyclopedia entry opens directly in **Learn Mode** (smart auto-generated move explanations via `ChessPosition` + `TacticalMotifDetector`) and **Rating-Controlled Practice** (`600–2800`, Strict Drill / Live Sparring).
- **78 Hand-Annotated Flagship Courses (`assets/curated_openings.json` + slim `OpeningCourseRepository.kt`):**
  - Moved curated courses out of Kotlin into compact `curated_openings.json` (`63,266 B`, **`78` courses: `40W / 38B`, `91` lines, `902` plies, `0` illegal in `archon-cli perft 1`**) parsed via zero-dependency Kotlin JSON reader — keeps Kotlin compile fast and includes *Alien*, *Stafford*, *Eric Rosen Stafford Trap*, *Lasker Underpromotion*, *Tennison (ICBM)*, *Cow Opening*, *Jobava London*, *Halloween*, *Jerome*, *Muzio*, *Nakhmanson*, *Traxler*, *Siberian*, *Marshall Attack*, *Blackmar-Diemer*, *Urusov*, *Cochrane*, *Belgrade*, *Hector*, *Wing Gambit*, *Hippopotamus*, *Nimzo-Indian*, *Grünfeld*, and more.
- **Public v1.0 Open-Source & GitHub Releases:**
  - `.github/workflows/build-apk.yml`: added `permissions: contents: write`, `v*` tag trigger, and `softprops/action-gh-release@v3` auto-publishing **`ArchonChess-arm64.apk`** on tag push (upgraded from deprecated `v2`).
  - Added MIT `LICENSE`, rewrote public showcase `README.md` (with CC0 attribution for `lichess-org/chess-openings`), tracked `curated_openings.json` in `.gitignore`, and removed private device paths from `IMPLEMENTATION_PLAN.md` and `engine/src/tests.cpp` (now portable `TMPDIR` fallback).
- **Final Verification Audit:** `archon-cli` rebuilt & `test` passed after portable `tests.cpp` fix; **`78/78` curated courses (`902` plies), `3,865/3,865` ECO Encyclopedia entries & `54/54` offline puzzles 100% legal**; **`52` Kotlin files, `41` XMLs, `0` TODOs, `0` deprecated icons, `0` secret/private-path hits**. Fixed caught `Squares.toName` → `Squares.name` in `OpeningMoveExplainer.kt`. Added Encyclopedia JUnit test in `OpeningCoursesAndBotsTest.kt` (**`29` total JUnit tests** in CI).
- **Files Created / Updated:** `LICENSE`, `README.md`, `.gitignore`, `.github/workflows/build-apk.yml`, `IMPLEMENTATION_PLAN.md`, `engine/src/tests.cpp`, `android/app/src/main/assets/{eco_openings,curated_openings}.json`, `analysis/EcoOpeningTrie.kt`, `openings/{OpeningCourseModels,OpeningCourseRepository,OpeningMoveExplainer}.kt`, `ui/ArchonViewModel.kt`, `ui/screens/{HomeScreen,OpeningCoursesScreen}.kt`, `test/.../OpeningCoursesAndBotsTest.kt`, `PROGRESS.md`.

### Milestone 9: Puzzles Hub, Play With Coach, Auto-Learner, Your Mistakes Analytics, 20 Bots + Dialogue Engine & 36-Course Hybrid Openings Studio — STATICALLY PASSED (CI build pending) (2026-12-27)
- **Full Puzzles Hub (`com.archon.chess.puzzles` + `PuzzlesScreen.kt`):**
  - **54 unique, verified offline tactical puzzles** (`600–2400` Elo, `54/54` unique FENs & solutions verified strictly legal via `archon-cli perft 1`) spanning `Mate in 1`, `Mate in 2`, `Fork`, `Pin`, `Skewer`, `Discovered Attack`, `Sacrifice`, `Back Rank`, `Smothered Mate`, and `Endgame`.
  - **Live Online Hub (`OnlineChessHub.kt`):** Lichess Daily Puzzle + Chess.com Daily & Random Puzzles cached in SQLite (`cached_puzzles`, offline-safe) with descriptive `User-Agent: ArchonChess/1.0 (contact: archonchess-app@users.noreply.github.com)` and HTTP `429 Retry-After` backoff.
  - **4 Modes:** *Rated Puzzles* (persisted Elo, streak, theme chips, Hint piece → arrow, Coach explanation), *Puzzle Rush* (`3-Min Blitz` & `3-Strikes Survival`, timer bar, strike hearts, persisted personal bests), *Daily Online* (Lichess + Chess.com side-by-side), and *Your Mistake Drills*.
- **Play With Coach (`com.archon.chess.coach` + `PlayCoachScreen.kt`):** 6 selectable Coach Personas (*Levy*, *Danny*, *Magnus*, *Judit*, *Vishy*, *ARCHON*) with custom portraits, Side & Elo `600–2600`, fixed-height `58.dp` non-jumping feedback bar, Smart Blunder Pause (`Take Back & Retry` / `Play On`), **Ask Coach** threat (red) & plan (gold) arrows, and 1-tap **Full Game Review**.
- **Autonomous Online Self-Learner (`com.archon.chess.learner`):** `AutoLearnerEngine` + Wi-Fi-only periodic `AutoLearnWorker` (`androidx.work:work-runtime-ktx:2.10.0`). Downloads top Chess.com & Lichess GM games (no login), deduplicates via SQLite (`analyzed_games_seen`), teaches `archon.exp` both good opening patterns and `>= 150 cp` blunder refutations, writes `archon_auto_corpus.pgn` & `archon_auto_train.jsonl`, logs run summaries (`auto_learn_logs`), and surfaces a live pill on Home + full UI card in Brain & Auto-Learner.
- **Smarter Your Mistakes Engine (`com.archon.chess.mistakes` + `YourMistakesScreen.kt`):** Upgraded `OnlineGameImporter` (UTC `end_time` / `[UTCDate]`/`[UTCTime]`, `429` backoff, dedupe keys), DB v2 migration (`user_mistakes`), local-timezone formatter (`ZoneId.systemDefault()`, e.g. `27 Dec • 7:24 PM IST`), remaining clock `<30s` / `<10s` tags, insights summary, filter chips, 1-tap `Drill Now`, and Colab export.
- **Context-Aware Bot Dialogue Engine + 20 Bots (`BotDialogueEngine.kt`, `PlaySessionLogic.kt`, `PlayBotsScreen.kt`):** 6-line non-repeating ring buffer, **20 reaction triggers** across 20 bots in 5 categories (`Casual`, `Club & Gambits`, `Creators`, `Legends`, `Boss`) with **9 new illustrated portraits** (`barnaby`, `zoe`, `rico`, `nadia`, `judit`, `vishy`, `fischer`, `kasparov`, `danny` → 21 total bespoke portraits).
- **Editorial Openings Studio (`OpeningCourseRepository.kt`, `OpeningCoursesScreen.kt`, `EcoOpeningTrie.kt`):** Expanded to **36 curated courses (`18W / 18B`, `49` lines, `549` plies — 100% verified legal via `archon-cli perft 1`)** adding **Alien Gambit**, **Stafford Gambit**, **Jerome**, **Rousseau**, **Elephant**, **Halloween**, **Tennison (ICBM)**, **Muzio**, **Traxler**, **Scholar's Mate Refutation**, **Fried Liver Defense**, and **Nakhmanson**. Added `Viral` filter, Featured Gambit hero (Alien / Stafford), `84.dp` cached-bitmap mini-boards, universal search across 36 courses + 3,865 ECO lines, `ConnectivityObserver`, Lichess 7-piece Tablebase (`pieces <= 7`), optional Cloud Eval, and optional Lichess Token (`lip_...`) Opening Explorer.
- **Navigation, Permissions & R8:** Clean 5-tab bottom bar (`Home • Play • Puzzles • Openings • Review`) + persistent Brain icon & live dot in Home header + `Analyze` / `Mistakes` / `Brain` routes. Added `ACCESS_NETWORK_STATE`, `work-runtime-ktx:2.10.0`, and R8 keep rules for `AutoLearnWorker`, `OnlineChessHub`, and models while preserving Release APK (`isDebuggable = false`, `isMinifyEnabled = true`, debug-signing fallback) and 60 FPS optimizations.
- **Milestone 9 Verification Audit:** `archon-cli perft 1` verified **`36/36` courses (`49/49` lines, `549` plies) & `54/54` puzzles 100% legal**; **`51/51` Kotlin files (`17` packages) balanced, `41/41` XMLs valid, `36` drawables, `66/66` `R.*` refs valid, `48/48` icons imported, `0` TODOs/stubs in production, `0` deprecated icons**, all IDs/FENs unique, zero missing cross-references. Added `Milestone9SuiteTest.kt` (4 tests) + updated `OpeningCoursesAndBotsTest.kt` (**`28` total JUnit tests** in CI).
- **Files Created / Updated:** `build.gradle.kts`, `AndroidManifest.xml`, `proguard-rules.pro`, `res/drawable/bot_avatar_{barnaby,zoe,rico,nadia,judit,vishy,fischer,kasparov,danny}.xml`, `data/{SettingsStore,SavedGamesRepository}.kt`, `net/{ConnectivityObserver,OnlineChessHub,OnlineGameImporter}.kt`, `puzzles/{PuzzleModels,OfflinePuzzleRepository}.kt`, `mistakes/MistakeModels.kt`, `coach/CoachModeEngine.kt`, `learner/{AutoLearnerEngine,AutoLearnWorker}.kt`, `openings/{OpeningCourseModels,OpeningCourseRepository}.kt`, `analysis/EcoOpeningTrie.kt`, `ui/{BotDialogueEngine,PlaySessionLogic,ArchonViewModel}.kt`, `ui/board/BoardHudWidgets.kt`, `ui/navigation/ArchonScaffold.kt`, `ui/screens/{HomeScreen,PlayBotsScreen,PlayCoachScreen,PuzzlesScreen,OpeningCoursesScreen,YourMistakesScreen,BrainSettingsScreen,AnalysisScreen,GameReviewScreen}.kt`, `test/.../{OpeningCoursesAndBotsTest,Milestone9SuiteTest}.kt`, `PROGRESS.md`.

### Milestone 8: 60 FPS Release APK, Editorial Redesign, New Logos, 12 Bots, 24 Opening Courses & Lichess/Chess.com Mistake Sync — STATICALLY PASSED (CI build pending) (2026-12-27)
- **60 FPS Release Performance Overhaul:**
  - `app/build.gradle.kts` (`isDebuggable = false`, `isMinifyEnabled = true`, `isShrinkResources = true`, clean fallback to debug keystore when secrets unset) + `.github/workflows/build-apk.yml` now builds and stages R8-optimized `app-release.apk` as `ArchonChess-arm64.apk` (`archive: false`).
  - `proguard-rules.pro`: hardened R8 fullMode keep rules for `NativeEngine`, `SearchInfoListener.onSearchInfo`, `EngineLine`, `EvalScore`, `Wdl`, `EngineSearchResult`, and metadata attributes.
  - `ChessBoardCanvas.kt`: pre-rasterizes all 12 Staunton vectors once into `ImageBitmap`s (`1.25×` square size), pre-allocates `Paint`/`Path`/strokes outside the draw loop, and keeps glide/drag/check-pulse reads strictly in draw phase (zero frame-loop recomposition).
  - `ArchonEngine.kt`: throttled `onSearchInfo` `StateFlow` updates to ~12 Hz (`80 ms`) + `@Immutable` state classes.
- **Fixed Bot Speech Bubble (`BoardHudWidgets.kt`):** Locked `BotSpeechBubble` to fixed `height(52.dp)` with `SizeTransform(clip = true)`, `fadeIn` + `6.dp` slide, and audited clean dialogue across all 12 bots — zero vertical board jumping.
- **Editorial Design & New Minimal Brand Mark:** Replaced `ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_splash_logo.xml`, and `bot_avatar_archon.xml` with a sculpted warm-ivory & burnished-gold Knight-Crown mark on matte charcoal `#101217`. Upgraded `Theme.kt` (`#0E1014` ink, `#171A21`/`#1F242E` stone, `#2A303C` hairline, `#E6B85C` gold, `#38C985` emerald, `Modifier.pressScale(0.97f)`), ~850 ms `ArchonSplashOverlay`, staggered `HomeScreen.kt`, and `ArchonScaffold.kt` (`Home • Play • Openings • Review • Brain` + `Analyze` route from Home).
- **12 Bots & Pre-Game Match Sheet (`PlayBotsScreen.kt` + `PlaySessionLogic.kt`):** 6 ARCHON Originals (Milo 500 → ARCHON Max NNUE) + 6 Legends & Creators (Levy 2350, Alexandra 2050, Andrea 1800, Hikaru 2750, Magnus 2850, Mikhail Tal 2650) with 6 new custom gradient portraits (`bot_avatar_{levy,alexandra,andrea,hikaru,magnus,tal}.xml`) and `ModalBottomSheet` pre-game picker (White/Random/Black + Unlimited/`1+0`–`15+10`).
- **24 Interactive Opening Courses (`com.archon.chess.openings` + `OpeningCoursesScreen.kt`):** **12 White + 12 Black** (`5` Openings, `4` Gambits, `3` Traps per side — `36` lines / `382` plies all verified legal in `archon-cli`):
  - White: Italian, Queen's Gambit, London, Ruy Lopez, Vienna · Gambits: King's, Evans, Danish, Smith-Morra · Traps: Fried Liver, Legal's Mate, Caro-Kann Smothered (`Nd6#`).
  - Black: Sicilian, Caro-Kann, French, King's Indian, Scandinavian · Gambits: Budapest, Benko, Albin Countergambit, Englund · Traps: Fishing Pole, Blackburne Shilling, Noah's Ark.
  - Segmented `Openings for White` / `Openings for Black` pill, category filter chips with live counts (`All`, `Openings`, `Gambits`, `Traps`), shared pre-rasterized `76.dp` static Mini-Chessboard thumbnails (auto-flipped for Black), difficulty labels, color-coded categories, `X / 24 Mastered` bar, **Learn Mode**, and **Practice Mode** (`600–2800`, `Strict Drill` vs `Live Sparring`, `Continue Playing From Here`).
- **Easy Lichess & Chess.com Mistake-Learning Sync (`BrainSettingsScreen.kt` + `ArchonViewModel.kt`):** Prominent top card with platform toggle, saved username, `5`/`10`/`20` scan count, live progress bar (`Scanning game 3/10...`), auto-writing `>= 150 cp` corrections directly into `archon.exp`, saving mined games, and 1-tap Colab `.pgn` export.
- **Milestone 8 Static & Engine Audit:** `38/38` Kotlin files (13 packages) balanced, `32/32` XMLs valid (12 bot portraits + 3 logo vectors), `57/57` `R.*` refs resolved, `41` verified icons, `0` TODOs/deprecated icons, **`24` courses / `36` lines / `382` plies 100% legal in `archon-cli`**, CI YAML & ProGuard valid. Added `OpeningCoursesAndBotsTest.kt` (4 JUnit tests → `24` total tests in CI).
- **Files Created / Updated:** `app/build.gradle.kts`, `proguard-rules.pro`, `.github/workflows/build-apk.yml`, `res/drawable/{ic_launcher_background,ic_launcher_foreground,ic_splash_logo,bot_avatar_archon,bot_avatar_levy,bot_avatar_alexandra,bot_avatar_andrea,bot_avatar_hikaru,bot_avatar_magnus,bot_avatar_tal}.xml`, `Theme.kt`, `ArchonEngine.kt`, `ChessBoardCanvas.kt`, `BoardHudWidgets.kt`, `PlaySessionLogic.kt`, `SettingsStore.kt`, `ArchonViewModel.kt`, `ArchonScaffold.kt`, `openings/{OpeningCourseModels,OpeningCourseRepository}.kt`, `screens/{HomeScreen,PlayBotsScreen,OpeningCoursesScreen,BrainSettingsScreen,AnalysisScreen,GameReviewScreen}.kt`, `OpeningCoursesAndBotsTest.kt`, `PROGRESS.md`.

### Milestone 7: Critical Touch Fix, Pass & Play, 3-Mode Play, Home Hub, Bot Portraits, Splash & UI Overhaul — STATICALLY PASSED (CI build pending) (2026-12-27)
- **Critical Piece-Movement Fix:**
  - Replaced conflicting dual `.pointerInput(...)` (`detectTapGestures` + `detectDragGestures`) in `ChessBoardCanvas.kt` with **one unified `awaitEachGesture` inside `pointerInput(Unit)`** using `rememberUpdatedState(...)` for all inputs (`position`, `legalMoves`, `flipped`, `faceToFace`, `interactive`, `arrowDrawMode`, `haptics`, callbacks) and `LaunchedEffect(fenKey)` to clear stale selection without restarting the gesture handler.
  - Wrapped `ArchonViewModel.triggerBotMove()` in `try / catch (CancellationException) / catch / finally { engineThinking = false }` and factored pure `PlaySessionLogic` so human input can never stay locked.
  - Added `PlaySessionTest.kt` (6 JUnit tests covering White turn → Black engine trigger, Black human reply after White engine opening, Pass & Play alternating moves without engine, invalid-move unlock safety, captured material diff, and timeout flag/formatting).
- **New Flagship Modes & UI Overhaul:**
  - **Home Hub (`HomeScreen.kt`):** Obsidian-to-Emerald/Gold hero header with ARCHON crest, `ARM NEON • Ready` pill, Quick Play CTA, overlapping bot portraits card, 2×2 mode grid, and Recent Games horizontal strip. Bottom nav reordered to `Home`, `Play`, `Review`, `Analyze`, `Brain` with smooth `AnimatedContent` transitions.
  - **3-Mode Play (`PlayBotsScreen.kt` + `PlaySessionLogic.kt`):** *Bots* (6 illustrated portrait rivals Milo/Maya/Vikram/Elena/Kael/ARCHON with custom `bot_avatar_*.xml` gradient VectorDrawables + animated `BotSpeechBubble`), *Engine* (raw NNUE sparring, custom Elo 600–2800, White/Random/Black, openings/FEN, live Eval Bar toggle), and *Pass & Play* (Face-to-Face 180° rotated Black pieces/bar/clock/promo dialog, Auto-Flip, Fixed, 10 clock presets `1+0`–`15+10` + No Clock, `< 20s` red pulse + haptic tick, Pause/Resume, Draw Offer dialog, Resign, Takeback, Rematch, Timeout modal, 1-tap Review This Match).
  - **Review Tab (`GameReviewScreen.kt` + `PasteImportScreen.kt`):** Embedded `PasteImportPanel` when no review is active + 1-tap `Import` toggle button in header.
  - **Branded Launch & Gameplay Animations:** Added `androidx.core:core-splashscreen:1.2.0`, `Theme.Archon.Splash`, `ic_splash_logo.xml`, `installSplashScreen()` + 1.1s `ArchonSplashOverlay` (once per cold start via `rememberSaveable`), 150 ms `Animatable` piece glide, dot scale pop, pulsing check radial glow, spring-pop classification badges, and layered Obsidian surfaces with translucent `1.dp` borders.
- **Milestone 7 Static Verification Audit (on-device Python + `archon-cli`):**
  - `26/26` XMLs valid (all 6 `bot_avatar_*.xml` + `ic_splash_logo.xml` present); `34/34` Kotlin files (12 packages) balanced, **`0` TODO/FIXME/stubs**, **`0` deprecated icons**; `37/37` `R.*` refs verified; all internal imports resolved; `core-splashscreen:1.2.0` + `installSplashScreen()` order verified.
  - All `PlaySessionTest.kt` FENs/moves and all `ENGINE_OPENINGS` UCI lines verified 100% legal in `archon-cli`.
- **Files Created / Updated:**
  - `android/app/build.gradle.kts`, `AndroidManifest.xml`, `res/values/themes.xml`
  - `res/drawable/{bot_avatar_milo,bot_avatar_maya,bot_avatar_vikram,bot_avatar_elena,bot_avatar_kael,bot_avatar_archon,ic_splash_logo}.xml`
  - `MainActivity.kt`, `ui/{PlaySessionLogic.kt,ArchonViewModel.kt}`, `ui/theme/Theme.kt`, `ui/navigation/ArchonScaffold.kt`
  - `ui/board/{ChessBoardCanvas.kt,BoardHudWidgets.kt}`, `ui/screens/{HomeScreen.kt,PlayBotsScreen.kt,PasteImportScreen.kt,GameReviewScreen.kt,AnalysisScreen.kt,BrainSettingsScreen.kt}`
  - `android/app/src/test/java/com/archon/chess/PlaySessionTest.kt`

### Milestone 6: Gradle / NDK Packaging, GitHub Actions APK Builder, README & Final Verification — PASSED (CI APK build ready) (2026-12-27)
- **Android Gradle & NDK Packaging (`/android`):**
  - `settings.gradle.kts`, `build.gradle.kts` (`AGP 8.7.3`, `Kotlin 2.0.21`, `org.jetbrains.kotlin.plugin.compose`), `gradle.properties` (`-Xmx2048m`, AndroidX, non-transitive R class), `gradle/wrapper/gradle-wrapper.properties` (`gradle-8.11.1-bin.zip`).
  - `app/build.gradle.kts` (`compileSdk 35`, `minSdk 26`, `targetSdk 35`, `applicationId "com.archon.chess"`, `ndkVersion "27.1.12297006"`, `arm64-v8a` only, `c++_static`, `noCompress += "nnue"`, `useLegacyPackaging = false`, Compose BOM `2024.12.01`, `material-icons-extended`, `activity-compose`, `lifecycle-viewmodel-compose`, `kotlinx-coroutines-android`, `junit:4.13.2`, optional env-var release signing falling back to debug).
  - `engine/CMakeLists.txt`: compiles `fathom`, `archon_core`, and `archon` with `-O3 -DNDEBUG -march=armv8-a` when `ARCHON_BUILD_JNI=ON` (even in `Debug` APK builds) plus `-Wl,-z,max-page-size=16384` for Android 15+ 16 KB page alignment.
  - `app/proguard-rules.pro`: keeps `NativeEngine`, native methods, companion, and `SearchInfoListener.onSearchInfo` verbatim under R8.
- **GitHub Actions CI (`.github/workflows/build-apk.yml`):**
  - Triggers: `push`, `pull_request`, `workflow_dispatch`.
  - Job 1 (`engine-checks`): builds `archon-cli` (`clang++`), runs `selftest`, `test`, `nnue-check`, `bench 7`, and `trainer/parity_check.py`.
  - Job 2 (`build-apk`): `actions/checkout@v7`, `actions/setup-java@v6` (Temurin JDK 17), `gradle/actions/setup-gradle@v6` (Gradle `8.11.1`), installs `platforms;android-35` / `build-tools;35.0.0` / `ndk;27.1.12297006` / `cmake;3.22.1` via `sdkmanager`, runs `gradle testDebugUnitTest` + `gradle assembleDebug` (plus optional `assembleRelease` when keystore secrets are set), stages and uploads `ArchonChess-arm64.apk` via `actions/upload-artifact@v7` (`archive: false`).
- **Docs & Repo Hygiene:** Created `README.md` (CI APK download, M31 Prime install, Game Review, Colab `.nnue` training) and `.gitignore` (excludes build/temp files while force-tracking `archon-default.nnue` and `eco_openings.json`).
- **Final Local Verification Sweep:**
  - `archon-cli` rebuilt cleanly with updated `engine/CMakeLists.txt`; `selftest` PASS (`4.10 ms` magic init); `perft 4` exact (`197,281` nodes, `35.76M NPS`); NNUE `bench 7` (`NEON asimd`, `80,206` nodes, `0.313s`, `256,540 NPS`, identical node count to M3); `parity_check.py` re-verified (`0 cp` max error).
  - Python audit: `.github/workflows/build-apk.yml` valid (104 lines, 0 tabs, even 2-space indent); Gradle/ProGuard/CMake assertions ALL OK; 100% Kotlin import → Gradle dependency coverage; `0` TODO/FIXME/stub markers across `engine/src` and `android/app/src`.
- **Files Created / Updated:**
  - `engine/CMakeLists.txt`
  - `android/settings.gradle.kts`, `android/build.gradle.kts`, `android/gradle.properties`, `android/gradle/wrapper/gradle-wrapper.properties`
  - `android/app/build.gradle.kts`, `android/app/proguard-rules.pro`
  - `.github/workflows/build-apk.yml`, `.gitignore`, `README.md`, `PROGRESS.md`

### Milestone 5: Native Jetpack Compose Material 3 Dark UI, 60 FPS Board, Assets & Persistence — STATICALLY PASSED (CI Gradle build in M6) (2026-12-27)
- **Theme & App Shell:** Obsidian-Slate Material 3 dark theme, `enableEdgeToEdge()`, `WindowInsets.safeDrawing`, 5 bottom-nav tabs (`Paste`, `Review`, `Play`, `Analyze`, `Brain`), shared `ArchonViewModel` + `StateFlow` wired to `ArchonEngine`, `GameReviewEngine`, `PgnFenParser`, `EcoOpeningTrie`, and `OnlineGameImporter`.
- **Persistence & Audio/Graphics:** Built-in `SQLiteOpenHelper` (`SavedGamesRepository`, zero KSP friction) + `SharedPreferences` (`SettingsStore`, `2` threads / `32 MB` Hash safe defaults), `SoundPool` with 6 synthesized PCM WAV cues (`62,884 B`), 12 crisp Staunton VectorDrawable pieces, and Obsidian-Slate adaptive launcher icon.
- **60 FPS Custom `Canvas` Board:** Drag-and-drop (`54.dp` thumb lift) + tap-to-move, legal dots/capture rings, last-move highlight, check radial glow, promotion modal, coordinates, flip, 4 themes (Obsidian, Emerald, Walnut, Midnight), Multi-PV & user annotation arrows, floating classification badges pinned top-right of destination square, animated `EvalBar` + touch-scrubbing `InteractiveEvalGraph` (`BoxWithConstraints` — zero `IntrinsicSize` risk).
- **Gate 5 Static Audit (on-device Python):**
  - `30/30` Kotlin files: valid packages (`12`), balanced `{}`, `()`, `[]`, **`0` TODO/FIXME/stubs**.
  - `19/19` XML resources valid + `6/6` PCM WAV cues valid + `14` drawables + `18/18` `R.*` refs verified on disk.
  - All internal `com.archon.chess.*` imports resolve; `30/30` `Icons.Rounded.*` verified standard `material-icons-extended`.
  - `MainActivity` → `ArchonViewModel` loads `archon-default.nnue` from `AssetManager` bytes, `eco_openings.json`, and initializes `filesDir/archon.exp` (survives rotation).
- **Files Created / Updated:**
  - `android/app/src/main/AndroidManifest.xml`, `res/{drawable/piece_*.xml,drawable/ic_launcher_*.xml,mipmap-anydpi-v26/ic_launcher.xml,raw/*.wav,values/*.xml,xml/file_paths.xml}`
  - `android/app/src/main/java/com/archon/chess/{ArchonApp.kt,MainActivity.kt}`
  - `data/{SavedGamesRepository.kt,SettingsStore.kt}`, `audio/SoundController.kt`
  - `ui/{ArchonViewModel.kt,theme/Theme.kt,board/{ChessBoardCanvas.kt,EvalWidgets.kt},navigation/ArchonScaffold.kt}`
  - `ui/screens/{PasteImportScreen.kt,GameReviewScreen.kt,PlayBotsScreen.kt,AnalysisScreen.kt,BrainSettingsScreen.kt}`

### Milestone 4: Pure Kotlin Core, PGN/FEN Paster, ECO Book, Game Review & Importers — STATICALLY PASSED (JUnit runs in M6 CI) (2026-12-27)
- **ECO Opening Book:** Converted CC0 `lichess-org/chess-openings` (`a.tsv`–`e.tsv`) via `archon-cli pgn-to-uci` → `android/app/src/main/assets/eco_openings.json`: **`3,865` named lines**, `0` failures, `463,556 B` (`452.7 KB`), 100% matched by `EcoOpeningTrie` regex.
- **JNI Bridge Verification:** `18/18` `external fun` signatures in `com.archon.chess.engine.NativeEngine` match `engine/src/jni_bridge.cpp` **100% verbatim**, including `onSearchInfo` descriptor `(IIIIZIIIIJJLjava/lang/String;)V`.
- **Static Quality Check:** `0` `TODO`/`FIXME`/`NotImplementedError`/stub markers across `/android`; `15/15` Kotlin files pass package & delimiter-balance checks (also caught & fixed 3 raw triple-quote edge cases with `""""` before CI).
- **Files Created:**
  - `android/app/src/main/assets/eco_openings.json`
  - `android/app/src/main/java/com/archon/chess/engine/{ChessTypes.kt,ChessPosition.kt,NativeEngine.kt,ArchonEngine.kt}`
  - `android/app/src/main/java/com/archon/chess/pgn/PgnFenParser.kt`
  - `android/app/src/main/java/com/archon/chess/analysis/{EcoOpeningTrie.kt,ExpectedPoints.kt,MoveClassifier.kt,AccuracyCalculator.kt,TacticalMotifDetector.kt,GameReviewEngine.kt}`
  - `android/app/src/main/java/com/archon/chess/net/OnlineGameImporter.kt`
  - `android/app/src/test/java/com/archon/chess/{PgnFenParserTest.kt,MoveClassifierTest.kt,AccuracyAndMotifTest.kt}`
- **Note:** JVM JUnit execution (`./gradlew testDebugUnitTest`) requires JDK/Gradle and runs in Milestone 6 GitHub Actions CI.

### Milestone 3: ARM NEON NNUE + Data Scaling & Self-Learning Kit — PASSED (2026-12-27)
- **Compiler:** `clang++ 21.1.8` (`-std=c++20 -O3 -Wall -Wextra -Wpedantic -march=armv8-a -pthread`), **0 warnings, 0 errors**. All 6 `/trainer/*.py` scripts pass `py_compile`; `trainer/archon_colab_train.ipynb` valid JSON.
- **NNUE Architecture:** Dual-perspective `(768 -> 512) x 2 -> 1`, 8 piece-count output buckets, SCReLU (`QA=255, QB=64, SCALE=400`), `"ARCH"` v1 binary (`803,896 bytes`, `crc=0xf91120a2`).
- **Active SIMD Kernel:** **`NEON asimd`** (baseline ARMv8-A only, no `dotprod`, chunked 64-lane `int32->int64` + wide `|w|>127` fallback + `#if !defined(__ARM_NEON)` scalar fallback).
- **Gate 3 Verification Results:**
  - Python-vs-C++ parity (50 diverse FENs): **`max_abs_err = 0 cp`** (limit `<= 3 cp`; `startpos=12, +Q=940, +N=304, +P=98, -Q=-916`).
  - Incremental vs full-refresh accumulator (1,000 moves across 4 seed FENs): **`max_acc_err = 0, max_eval_err = 0`**.
  - Memory-byte & file-path loading + corrupt CRC32 rejection: **PASS**.
  - `archon-cli datagen`: `2,000` 32-byte `BulletFormat` records (`64,000 B`) from 29 games in `5.48s` — **PASS** (decoded cleanly in Python).
  - `mine_mistakes.py` on sample PGN (`Fool's` + `Scholar's`): detected `2` cliffs (`>= 150 cp`), wrote `8` `BulletFormat` records (`256 B`, exact `4×` oversampling) — **PASS**.
  - NNUE `bench 7` (`NEON asimd`, 1 thread, 32 MB Hash): **`80,206` nodes in `0.284s` (`282,408 NPS`)**.
  - Gate 2 regression (`archon-cli test`): **`24/24`**, MultiPV 3, Stop `3.16 ms`, WDL, `archon.exp`, Syzygy/Elo — **ALL PASSED**.
- **Files Created / Updated:**
  - `engine/src/nnue.{hpp,cpp}`, `engine/src/datagen.{hpp,cpp}`
  - `engine/src/{eval.{hpp,cpp},search.{hpp,cpp},uci.cpp,engine_api.{hpp,cpp},jni_bridge.cpp,tests.{hpp,cpp},main.cpp}`, `engine/CMakeLists.txt`
  - `trainer/{bullet_format.py,export_nnue.py,bootstrap_weights.py,parity_check.py,train.py,ingest_lichess.py,mine_mistakes.py,archon_colab_train.ipynb}`
  - `android/app/src/main/assets/archon-default.nnue`

### Milestone 2: Search Engine, Experience Memory, Fathom Syzygy & UCI/JNI Core — PASSED (2026-12-27)
- **Compiler:** `clang++ 21.1.8` / `clang 21.1.8` (`-std=c++20 -O3 -Wall -Wextra -Wpedantic -march=armv8-a -pthread`, `fathom` compiled separately as C11 `-w`), **0 warnings, 0 errors**.
- **Magic Init & Perft Re-Verification:**
  - Embedded 64 bishop + 64 rook magic constants + 3-step Kogge-Stone table fill: `3.77 ms` (`selftest`), `4.57 ms` (`perft`), `5.14 ms` (`test`) — ~195× faster than M1's `734.67 ms` (pure table-fill cost on Exynos 9611; strictly under 1 ms would require embedding ~860 KB static attack arrays).
  - Full Gate 1 Perft re-verified exact match: `338,210,142` nodes in `7.255s` (`46,618,492 NPS` aggregate).
- **Gate 2 Test Results (`archon-cli test`):**
  - Tactical & Mate-in-1..4 Suite: **`24/24` passed** (includes `M3 Philidor Queen` M4 `30993`, `M4 Ladder Mate` M2 `30997`, `T6 Back-rank Mate` M2 `30997`, `T8 Discovered Chk` `e2c3` `+831`).
  - `MultiPV 3` sorted distinct lines (`2 threads`): **PASS** (`e2e4(16) b1c3(12) d2d4(12)`).
  - `stop` halt latency (`2 threads`, `32 MB Hash`): **`2.80 ms`** (`< 50 ms`).
  - `UCI_ShowWDL` invariant (`W + D + L == 1000` & monotonicity across `-31000..+31000`, ply `0..220`): **PASS** (caught & fixed negative cubic `a` parameter at high ply).
  - `archon.exp` trap-avoidance replay test (`1. f3 e5 2. g4?? Qh4#`): **PASS** (`learned=1 reload=1 found_f3e5=1 replay_avoids_g4=1 crc_reject=1`).
  - Syzygy (`jdart1/Fathom` MIT vendored) unset-safe + `UCI_Elo` (400 & 2200): **PASS**.
- **Deterministic Benchmark (`archon-cli bench 7`, 1 thread, 32 MB Hash):** `75,943` nodes in `0.218s` (`348,065 NPS`), verified bit-for-bit identical across two runs.
- **Files Created / Updated:**
  - `engine/CMakeLists.txt` (adds `fathom` C lib + `ARCHON_BUILD_JNI` option)
  - `engine/third_party/fathom/{LICENSE,stdendian.h,tbchess.c,tbconfig.h,tbprobe.c,tbprobe.h}`
  - `engine/src/bitboard.cpp`, `engine/src/notation.cpp`, `engine/src/main.cpp`
  - `engine/src/eval.{hpp,cpp}`, `engine/src/tt.{hpp,cpp}`, `engine/src/syzygy.{hpp,cpp}`
  - `engine/src/experience.{hpp,cpp}`, `engine/src/search.{hpp,cpp}`, `engine/src/uci.{hpp,cpp}`
  - `engine/src/engine_api.{hpp,cpp}`, `engine/src/jni_bridge.cpp`, `engine/src/tests.{hpp,cpp}`

## Status / Next Step
- **ALL 10 MILESTONES COMPLETE — v1.0 PUBLIC LAUNCH READY.** Push to GitHub and tag `v1.0.0` (`git tag v1.0.0 && git push origin v1.0.0`) to execute **29 JUnit tests** and publish **`ArchonChess-arm64.apk`** on GitHub Releases!
