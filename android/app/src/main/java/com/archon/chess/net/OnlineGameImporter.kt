package com.archon.chess.net

import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class GamePlatform(val label: String) {
    CHESS_COM("Chess.com"),
    LICHESS("Lichess")
}

sealed class ImportResult {
    data class Success(val games: List<ParsedGame>, val sourceLabel: String) : ImportResult()
    data class Error(val message: String) : ImportResult()
}

/**
 * Clean public API importers for Chess.com and Lichess usernames.
 * Zero extra dependencies (uses standard `HttpURLConnection`) with timeouts and offline errors.
 */
object OnlineGameImporter {
    private const val USER_AGENT = "ArchonChess-Android/1.0 (https://github.com/archon-chess)"
    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 12000

    private val ARCHIVE_URL_REGEX = Regex("\"(https://api\\.chess\\.com/pub/player/[^\"]+/games/\\d{4}/\\d{2})\"")
    private val PGN_FIELD_REGEX = Regex("\"pgn\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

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
            ImportResult.Error("Network unavailable or request timed out (${e.message ?: "offline"}). You can still paste PGNs offline.")
        } catch (e: Exception) {
            ImportResult.Error("Import failed: ${e.message ?: "unexpected error"}")
        }
    }

    private fun fetchChessCom(username: String, maxGames: Int): ImportResult {
        val encoded = URLEncoder.encode(username.lowercase(), "UTF-8")
        val archivesJson = httpGet("https://api.chess.com/pub/player/$encoded/games/archives", "application/json")
            ?: return ImportResult.Error("Chess.com user '$username' not found.")

        val archiveUrls = ARCHIVE_URL_REGEX.findAll(archivesJson).map { it.groupValues[1] }.toList()
        if (archiveUrls.isEmpty()) {
            return ImportResult.Error("No public Chess.com games found for '$username'.")
        }

        val collected = ArrayList<ParsedGame>(maxGames)
        // Walk newest monthly archives backwards until maxGames reached.
        for (url in archiveUrls.asReversed()) {
            if (collected.size >= maxGames) break
            val monthJson = httpGet(url, "application/json") ?: continue
            val pgns = PGN_FIELD_REGEX.findAll(monthJson)
                .map { unescapeJsonString(it.groupValues[1]) }
                .toList()
                .asReversed()
            for (pgn in pgns) {
                if (collected.size >= maxGames) break
                val outcome = PgnFenParser.detectAndParse(pgn)
                collected.addAll(outcome.games)
            }
        }

        return if (collected.isEmpty()) {
            ImportResult.Error("No parseable games found for '$username' on Chess.com.")
        } else {
            ImportResult.Success(collected.take(maxGames), "Chess.com: $username")
        }
    }

    private fun fetchLichess(username: String, maxGames: Int): ImportResult {
        val encoded = URLEncoder.encode(username, "UTF-8")
        val url = "https://lichess.org/api/games/user/$encoded?max=$maxGames&clocks=true&evals=true&opening=true&pgnInJson=false"
        val pgnBundle = httpGet(url, "application/x-chess-pgn")
            ?: return ImportResult.Error("Lichess user '$username' not found or rate-limited.")
        if (pgnBundle.isBlank()) {
            return ImportResult.Error("No public Lichess games found for '$username'.")
        }
        val outcome = PgnFenParser.detectAndParse(pgnBundle)
        return if (outcome.games.isEmpty()) {
            ImportResult.Error("No parseable games returned by Lichess for '$username'.")
        } else {
            ImportResult.Success(outcome.games.take(maxGames), "Lichess: $username")
        }
    }

    private fun httpGet(urlString: String, accept: String): String? {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", accept)
        }
        return try {
            when (conn.responseCode) {
                HttpURLConnection.HTTP_OK -> conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                HttpURLConnection.HTTP_NOT_FOUND, 429 -> null
                else -> throw IOException("HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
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
