package com.archon.chess.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.Immutable
import com.archon.chess.mistakes.TimeTroubleTag
import com.archon.chess.mistakes.UserMistakeRecord
import com.archon.chess.puzzles.PuzzleItem
import com.archon.chess.puzzles.PuzzleSource

data class SavedGameRecord(
    val id: Long = 0L,
    val title: String,
    val white: String,
    val black: String,
    val result: String,
    val opening: String,
    val pgn: String,
    val source: String,
    val whiteAccuracy: Double? = null,
    val blackAccuracy: Double? = null,
    val mistakeCount: Int = 0,
    val isArchonLoss: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class AutoLearnLogRecord(
    val id: Long = 0L,
    val timestampMs: Long,
    val gamesStudied: Int,
    val goodPatterns: Int,
    val trapsAvoided: Int,
    val expTotal: Long,
    val summary: String
)

/**
 * Lightweight zero-annotation-processor SQLite repository for Saved Games,
 * Game Review summaries, cached online puzzles, deduplicated game keys,
 * personal mistake analytics, and autonomous self-learning logs.
 */
class SavedGamesRepository(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS saved_games (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                white TEXT NOT NULL,
                black TEXT NOT NULL,
                result TEXT NOT NULL,
                opening TEXT NOT NULL,
                pgn TEXT NOT NULL,
                source TEXT NOT NULL,
                white_acc REAL,
                black_acc REAL,
                mistake_count INTEGER NOT NULL DEFAULT 0,
                is_archon_loss INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_saved_created ON saved_games(created_at DESC)")
        createV2Tables(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createV2Tables(db)
        }
    }

    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep existing tables intact rather than crashing with SQLiteException.
        onCreate(db)
    }

    private fun createV2Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cached_puzzles (
                id TEXT PRIMARY KEY,
                source TEXT NOT NULL,
                title TEXT NOT NULL,
                fen TEXT NOT NULL,
                solution_uci TEXT NOT NULL,
                rating INTEGER NOT NULL,
                themes TEXT NOT NULL,
                explanation TEXT NOT NULL,
                date_key TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS analyzed_games_seen (
                game_key TEXT PRIMARY KEY,
                source TEXT NOT NULL,
                studied_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS user_mistakes (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_key TEXT NOT NULL,
                platform TEXT NOT NULL,
                opponent TEXT NOT NULL,
                time_class TEXT NOT NULL,
                played_at_ms INTEGER NOT NULL,
                remaining_clock_sec INTEGER,
                time_trouble_tag TEXT NOT NULL,
                phase TEXT NOT NULL,
                eco TEXT NOT NULL,
                opening_name TEXT NOT NULL,
                motif TEXT NOT NULL,
                fen_before TEXT NOT NULL,
                played_uci TEXT NOT NULL,
                played_san TEXT NOT NULL,
                best_uci TEXT NOT NULL,
                best_san TEXT NOT NULL,
                cp_drop INTEGER NOT NULL,
                solved INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                UNIQUE(game_key, fen_before, played_uci)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_mistakes_played ON user_mistakes(played_at_ms DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS auto_learn_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp_ms INTEGER NOT NULL,
                games_studied INTEGER NOT NULL,
                good_patterns INTEGER NOT NULL,
                traps_avoided INTEGER NOT NULL,
                exp_total INTEGER NOT NULL,
                summary TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    // --- Saved Games ---
    fun insert(record: SavedGameRecord): Long {
        val values = ContentValues().apply {
            put("title", record.title)
            put("white", record.white)
            put("black", record.black)
            put("result", record.result)
            put("opening", record.opening)
            put("pgn", record.pgn)
            put("source", record.source)
            if (record.whiteAccuracy != null) put("white_acc", record.whiteAccuracy) else putNull("white_acc")
            if (record.blackAccuracy != null) put("black_acc", record.blackAccuracy) else putNull("black_acc")
            put("mistake_count", record.mistakeCount)
            put("is_archon_loss", if (record.isArchonLoss) 1 else 0)
            put("created_at", record.createdAtMs)
        }
        return writableDatabase.insert("saved_games", null, values)
    }

    fun updateReviewSummary(id: Long, opening: String, whiteAcc: Double, blackAcc: Double, mistakeCount: Int) {
        val values = ContentValues().apply {
            put("opening", opening)
            put("white_acc", whiteAcc)
            put("black_acc", blackAcc)
            put("mistake_count", mistakeCount)
        }
        writableDatabase.update("saved_games", values, "id = ?", arrayOf(id.toString()))
    }

    fun getAll(limit: Int = 100): List<SavedGameRecord> {
        val out = ArrayList<SavedGameRecord>()
        try {
            readableDatabase.rawQuery(
                "SELECT id, title, white, black, result, opening, pgn, source, white_acc, black_acc, mistake_count, is_archon_loss, created_at " +
                    "FROM saved_games ORDER BY created_at DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        SavedGameRecord(
                            id = c.getLong(0),
                            title = c.getString(1),
                            white = c.getString(2),
                            black = c.getString(3),
                            result = c.getString(4),
                            opening = c.getString(5),
                            pgn = c.getString(6),
                            source = c.getString(7),
                            whiteAccuracy = if (c.isNull(8)) null else c.getDouble(8),
                            blackAccuracy = if (c.isNull(9)) null else c.getDouble(9),
                            mistakeCount = c.getInt(10),
                            isArchonLoss = c.getInt(11) != 0,
                            createdAtMs = c.getLong(12)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun delete(id: Long) {
        writableDatabase.delete("saved_games", "id = ?", arrayOf(id.toString()))
    }

    fun buildMistakePgnBundle(): String {
        val games = getAll(limit = 200).filter { it.isArchonLoss || it.mistakeCount > 0 }
        return if (games.isEmpty()) {
            getAll(limit = 50).joinToString("\n\n") { it.pgn.trim() }
        } else {
            games.joinToString("\n\n") { it.pgn.trim() }
        }
    }

    // --- Deduplication Keys ---
    fun isGameSeen(gameKey: String): Boolean {
        return try {
            readableDatabase.rawQuery(
                "SELECT 1 FROM analyzed_games_seen WHERE game_key = ? LIMIT 1",
                arrayOf(gameKey)
            ).use { c -> c.moveToFirst() }
        } catch (_: Throwable) {
            false
        }
    }

    fun markGameSeen(gameKey: String, source: String) {
        val values = ContentValues().apply {
            put("game_key", gameKey)
            put("source", source)
            put("studied_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("analyzed_games_seen", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // --- Cached Online Puzzles ---
    fun cachePuzzle(item: PuzzleItem) {
        val values = ContentValues().apply {
            put("id", item.id)
            put("source", item.source.name)
            put("title", item.title)
            put("fen", item.fen)
            put("solution_uci", item.solutionUci.joinToString(" "))
            put("rating", item.rating)
            put("themes", item.themes.joinToString("|"))
            put("explanation", item.explanation)
            put("date_key", item.dateKey)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("cached_puzzles", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLatestCachedPuzzle(source: PuzzleSource): PuzzleItem? {
        return try {
            readableDatabase.rawQuery(
                "SELECT id, source, title, fen, solution_uci, rating, themes, explanation, date_key " +
                    "FROM cached_puzzles WHERE source = ? ORDER BY created_at DESC LIMIT 1",
                arrayOf(source.name)
            ).use { c ->
                if (!c.moveToFirst()) return null
                PuzzleItem(
                    id = c.getString(0),
                    source = PuzzleSource.entries.firstOrNull { it.name == c.getString(1) } ?: PuzzleSource.OFFLINE,
                    title = c.getString(2),
                    fen = c.getString(3),
                    solutionUci = c.getString(4).split(' ').filter { it.isNotBlank() },
                    rating = c.getInt(5),
                    themes = c.getString(6).split('|').filter { it.isNotBlank() },
                    explanation = c.getString(7),
                    dateKey = c.getString(8)
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    // --- User Mistakes ---
    fun insertMistake(m: UserMistakeRecord): Long {
        val values = ContentValues().apply {
            put("game_key", m.gameKey)
            put("platform", m.platform)
            put("opponent", m.opponent)
            put("time_class", m.timeClass)
            put("played_at_ms", m.playedAtMs)
            if (m.remainingClockSec != null) put("remaining_clock_sec", m.remainingClockSec) else putNull("remaining_clock_sec")
            put("time_trouble_tag", m.timeTroubleTag.name)
            put("phase", m.phase)
            put("eco", m.eco)
            put("opening_name", m.openingName)
            put("motif", m.motif)
            put("fen_before", m.fenBefore)
            put("played_uci", m.playedUci)
            put("played_san", m.playedSan)
            put("best_uci", m.bestUci)
            put("best_san", m.bestSan)
            put("cp_drop", m.cpDrop)
            put("solved", if (m.solved) 1 else 0)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertWithOnConflict("user_mistakes", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun getAllMistakes(limit: Int = 200): List<UserMistakeRecord> {
        val out = ArrayList<UserMistakeRecord>()
        try {
            readableDatabase.rawQuery(
                "SELECT id, game_key, platform, opponent, time_class, played_at_ms, remaining_clock_sec, " +
                    "time_trouble_tag, phase, eco, opening_name, motif, fen_before, played_uci, played_san, " +
                    "best_uci, best_san, cp_drop, solved FROM user_mistakes ORDER BY played_at_ms DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val tag = TimeTroubleTag.entries.firstOrNull { it.name == c.getString(7) } ?: TimeTroubleTag.NORMAL
                    out.add(
                        UserMistakeRecord(
                            id = c.getLong(0),
                            gameKey = c.getString(1),
                            platform = c.getString(2),
                            opponent = c.getString(3),
                            timeClass = c.getString(4),
                            playedAtMs = c.getLong(5),
                            remainingClockSec = if (c.isNull(6)) null else c.getInt(6),
                            timeTroubleTag = tag,
                            phase = c.getString(8),
                            eco = c.getString(9),
                            openingName = c.getString(10),
                            motif = c.getString(11),
                            fenBefore = c.getString(12),
                            playedUci = c.getString(13),
                            playedSan = c.getString(14),
                            bestUci = c.getString(15),
                            bestSan = c.getString(16),
                            cpDrop = c.getInt(17),
                            solved = c.getInt(18) != 0
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun markMistakeSolved(id: Long) {
        val values = ContentValues().apply { put("solved", 1) }
        writableDatabase.update("user_mistakes", values, "id = ?", arrayOf(id.toString()))
    }

    fun buildMistakeDrillPuzzles(limit: Int = 50): List<PuzzleItem> =
        getAllMistakes(limit).map { m ->
            PuzzleItem(
                id = "mistake_${m.id}",
                title = "vs ${m.opponent} (${m.playedSan} → ${m.bestSan})",
                fen = m.fenBefore,
                solutionUci = listOf(m.bestUci),
                rating = (1000 + m.cpDrop).coerceIn(800, 2200),
                themes = listOfNotNull("Mistake", m.phase, m.motif.takeIf { it.isNotBlank() }),
                explanation = "You played ${m.playedSan} (−${m.cpDrop} cp). Best move was ${m.bestSan}${m.motif.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}.",
                source = PuzzleSource.MISTAKE_DRILL
            )
        }

    // --- Auto-Learner Logs ---
    fun insertAutoLearnLog(log: AutoLearnLogRecord): Long {
        val values = ContentValues().apply {
            put("timestamp_ms", log.timestampMs)
            put("games_studied", log.gamesStudied)
            put("good_patterns", log.goodPatterns)
            put("traps_avoided", log.trapsAvoided)
            put("exp_total", log.expTotal)
            put("summary", log.summary)
        }
        return writableDatabase.insert("auto_learn_logs", null, values)
    }

    fun getAutoLearnLogs(limit: Int = 20): List<AutoLearnLogRecord> {
        val out = ArrayList<AutoLearnLogRecord>()
        try {
            readableDatabase.rawQuery(
                "SELECT id, timestamp_ms, games_studied, good_patterns, traps_avoided, exp_total, summary " +
                    "FROM auto_learn_logs ORDER BY timestamp_ms DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    out.add(
                        AutoLearnLogRecord(
                            id = c.getLong(0),
                            timestampMs = c.getLong(1),
                            gamesStudied = c.getInt(2),
                            goodPatterns = c.getInt(3),
                            trapsAvoided = c.getInt(4),
                            expTotal = c.getLong(5),
                            summary = c.getString(6)
                        )
                    )
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    companion object {
        private const val DB_NAME = "archon_games.db"
        private const val DB_VERSION = 2
    }
}
