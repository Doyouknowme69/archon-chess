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
    val masteredLineIds: Set<String> = emptySet()
)

class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("archon_prefs", Context.MODE_PRIVATE)

    fun load(): UserSettings {
        val themeName = prefs.getString("board_theme", BoardTheme.OBSIDIAN.name) ?: BoardTheme.OBSIDIAN.name
        val theme = BoardTheme.entries.firstOrNull { it.name == themeName } ?: BoardTheme.OBSIDIAN
        val mastered = prefs.getStringSet("mastered_lines", emptySet())?.toSet() ?: emptySet()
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
            masteredLineIds = mastered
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
            .apply()
    }
}
