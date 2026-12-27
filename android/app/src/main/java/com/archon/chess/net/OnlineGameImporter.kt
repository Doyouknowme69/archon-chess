package com.archon.chess.net

import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class GamePlatform(val label: String) {
    CHESS_COM("Chess.com"),
    LICHESS("Lichess")
}

data class ImportedGameMeta(
    val gameKey: String,
    val platform: GamePlatform,
    val playedAtMs: Long,
    val game: ParsedGame
)

sealed class ImportResult {
    data class Success(
        val games: List<ParsedGame>,
        val sourceLabel: String,
        val metas: List<ImportedGameMeta> = emptyList()
    ) : ImportResult()
    data class Error(val message: String) : ImportResult()
}

/**
 * Public API importers for Chess.com and Lichess usernames with descriptive User-Agent,
 * HTTP 429 Retry-After backoff, UTC played-at timestamps, and unique game deduplication keys.
 */
object OnlineGameImporter {
    private const val USER_AGENT = OnlineChessHub.USER_AGENT
    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 12000

    private val ARCHIVE_URL_REGEX = Regex("\"(https://api\\.chess\\.com/pub/player/[^\"]+/games/\\d{4}/\\d{2})\"")
    private val GAME_OBJECT_REGEX = Regex("\\{([^\\{\\}]*\"pgn\"\\s*:\\s*\"(?:[^\"\\\\]|\\\\.)*\"[^\\{\\}]*)\\}")
    private val PGN_FIELD_REGEX = Regex("\"pgn\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
    private val END_TIME_REGEX = Regex("\"end_time\"\\s*:\\s*(\\d+)")
    private val UUID_REGEX = Regex("\"uuid\"\\s*:\\s*\"([^\"]+)\"")

    suspend fun fetchRecentGames(
        platform: GamePlatform,
        usernameRaw: String,
        maxGames: Int = 20
    ): ImportResult = withContext(Dispatchers.IO) {
        val username = usernameRaw.trim().removePrefix("@")
        if (username.isEmpty() || !username.matches(Regex("[A-Za-z0-9_-]{2,40}"))) {
            return@withContext ImportResult.Error("Enter a valid username (letters, numbers, _, -).")
        }
        try {
            when (platform) {
                GamePlatform.CHESS_COM -> fetchChessCom(username, maxGames.coerceIn(1, 50))
                GamePlatform.LICHESS -> fetchLichess(username, maxGames.coerceIn(1, 50))
            }
        } catch (e: IOException) {
            ImportResult.Error("Network unavailable or timed out (${e.message ?: "offline"}). You can still paste PGNs offline.")
        } catch (e: Exception) {
            ImportResult.Error("Import failed: ${e.message ?: "unexpected error"}")
        }
    }

    private suspend fun fetchChessCom(username: String, maxGames: Int): ImportResult {
        val encoded = URLEncoder.encode(username.lowercase(), "UTF-8")
        val archivesJson = httpGetWithBackoff("https://api.chess.com/pub/player/$encoded/games/archives", "application/json")
            ?: return ImportResult.Error("Chess.com user '$username' not found.")

        val archiveUrls = ARCHIVE_URL_REGEX.findAll(archivesJson).map { it.groupValues[1] }.toList()
        if (archiveUrls.isEmpty()) {
            return ImportResult.Error("No public Chess.com games found for '$username'.")
        }

        val collectedMetas = ArrayList<ImportedGameMeta>(maxGames)
        for (url in archiveUrls.asReversed()) {
            if (collectedMetas.size >= maxGames) break
            val monthJson = httpGetWithBackoff(url, "application/json") ?: continue

            val objectMatches = GAME_OBJECT_REGEX.findAll(monthJson).toList().asReversed()
            if (objectMatches.isNotEmpty()) {
                for (m in objectMatches) {
                    if (collectedMetas.size >= maxGames) break
                    val obj = m.groupValues[1]
                    val pgnRaw = PGN_FIELD_REGEX.find(obj)?.groupValues?.get(1) ?: continue
                    val pgn = unescapeJsonString(pgnRaw)
                    val endSec = END_TIME_REGEX.find(obj)?.groupValues?.get(1)?.toLongOrNull()
                    val uuid = UUID_REGEX.find(obj)?.groupValues?.get(1)
                    val parsed = PgnFenParser.detectAndParse(pgn).games.firstOrNull() ?: continue
                    val playedMs = if (endSec != null) endSec * 1000L else parseUtcHeaderEpochMs(parsed.headers)
                    val key = uuid?.let { "cc_$it" } ?: OnlineChessHub.buildGameKey(parsed, "cc")
                    collectedMetas.add(ImportedGameMeta(key, GamePlatform.CHESS_COM, playedMs, parsed))
                }
            } else {
                // Fallback if JSON object nesting differs.
                val pgns = PGN_FIELD_REGEX.findAll(monthJson).map { unescapeJsonString(it.groupValues[1]) }.toList().asReversed()
                for (pgn in pgns) {
                    if (collectedMetas.size >= maxGames) break
                    val parsed = PgnFenParser.detectAndParse(pgn).games.firstOrNull() ?: continue
                    val playedMs = parseUtcHeaderEpochMs(parsed.headers)
                    val key = OnlineChessHub.buildGameKey(parsed, "cc")
                    collectedMetas.add(ImportedGameMeta(key, GamePlatform.CHESS_COM, playedMs, parsed))
                }
            }
        }

        return if (collectedMetas.isEmpty()) {
            ImportResult.Error("No parseable games found for '$username' on Chess.com.")
        } else {
            val trimmed = collectedMetas.take(maxGames)
            ImportResult.Success(trimmed.map { it.game }, "Chess.com: $username", trimmed)
        }
    }

    private suspend fun fetchLichess(username: String, maxGames: Int): ImportResult {
        val encoded = URLEncoder.encode(username, "UTF-8")
        val url = "https://lichess.org/api/games/user/$encoded?max=$maxGames&clocks=true&evals=true&opening=true&pgnInJson=false"
        val pgnBundle = httpGetWithBackoff(url, "application/x-chess-pgn")
            ?: return ImportResult.Error("Lichess user '$username' not found or rate-limited.")
        if (pgnBundle.isBlank()) {
            return ImportResult.Error("No public Lichess games found for '$username'.")
        }
        val games = PgnFenParser.detectAndParse(pgnBundle).games.take(maxGames)
        if (games.isEmpty()) {
            return ImportResult.Error("No parseable games returned by Lichess for '$username'.")
        }
        val metas = games.map { g ->
            ImportedGameMeta(
                gameKey = OnlineChessHub.buildGameKey(g, "li"),
                platform = GamePlatform.LICHESS,
                playedAtMs = parseUtcHeaderEpochMs(g.headers),
                game = g
            )
        }
        return ImportResult.Success(games, "Lichess: $username", metas)
    }

    internal fun parseUtcHeaderEpochMs(headers: Map<String, String>): Long {
        val dateStr = (headers["UTCDate"] ?: headers["Date"] ?: "").replace('.', '-')
        val timeStr = headers["UTCTime"] ?: headers["EndTime"] ?: headers["StartTime"] ?: "00:00:00"
        return try {
            val d = LocalDate.parse(dateStr.trim())
            val t = LocalTime.parse(timeStr.trim().substringBefore(' '))
            d.atTime(t).toInstant(ZoneOffset.UTC).toEpochMilli()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    private suspend fun httpGetWithBackoff(urlString: String, accept: String): String? {
        var attempt = 0
        while (attempt <= 2) {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_OK -> return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    429 -> {
                        if (attempt >= 2) return null
                        val retrySec = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1L, 10L) ?: (2L * (attempt + 1))
                        conn.disconnect()
                        delay(retrySec * 1000L)
                        attempt++
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> return null
                    else -> throw IOException("HTTP ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun unescapeJsonString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 4
                            }
                        }
                    }
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }
}
