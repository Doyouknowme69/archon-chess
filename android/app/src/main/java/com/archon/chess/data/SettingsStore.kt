package com.archon.chess.data

import android.content.Context
import android.content.SharedPreferences
import com.archon.chess.ui.theme.BoardTheme

data class UserSettings(
    val threads: Int = 2,          // Safe 6GB RAM Android default
    val hashMb: Int = 32,          // Safe 6GB RAM Android default
    val boardTheme: BoardTheme = BoardTheme.OBSIDIAN,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val showCoordinates: Boolean = true,
    val useNnue: Boolean = true,
    val useExp: Boolean = true,
    val customNnuePath: String = "",
    val syzygyPath: String = "",
    val botElo: Int = 1300,
    val liveCoachEnabled: Boolean = true,
    val syncPlatform: String = "LICHESS",
    val syncUsername: String = "",
    val syncGameCount: Int = 10,
    val masteredLineIds: Set<String> = emptySet(),
    // Milestone 9 additions
    val puzzleElo: Int = 1000,
    val puzzleRushBlitzBest: Int = 0,
    val puzzleRushSurvivalBest: Int = 0,
    val solvedPuzzleIds: Set<String> = emptySet(),
    val lichessToken: String = "",
    val cloudEvalEnabled: Boolean = false,
    val autoLearnWifiEnabled: Boolean = false,
    val autoLearnBatchSize: Int = 10,
    val lastAutoLearnSummary: String = "",
    val lastAutoLearnAtMs: Long = 0L,
    val selectedCoachId: String = "levy"
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("archon_prefs", Context.MODE_PRIVATE)

    fun load(): UserSettings {
        val themeName = prefs.getString("board_theme", BoardTheme.OBSIDIAN.name) ?: BoardTheme.OBSIDIAN.name
        val theme = BoardTheme.entries.firstOrNull { it.name == themeName } ?: BoardTheme.OBSIDIAN
        val mastered = prefs.getStringSet("mastered_lines", emptySet())?.toSet() ?: emptySet()
        val solved = prefs.getStringSet("solved_puzzles", emptySet())?.toSet() ?: emptySet()
        return UserSettings(
            threads = prefs.getInt("threads", 2).coerceIn(1, 4),
            hashMb = prefs.getInt("hash_mb", 32).coerceIn(16, 256),
            boardTheme = theme,
            soundEnabled = prefs.getBoolean("sound", true),
            hapticsEnabled = prefs.getBoolean("haptics", true),
            showCoordinates = prefs.getBoolean("coords", true),
            useNnue = prefs.getBoolean("use_nnue", true),
            useExp = prefs.getBoolean("use_exp", true),
            customNnuePath = prefs.getString("custom_nnue", "") ?: "",
            syzygyPath = prefs.getString("syzygy_path", "") ?: "",
            botElo = prefs.getInt("bot_elo", 1300).coerceIn(500, 2850),
            liveCoachEnabled = prefs.getBoolean("live_coach", true),
            syncPlatform = prefs.getString("sync_platform", "LICHESS") ?: "LICHESS",
            syncUsername = prefs.getString("sync_username", "") ?: "",
            syncGameCount = prefs.getInt("sync_game_count", 10).coerceIn(5, 20),
            masteredLineIds = mastered,
            puzzleElo = prefs.getInt("puzzle_elo", 1000).coerceIn(400, 2800),
            puzzleRushBlitzBest = prefs.getInt("rush_blitz_best", 0).coerceAtLeast(0),
            puzzleRushSurvivalBest = prefs.getInt("rush_survival_best", 0).coerceAtLeast(0),
            solvedPuzzleIds = solved,
            lichessToken = prefs.getString("lichess_token", "") ?: "",
            cloudEvalEnabled = prefs.getBoolean("cloud_eval_enabled", false),
            autoLearnWifiEnabled = prefs.getBoolean("auto_learn_wifi", false),
            autoLearnBatchSize = prefs.getInt("auto_learn_batch", 10).coerceIn(5, 20),
            lastAutoLearnSummary = prefs.getString("last_auto_learn_summary", "") ?: "",
            lastAutoLearnAtMs = prefs.getLong("last_auto_learn_at", 0L),
            selectedCoachId = prefs.getString("selected_coach_id", "levy") ?: "levy"
        )
    }

    fun save(s: UserSettings) {
        prefs.edit()
            .putInt("threads", s.threads.coerceIn(1, 4))
            .putInt("hash_mb", s.hashMb.coerceIn(16, 256))
            .putString("board_theme", s.boardTheme.name)
            .putBoolean("sound", s.soundEnabled)
            .putBoolean("haptics", s.hapticsEnabled)
            .putBoolean("coords", s.showCoordinates)
            .putBoolean("use_nnue", s.useNnue)
            .putBoolean("use_exp", s.useExp)
            .putString("custom_nnue", s.customNnuePath)
            .putString("syzygy_path", s.syzygyPath)
            .putInt("bot_elo", s.botElo.coerceIn(500, 2850))
            .putBoolean("live_coach", s.liveCoachEnabled)
            .putString("sync_platform", s.syncPlatform)
            .putString("sync_username", s.syncUsername)
            .putInt("sync_game_count", s.syncGameCount.coerceIn(5, 20))
            .putStringSet("mastered_lines", s.masteredLineIds)
            .putInt("puzzle_elo", s.puzzleElo.coerceIn(400, 2800))
            .putInt("rush_blitz_best", s.puzzleRushBlitzBest.coerceAtLeast(0))
            .putInt("rush_survival_best", s.puzzleRushSurvivalBest.coerceAtLeast(0))
            .putStringSet("solved_puzzles", s.solvedPuzzleIds)
            .putString("lichess_token", s.lichessToken)
            .putBoolean("cloud_eval_enabled", s.cloudEvalEnabled)
            .putBoolean("auto_learn_wifi", s.autoLearnWifiEnabled)
            .putInt("auto_learn_batch", s.autoLearnBatchSize.coerceIn(5, 20))
            .putString("last_auto_learn_summary", s.lastAutoLearnSummary)
            .putLong("last_auto_learn_at", s.lastAutoLearnAtMs)
            .putString("selected_coach_id", s.selectedCoachId)
            .apply()
    }
}
