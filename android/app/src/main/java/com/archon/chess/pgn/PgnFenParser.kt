package com.archon.chess.pgn

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.STARTPOS_FEN

enum class InputKind(val badge: String) {
    EMPTY("Paste PGN or FEN"),
    FEN("FEN Detected"),
    SINGLE_PGN("PGN Detected"),
    MULTI_PGN("Games Found"),
    BARE_MOVELIST("Move List Detected"),
    INVALID("Unrecognized Input")
}

data class ParsedMove(
    val ply: Int,
    val san: String,
    val uci: String,
    val move: ChessMove,
    val fenBefore: String,
    val fenAfter: String,
    val side: Color,
    val clockText: String? = null,
    val evalHintText: String? = null,
    val comment: String? = null,
    val nag: String? = null
)

data class ParsedGame(
    val headers: Map<String, String>,
    val startFen: String,
    val moves: List<ParsedMove>,
    val result: String,
    val rawPgn: String
) {
    val white: String get() = headers["White"]?.ifBlank { "White" } ?: "White"
    val black: String get() = headers["Black"]?.ifBlank { "Black" } ?: "Black"
    val event: String get() = headers["Event"] ?: "Game"
    val date: String get() = headers["Date"] ?: ""
    val whiteElo: Int? get() = headers["WhiteElo"]?.toIntOrNull()
    val blackElo: Int? get() = headers["BlackElo"]?.toIntOrNull()
    val uciMoves: List<String> get() = moves.map { it.uci }
    val summaryTitle: String get() = "$white vs $black"
}

data class ParseOutcome(
    val kind: InputKind,
    val games: List<ParsedGame> = emptyList(),
    val fen: String? = null,
    val error: String? = null
) {
    val badgeText: String
        get() = if (kind == InputKind.MULTI_PGN) "${games.size} Games Found" else kind.badge
}

/**
 * Bulletproof PGN & FEN parser supporting messy real-world pastes from
 * Chess.com, Lichess, ChessBase, and messaging apps:
 * - `[Tag "Value"]` headers (including escaped quotes)
 * - `{comments}` extracting `[%clk ...]` and `[%eval ...]`
 * - Nested `(RAV sub-variations)` safely stripped from main line
 * - `$NAG` glyphs (`$1`–`$6`, etc.) and inline `!`, `!!`, `!?`, `?!`, `?`, `??`
 * - Multi-game PGN pastes (returning all games with headers for selector UI)
 * - Bare move lists without headers (`1. e4 e5 2. Nf3 ...`)
 * - Single FEN strings
 */
object PgnFenParser {

    private val RESULT_TOKENS = setOf("1-0", "0-1", "1/2-1/2", "*", "½-½")
    private val CLK_REGEX = Regex("\\[%clk\\s+([^\\]]+)\\]", RegexOption.IGNORE_CASE)
    private val EVAL_REGEX = Regex("\\[%eval\\s+([^\\]]+)\\]", RegexOption.IGNORE_CASE)
    private val INLINE_GLYPH_REGEX = Regex("([!?]+)$")
    private val MOVE_NUM_PREFIX = Regex("^\\d+\\.+")
    private val TAG_LINE_REGEX = Regex("^\\[\\s*([A-Za-z0-9_]+)\\s+\"((?:[^\"\\\\]|\\\\.)*)\"\\s*\\]$")

    fun normalizeText(raw: String): String = raw
        .replace("\uFEFF", "")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace('“', '"')
        .replace('”', '"')
        .replace('’', '\'')
        .replace('−', '-')
        .replace('–', '-')
        .replace('—', '-')
        .replace('\u00A0', ' ')

    fun detectAndParse(rawInput: String): ParseOutcome {
        val text = normalizeText(rawInput).trim()
        if (text.isEmpty()) return ParseOutcome(InputKind.EMPTY)

        // 1. Single FEN check (only when no PGN tag header and single line).
        if (!text.startsWith("[") && '\n' !in text) {
            val possibleFen = text.removePrefix("FEN:").trim()
            if (looksLikeFen(possibleFen) && ChessPosition.fromFen(possibleFen) != null) {
                return ParseOutcome(InputKind.FEN, fen = possibleFen)
            }
        }

        // 2. Parse as one or more PGN games (with or without headers).
        val chunks = splitGames(text)
        val parsed = ArrayList<ParsedGame>(chunks.size)
        var lastError: String? = null
        for (chunk in chunks) {
            val game = parseSingleGame(chunk)
            if (game != null && (game.moves.isNotEmpty() || game.startFen != STARTPOS_FEN)) {
                parsed.add(game)
            } else if (game == null) {
                lastError = "Could not parse moves from PGN input."
            }
        }

        if (parsed.isEmpty()) {
            // Final fallback: check if trimmed multi-line text contains a valid FEN line.
            for (line in text.lines()) {
                val candidate = line.trim().removePrefix("FEN:").trim()
                if (looksLikeFen(candidate) && ChessPosition.fromFen(candidate) != null) {
                    return ParseOutcome(InputKind.FEN, fen = candidate)
                }
            }
            return ParseOutcome(InputKind.INVALID, error = lastError ?: "No valid FEN or PGN moves found.")
        }

        val kind = when {
            parsed.size > 1 -> InputKind.MULTI_PGN
            parsed[0].headers.isEmpty() -> InputKind.BARE_MOVELIST
            else -> InputKind.SINGLE_PGN
        }
        return ParseOutcome(kind = kind, games = parsed)
    }

    private fun looksLikeFen(text: String): Boolean {
        val parts = text.split(Regex("\\s+"))
        return parts.size in 2..6 && parts[0].count { it == '/' } == 7
    }

    private fun splitGames(text: String): List<String> {
        val lines = text.lines()
        val games = ArrayList<String>()
        val current = StringBuilder()
        var seenMovetext = false

        for (line in lines) {
            val trimmed = line.trim()
            val isTag = TAG_LINE_REGEX.matches(trimmed)
            if (isTag && seenMovetext && current.isNotBlank()) {
                games.add(current.toString().trim())
                current.clear()
                seenMovetext = false
            }
            if (!isTag && trimmed.isNotEmpty()) {
                // Skip chat prefixes like "Check out this game:" before the first move/header.
                if (current.isEmpty() && !looksLikeMoveLine(trimmed)) {
                    continue
                }
                seenMovetext = true
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotBlank()) games.add(current.toString().trim())
        return if (games.isEmpty() && text.isNotBlank()) listOf(text) else games
    }

    private fun looksLikeMoveLine(line: String): Boolean {
        if (line.startsWith("[")) return true
        val cleaned = line.trimStart()
        return Regex("^\\d+\\.").containsMatchIn(cleaned) ||
            Regex("^(O-O|0-0|[NBRQK]?[a-h]?[1-8]?x?[a-h][1-8])").containsMatchIn(cleaned)
    }

    private fun parseSingleGame(chunk: String): ParsedGame? {
        val headers = LinkedHashMap<String, String>()
        val moveTextBuilder = StringBuilder()

        for (line in chunk.lines()) {
            val trimmed = line.trim()
            val tagMatch = TAG_LINE_REGEX.matchEntire(trimmed)
            if (tagMatch != null) {
                val key = tagMatch.groupValues[1]
                val value = tagMatch.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
                headers[key] = value
            } else {
                // Also support semicolon end-of-line comments cleanly.
                val semiIdx = line.indexOf(';')
                moveTextBuilder.append(if (semiIdx >= 0) line.substring(0, semiIdx) else line).append('\n')
            }
        }

        val startFen = headers["FEN"]?.takeIf { it.isNotBlank() } ?: STARTPOS_FEN
        var pos = ChessPosition.fromFen(startFen) ?: return null
        val moves = ArrayList<ParsedMove>(60)
        var result = headers["Result"]?.takeIf { it.isNotBlank() } ?: "*"

        val tokens = tokenizeMovetext(moveTextBuilder.toString())
        var ply = 0

        for (tok in tokens) {
            when (tok) {
                is MovetextToken.Comment -> {
                    if (moves.isNotEmpty()) {
                        val prev = moves.removeAt(moves.lastIndex)
                        val clk = CLK_REGEX.find(tok.text)?.groupValues?.get(1)?.trim() ?: prev.clockText
                        val ev = EVAL_REGEX.find(tok.text)?.groupValues?.get(1)?.trim() ?: prev.evalHintText
                        val cleanComment = tok.text
                            .replace(CLK_REGEX, "")
                            .replace(EVAL_REGEX, "")
                            .trim()
                            .takeIf { it.isNotEmpty() }
                        val merged = listOfNotNull(prev.comment, cleanComment).joinToString(" ").ifBlank { null }
                        moves.add(prev.copy(clockText = clk, evalHintText = ev, comment = merged))
                    }
                }
                is MovetextToken.Nag -> {
                    if (moves.isNotEmpty()) {
                        val prev = moves.removeAt(moves.lastIndex)
                        val glyph = nagToGlyph(tok.code) ?: prev.nag
                        moves.add(prev.copy(nag = glyph))
                    }
                }
                is MovetextToken.Word -> {
                    val rawWord = tok.text.trim()
                    if (rawWord.isEmpty()) continue
                    if (rawWord in RESULT_TOKENS) {
                        result = if (rawWord == "½-½") "1/2-1/2" else rawWord
                        continue
                    }
                    // Strip leading move numbers like "1.e4" or "12...Nf6" or "1."
                    val withoutNum = rawWord.replace(MOVE_NUM_PREFIX, "").trim()
                    if (withoutNum.isEmpty() || withoutNum in RESULT_TOKENS) {
                        if (withoutNum in RESULT_TOKENS) result = withoutNum
                        continue
                    }
                    val glyphMatch = INLINE_GLYPH_REGEX.find(withoutNum)
                    val inlineGlyph = glyphMatch?.groupValues?.get(1)
                    val sanCandidate = if (glyphMatch != null) withoutNum.dropLast(inlineGlyph!!.length) else withoutNum
                    if (sanCandidate.isEmpty() || sanCandidate == "...") continue

                    val parsedMove = pos.parseSan(sanCandidate) ?: pos.parseUci(sanCandidate)
                    if (parsedMove != null) {
                        val fenBefore = pos.toFen()
                        val side = pos.sideToMove
                        val canonicalSan = pos.toSan(parsedMove)
                        pos = pos.makeMoveCopy(parsedMove)
                        val fenAfter = pos.toFen()
                        moves.add(
                            ParsedMove(
                                ply = ply,
                                san = canonicalSan,
                                uci = parsedMove.toUci(),
                                move = parsedMove,
                                fenBefore = fenBefore,
                                fenAfter = fenAfter,
                                side = side,
                                nag = inlineGlyph
                            )
                        )
                        ply++
                    } else if (moves.isNotEmpty()) {
                        // Stop gracefully on trailing garbage chat text after a real game.
                        break
                    }
                }
            }
        }

        return ParsedGame(
            headers = headers,
            startFen = startFen,
            moves = moves,
            result = result,
            rawPgn = chunk
        )
    }

    private sealed interface MovetextToken {
        data class Word(val text: String) : MovetextToken
        data class Comment(val text: String) : MovetextToken
        data class Nag(val code: Int) : MovetextToken
    }

    private fun tokenizeMovetext(input: String): List<MovetextToken> {
        val tokens = ArrayList<MovetextToken>(128)
        val n = input.length
        var i = 0
        var variationDepth = 0

        while (i < n) {
            val ch = input[i]
            when {
                ch == '{' -> {
                    val end = input.indexOf('}', i + 1)
                    val closeIdx = if (end == -1) n else end
                    if (variationDepth == 0) {
                        tokens.add(MovetextToken.Comment(input.substring(i + 1, closeIdx)))
                    }
                    i = closeIdx + 1
                }
                ch == '(' -> {
                    variationDepth++
                    i++
                }
                ch == ')' -> {
                    if (variationDepth > 0) variationDepth--
                    i++
                }
                ch == '$' -> {
                    val start = i + 1
                    var j = start
                    while (j < n && input[j].isDigit()) j++
                    if (variationDepth == 0 && j > start) {
                        tokens.add(MovetextToken.Nag(input.substring(start, j).toInt()))
                    }
                    i = j
                }
                ch.isWhitespace() -> i++
                else -> {
                    val start = i
                    while (i < n && !input[i].isWhitespace() && input[i] !in charArrayOf('{', '}', '(', ')', '$')) {
                        i++
                    }
                    if (variationDepth == 0) {
                        tokens.add(MovetextToken.Word(input.substring(start, i)))
                    }
                }
            }
        }
        return tokens
    }

    fun nagToGlyph(code: Int): String? = when (code) {
        1 -> "!"
        2 -> "?"
        3 -> "!!"
        4 -> "??"
        5 -> "!?"
        6 -> "?!"
        else -> null
    }
}
