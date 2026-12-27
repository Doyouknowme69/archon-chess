package com.archon.chess.engine

enum class Color(val code: Int) {
    WHITE(0),
    BLACK(1);

    fun opposite(): Color = if (this == WHITE) BLACK else WHITE

    companion object {
        fun fromCode(code: Int): Color = if (code == 0) WHITE else BLACK
    }
}

enum class PieceType(val code: Int, val symbol: Char, val seeValue: Int) {
    PAWN(0, 'P', 100),
    KNIGHT(1, 'N', 320),
    BISHOP(2, 'B', 330),
    ROOK(3, 'R', 500),
    QUEEN(4, 'Q', 900),
    KING(5, 'K', 20000);

    companion object {
        fun fromCode(code: Int): PieceType = entries[code]
        fun fromChar(ch: Char): PieceType? = when (ch.uppercaseChar()) {
            'P' -> PAWN
            'N' -> KNIGHT
            'B' -> BISHOP
            'R' -> ROOK
            'Q' -> QUEEN
            'K' -> KING
            else -> null
        }
    }
}

data class Piece(val color: Color, val type: PieceType) {
    val fenChar: Char
        get() = if (color == Color.WHITE) type.symbol else type.symbol.lowercaseChar()

    companion object {
        fun fromFenChar(ch: Char): Piece? {
            val type = PieceType.fromChar(ch) ?: return null
            val color = if (ch.isUpperCase()) Color.WHITE else Color.BLACK
            return Piece(color, type)
        }
    }
}

object Squares {
    const val A1 = 0
    const val B1 = 1
    const val C1 = 2
    const val D1 = 3
    const val E1 = 4
    const val F1 = 5
    const val G1 = 6
    const val H1 = 7
    const val A8 = 56
    const val B8 = 57
    const val C8 = 58
    const val D8 = 59
    const val E8 = 60
    const val F8 = 61
    const val G8 = 62
    const val H8 = 63
    const val NONE = -1

    fun fileOf(sq: Int): Int = sq and 7
    fun rankOf(sq: Int): Int = sq ushr 3
    fun of(file: Int, rank: Int): Int = (rank shl 3) or file
    fun isValid(file: Int, rank: Int): Boolean = file in 0..7 && rank in 0..7
    fun isLight(sq: Int): Boolean = ((fileOf(sq) + rankOf(sq)) and 1) != 0

    fun name(sq: Int): String {
        if (sq !in 0..63) return "-"
        val f = ('a'.code + fileOf(sq)).toChar()
        val r = ('1'.code + rankOf(sq)).toChar()
        return "$f$r"
    }

    fun parse(text: String): Int {
        if (text.length != 2) return NONE
        val f = text[0].lowercaseChar() - 'a'
        val r = text[1] - '1'
        return if (isValid(f, r)) of(f, r) else NONE
    }
}

object CastleRights {
    const val NONE = 0
    const val WHITE_OO = 1
    const val WHITE_OOO = 2
    const val BLACK_OO = 4
    const val BLACK_OOO = 8
}

data class ChessMove(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val isCapture: Boolean = false,
    val isEnPassant: Boolean = false,
    val isCastleKing: Boolean = false,
    val isCastleQueen: Boolean = false,
    val isDoublePush: Boolean = false
) {
    val isCastle: Boolean get() = isCastleKing || isCastleQueen

    fun toUci(): String {
        val base = Squares.name(from) + Squares.name(to)
        return if (promotion != null) base + promotion.symbol.lowercaseChar() else base
    }
}

const val STARTPOS_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

enum class GamePhase(val label: String) {
    OPENING("Opening"),
    MIDDLEGAME("Middlegame"),
    ENDGAME("Endgame")
}

data class EvalScore(
    val cp: Int,
    val isMate: Boolean = false,
    val mateInMoves: Int = 0
) {
    fun displayText(whitePerspective: Boolean = true, stm: Color = Color.WHITE): String {
        val sign = if (whitePerspective && stm == Color.BLACK) -1 else 1
        return if (isMate) {
            if (mateInMoves == 0) "#"
            else {
                val m = mateInMoves * sign
                if (m > 0) "M$m" else "-M${-m}"
            }
        } else {
            val pawns = (cp * sign) / 100.0
            if (pawns >= 0) "+%.1f".format(java.util.Locale.US, pawns)
            else "%.1f".format(java.util.Locale.US, pawns)
        }
    }

    fun negated(): EvalScore =
        if (isMate) EvalScore(-cp, true, -mateInMoves) else EvalScore(-cp, false, 0)

    companion object {
        const val MATE_CP = 30000
    }
}

data class Wdl(val win: Int, val draw: Int, val loss: Int)
