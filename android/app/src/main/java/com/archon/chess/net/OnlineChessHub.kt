package com.archon.chess.net

import androidx.compose.runtime.Immutable
import com.archon.chess.engine.ChessPosition
import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import com.archon.chess.puzzles.PuzzleItem
import com.archon.chess.puzzles.PuzzleSource
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Immutable
data class TablebaseMove(
    val uci: String,
    val san: String,
    val category: String,
    val dtz: Int?
)

@Immutable
data class TablebaseResult(
    val category: String,
    val dtz: Int?,
    val dtm: Int?,
    val topMoves: List<TablebaseMove>
)

@Immutable
data class CloudEvalLine(
    val cp: Int?,
    val mate: Int?,
    val movesUci: List<String>
)

@Immutable
data class CloudEvalResult(
    val depth: Int,
    val knodes: Long,
    val lines: List<CloudEvalLine>
)

@Immutable
data class ExplorerOnlineMove(
    val uci: String,
    val san: String,
    val whiteWins: Long,
    val draws: Long,
    val blackWins: Long
) {
    val total: Long get() = (whiteWins + draws + blackWins).coerceAtLeast(1L)
}

@Immutable
data class FetchedAutoGame(
    val gameKey: String,
    val source: String,
    val game: ParsedGame
)

/**
 * Pure Kotlin HTTP hub (zero external JSON libraries so JVM unit tests run without mocks).
 * Uses descriptive User-Agent header on every request and handles HTTP 429 Retry-After backoff.
 */
object OnlineChessHub {
    const val USER_AGENT = "ArchonChess/1.0 (contact: archonchess-app@users.noreply.github.com)"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    suspend fun fetchLichessDailyPuzzle(): PuzzleItem? = withContext(Dispatchers.IO) {
        val json = httpGetWithBackoff("https://lichess.org/api/puzzle/daily", "application/json") ?: return@withContext null
        parseLichessDailyPuzzleJson(json)
    }

    suspend fun fetchChessComDailyPuzzle(): PuzzleItem? = withContext(Dispatchers.IO) {
        val json = httpGetWithBackoff("https://api.chess.com/pub/puzzle", "application/json") ?: return@withContext null
        parseChessComPuzzleJson(json, PuzzleSource.CHESS_COM_DAILY)
    }

    suspend fun fetchChessComRandomPuzzle(): PuzzleItem? = withContext(Dispatchers.IO) {
        val json = httpGetWithBackoff("https://api.chess.com/pub/puzzle/random", "application/json") ?: return@withContext null
        parseChessComPuzzleJson(json, PuzzleSource.CHESS_COM_RANDOM)
    }

    suspend fun fetchLichessTablebase(fen: String): TablebaseResult? = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(fen.trim(), "UTF-8")
        val json = httpGetWithBackoff("https://tablebase.lichess.org/standard?fen=$encoded", "application/json")
            ?: return@withContext null
        val category = extractJsonString(json, "category") ?: return@withContext null
        val dtz = extractJsonInt(json, "dtz")
        val dtm = extractJsonInt(json, "dtm")
        val moves = ArrayList<TablebaseMove>()
        val movesMatch = Regex("\"moves\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1).orEmpty()
        for (obj in Regex("\\{([^\\}]*)\\}").findAll(movesMatch).take(5)) {
            val body = obj.groupValues[1]
            val uci = extractJsonString(body, "uci") ?: continue
            val san = extractJsonString(body, "san") ?: uci
            val cat = extractJsonString(body, "category") ?: category
            val mDtz = extractJsonInt(body, "dtz")
            moves.add(TablebaseMove(uci, san, cat, mDtz))
        }
        TablebaseResult(category, dtz, dtm, moves)
    }

    suspend fun fetchLichessCloudEval(fen: String, multiPv: Int = 3): CloudEvalResult? = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(fen.trim(), "UTF-8")
        val url = "https://lichess.org/api/cloud-eval?fen=$encoded&multiPv=${multiPv.coerceIn(1, 3)}"
        val json = httpGetWithBackoff(url, "application/json", maxRetries = 1) ?: return@withContext null
        val depth = extractJsonInt(json, "depth") ?: 0
        val knodes = extractJsonLong(json, "knodes") ?: 0L
        val pvsBlock = Regex("\"pvs\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1).orEmpty()
        val lines = ArrayList<CloudEvalLine>()
        for (obj in Regex("\\{([^\\}]*)\\}").findAll(pvsBlock)) {
            val body = obj.groupValues[1]
            val moves = extractJsonString(body, "moves")?.split(' ')?.filter { it.isNotBlank() }.orEmpty()
            val cp = extractJsonInt(body, "cp")
            val mate = extractJsonInt(body, "mate")
            if (moves.isNotEmpty()) lines.add(CloudEvalLine(cp, mate, moves))
        }
        if (lines.isEmpty()) null else CloudEvalResult(depth, knodes, lines)
    }

    suspend fun fetchLichessExplorer(
        fen: String,
        masters: Boolean = true,
        token: String = ""
    ): List<ExplorerOnlineMove>? = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        val encoded = URLEncoder.encode(fen.trim(), "UTF-8")
        val base = if (masters) "https://explorer.lichess.org/masters" else "https://explorer.lichess.org/lichess"
        val headers = if (cleanToken.isNotBlank()) mapOf("Authorization" to "Bearer $cleanToken") else emptyMap()
        val json = httpGetWithBackoff("$base?fen=$encoded&moves=8", "application/json", extraHeaders = headers, maxRetries = 1)
            ?: return@withContext null
        val block = Regex("\"moves\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1).orEmpty()
        val out = ArrayList<ExplorerOnlineMove>()
        for (obj in Regex("\\{([^\\}]*)\\}").findAll(block)) {
            val body = obj.groupValues[1]
            val uci = extractJsonString(body, "uci") ?: continue
            val san = extractJsonString(body, "san") ?: uci
            val w = extractJsonLong(body, "white") ?: 0L
            val d = extractJsonLong(body, "draws") ?: 0L
            val b = extractJsonLong(body, "black") ?: 0L
            out.add(ExplorerOnlineMove(uci, san, w, d, b))
        }
        out
    }

    /**
     * Fetches fresh public GM & top-player games from BOTH Chess.com leaderboards
     * and Lichess top rapid/blitz players (no login required).
     */
    suspend fun fetchTopGmGamesForAutoLearn(maxGames: Int): List<FetchedAutoGame> = withContext(Dispatchers.IO) {
        val target = maxGames.coerceIn(2, 20)
        val out = ArrayList<FetchedAutoGame>(target)

        // 1. Lichess top rapid & blitz players (reuses server evals when available!)
        val lichessUsers = LinkedHashSet<String>()
        for (url in listOf(
            "https://lichess.org/api/player/top/10/rapid",
            "https://lichess.org/api/player/top/10/blitz"
        )) {
            val json = httpGetWithBackoff(url, "application/json", maxRetries = 1) ?: continue
            Regex("\"username\"\\s*:\\s*\"([^\"]+)\"").findAll(json).take(5).forEach {
                lichessUsers.add(it.groupValues[1])
            }
        }
        for (user in lichessUsers) {
            if (out.size >= (target + 1) / 2) break
            val enc = URLEncoder.encode(user, "UTF-8")
            val pgnBundle = httpGetWithBackoff(
                "https://lichess.org/api/games/user/$enc?max=3&evals=true&opening=true&pgnInJson=false",
                "application/x-chess-pgn",
                maxRetries = 1
            ) ?: continue
            val parsed = PgnFenParser.detectAndParse(pgnBundle).games
            for (g in parsed) {
                if (out.size >= (target + 1) / 2) break
                val key = buildGameKey(g, "lichess")
                out.add(FetchedAutoGame(key, "Lichess GM", g))
            }
        }

        // 2. Chess.com Leaderboards & GM archives
        if (out.size < target) {
            val lbJson = httpGetWithBackoff("https://api.chess.com/pub/leaderboards", "application/json", maxRetries = 1)
            val ccUsers = if (lbJson != null) {
                Regex("\"username\"\\s*:\\s*\"([^\"]+)\"").findAll(lbJson)
                    .map { it.groupValues[1] }.distinct().take(6).toList()
            } else emptyList()

            for (user in ccUsers) {
                if (out.size >= target) break
                val enc = URLEncoder.encode(user.lowercase(), "UTF-8")
                val arch = httpGetWithBackoff("https://api.chess.com/pub/player/$enc/games/archives", "application/json", maxRetries = 1) ?: continue
                val latestMonth = Regex("\"(https://api\\.chess\\.com/pub/player/[^\"]+/games/\\d{4}/\\d{2})\"")
                    .findAll(arch).map { it.groupValues[1] }.lastOrNull() ?: continue
                val monthJson = httpGetWithBackoff(latestMonth, "application/json", maxRetries = 1) ?: continue
                val pgns = Regex("\"pgn\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                    .findAll(monthJson).map { unescapeJson(it.groupValues[1]) }.toList().asReversed().take(3)
                for (pgn in pgns) {
                    if (out.size >= target) break
                    val g = PgnFenParser.detectAndParse(pgn).games.firstOrNull() ?: continue
                    val key = buildGameKey(g, "chesscom")
                    out.add(FetchedAutoGame(key, "Chess.com GM", g))
                }
            }
        }

        out.distinctBy { it.gameKey }.take(target)
    }

    internal fun parseLichessDailyPuzzleJson(json: String): PuzzleItem? {
        val puzzleId = extractJsonString(json, "id") ?: return null
        val pgn = extractJsonString(json, "pgn") ?: return null
        val initialPly = extractJsonInt(json, "initialPly") ?: return null
        val rating = extractJsonInt(json, "rating") ?: 1500
        val solMatch = Regex("\"solution\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1).orEmpty()
        val solution = Regex("\"([a-h][1-8][a-h][1-8][qrbn]?)\"").findAll(solMatch).map { it.groupValues[1] }.toList()
        if (solution.isEmpty()) return null
        val themesMatch = Regex("\"themes\"\\s*:\\s*\\[([^\\]]*)\\]").find(json)?.groupValues?.get(1).orEmpty()
        val themes = Regex("\"([^\"]+)\"").findAll(themesMatch).map { it.groupValues[1] }.take(3).toList()

        // Replay PGN moves up to initialPly (inclusive) to get exact puzzle FEN.
        val game = PgnFenParser.detectAndParse(pgn).games.firstOrNull() ?: return null
        val fenBeforePuzzle = when {
            initialPly + 1 in 0..game.moves.size -> game.moves[initialPly].fenAfter
            game.moves.isNotEmpty() -> game.moves.last().fenAfter
            else -> return null
        }
        val posCheck = ChessPosition.fromFen(fenBeforePuzzle) ?: return null
        if (posCheck.parseUci(solution.first()) == null) return null

        return PuzzleItem(
            id = "li_$puzzleId",
            title = "Lichess Daily",
            fen = fenBeforePuzzle,
            solutionUci = solution,
            rating = rating,
            themes = if (themes.isEmpty()) listOf("Daily") else themes,
            explanation = "Daily tactical puzzle from Lichess (Rating $rating).",
            source = PuzzleSource.LICHESS_DAILY,
            dateKey = LocalDate.now().toString()
        )
    }

    internal fun parseChessComPuzzleJson(json: String, source: PuzzleSource): PuzzleItem? {
        val title = extractJsonString(json, "title") ?: "Chess.com Puzzle"
        val fen = extractJsonString(json, "fen") ?: return null
        val rawPgn = extractJsonString(json, "pgn") ?: ""
        val parsed = PgnFenParser.detectAndParse(rawPgn).games.firstOrNull()
        val pos = ChessPosition.fromFen(fen) ?: return null
        val solMoves = ArrayList<String>()
        if (parsed != null) {
            var cur = pos
            // Match moves after the puzzle FEN appears or take full PGN moves when FEN is starting position.
            val startIdx = parsed.moves.indexOfFirst { it.fenBefore.startsWith(fen.substringBefore(' ')) }.takeIf { it >= 0 } ?: 0
            for (pm in parsed.moves.drop(startIdx)) {
                val mv = cur.parseSan(pm.san) ?: cur.parseUci(pm.uci) ?: break
                solMoves.add(mv.toUci())
                cur = cur.makeMoveCopy(mv)
            }
        }
        if (solMoves.isEmpty()) return null
        val dateSlug = extractJsonString(json, "url")?.substringAfterLast('/') ?: LocalDate.now().toString()
        return PuzzleItem(
            id = "cc_${source.name}_$dateSlug",
            title = title,
            fen = fen,
            solutionUci = solMoves,
            rating = 1500,
            themes = listOf("Daily"),
            explanation = "Puzzle from Chess.com: $title.",
            source = source,
            dateKey = LocalDate.now().toString()
        )
    }

    fun buildGameKey(game: ParsedGame, prefix: String): String {
        val link = game.headers["Link"]?.ifBlank { null } ?: game.headers["Site"]?.ifBlank { null }
        return if (!link.isNullOrBlank() && link.startsWith("http")) {
            "${prefix}_${link.hashCode().toUInt()}"
        } else {
            val sig = "${game.white}|${game.black}|${game.date}|${game.result}|${game.moves.take(10).joinToString(",") { it.uci }}"
            "${prefix}_${sig.hashCode().toUInt()}"
        }
    }

    private suspend fun httpGetWithBackoff(
        urlString: String,
        accept: String,
        extraHeaders: Map<String, String> = emptyMap(),
        maxRetries: Int = 2
    ): String? {
        var attempt = 0
        while (attempt <= maxRetries) {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_OK -> return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    429 -> {
                        if (attempt >= maxRetries) return null
                        val retryAfterSec = conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1L, 10L) ?: (2L * (attempt + 1))
                        conn.disconnect()
                        delay(retryAfterSec * 1000L)
                        attempt++
                    }
                    HttpURLConnection.HTTP_NOT_FOUND, HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> return null
                    else -> return null
                }
            } catch (_: IOException) {
                return null
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun extractJsonString(json: String, key: String): String? {
        val m = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json) ?: return null
        return unescapeJson(m.groupValues[1])
    }

    private fun extractJsonInt(json: String, key: String): Int? =
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()

    private fun extractJsonLong(json: String, key: String): Long? =
        Regex("\"$key\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toLongOrNull()

    private fun unescapeJson(raw: String): String {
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
