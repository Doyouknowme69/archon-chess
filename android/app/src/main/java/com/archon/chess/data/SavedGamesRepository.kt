package com.archon.chess.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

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

/**
 * Lightweight zero-annotation-processor SQLite repository for Saved Games,
 * Game Review summaries, and exported mistake PGNs.
 */
class SavedGamesRepository(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE saved_games (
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
        db.execSQL("CREATE INDEX idx_saved_created ON saved_games(created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS saved_games")
        onCreate(db)
    }

    fun insert(record: SavedGameRecord): Long {
        val values = ContentValues().apply {
            put("title", record.title)
            put("white", record.white)
            put("black", record.black)
            put("result", record.result)
            put("opening", record.opening)
            put("pgn", record.pgn)
            put("source", record.source)
            if (record.whiteAccuracy != null) put("white_acc", record.whiteAccuracy)
            else putNull("white_acc")
            if (record.blackAccuracy != null) put("black_acc", record.blackAccuracy)
            else putNull("black_acc")
            put("mistake_count", record.mistakeCount)
            put("is_archon_loss", if (record.isArchonLoss) 1 else 0)
            put("created_at", record.createdAtMs)
        }
        return writableDatabase.insert("saved_games", null, values)
    }

    fun updateReviewSummary(
        id: Long,
        opening: String,
        whiteAcc: Double,
        blackAcc: Double,
        mistakeCount: Int
    ) {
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

    companion object {
        private const val DB_NAME = "archon_games.db"
        private const val DB_VERSION = 1
    }
}
