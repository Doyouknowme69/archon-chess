# ARCHON CHESS (ANDROID) — WORKSPACE RULES

1. **Android-Only Native Stack:** Kotlin + Jetpack Compose (Material 3) + C++20 (`libarchon.so` via Android NDK/JNI with ARM NEON). No React, no Tauri, no WebView board.
2. **Zero Stubs:** Never write `// TODO` placeholders, fake evaluations, or hardcoded move classifications. Every feature must compile and run end-to-end.
3. **Checkpoint After Every Gate (`PROGRESS.md`):** After each milestone passes its verification gate, update `PROGRESS.md` with completed milestone, test metrics (Perft NPS, tactical score, parity error), and next step. When resuming a chat, read `PROGRESS.md` first.
4. **M31 Prime / Mid-Range Android Friendly:** Target `minSdk = 26`, `targetSdk = 35`, `arm64-v8a` primary ABI. Default engine settings to `2 threads` and `32–64 MB Hash` (user-configurable) to prevent thermal throttling or OOM kills on 6GB RAM devices.
5. **Phone-Readable Output:** End every milestone with a concise 5-line **Gate Card** (Status, Key Numbers, Files Changed, Next Step). Never dump raw multi-thousand-line compiler logs unless fixing an error.
