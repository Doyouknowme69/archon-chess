package com.archon.chess.engine

import kotlin.math.abs

/**
 * Pure Kotlin chess rules, attack geometry, legality, SAN/UCI conversion, and SEE.
 * Used for host JVM JUnit testing, Move Classification, Tactical Motifs, and instant UI board updates.
 */
class ChessPosition private constructor(
    private val board: Array<Piece?>,
    var sideToMove: Color,
    var castling: Int,
    var epSquare: Int,
    var halfmoveClock: Int,
    var fullmoveNumber: Int
) {
    fun pieceAt(sq: Int): Piece? = if (sq in 0..63) board[sq] else null

    fun copy(): ChessPosition = ChessPosition(
        board.copyOf(),
        sideToMove,
        castling,
        epSquare,
        halfmoveClock,
        fullmoveNumber
    )

    fun kingSquare(color: Color): Int {
        for (sq in 0..63) {
            val p = board[sq]
            if (p != null && p.color == color && p.type == PieceType.KING) return sq
        }
        return Squares.NONE
    }

    fun allPieces(): List<Pair<Int, Piece>> {
        val out = ArrayList<Pair<Int, Piece>>(32)
        for (sq in 0..63) {
            val p = board[sq]
            if (p != null) out.add(sq to p)
        }
        return out
    }

    fun pieceCount(): Int = board.count { it != null }

    fun nonPawnMaterial(color: Color): Int {
        var total = 0
        for (p in board) {
            if (p != null && p.color == color && p.type != PieceType.PAWN && p.type != PieceType.KING) {
                total += p.type.seeValue
            }
        }
        return total
    }

    fun totalMaterial(color: Color): Int {
        var total = 0
        for (p in board) {
            if (p != null && p.color == color && p.type != PieceType.KING) {
                total += p.type.seeValue
            }
        }
        return total
    }

    fun gamePhase(ply: Int): GamePhase {
        val nonPawnTotal = nonPawnMaterial(Color.WHITE) + nonPawnMaterial(Color.BLACK)
        val queens = board.count { it?.type == PieceType.QUEEN }
        return when {
            ply < 16 && nonPawnTotal >= 4400 -> GamePhase.OPENING
            nonPawnTotal <= 2600 || (queens == 0 && nonPawnTotal <= 3400) -> GamePhase.ENDGAME
            else -> GamePhase.MIDDLEGAME
        }
    }

    fun toFen(): String {
        val sb = StringBuilder(80)
        for (r in 7 downTo 0) {
            var empty = 0
            for (f in 0..7) {
                val p = board[Squares.of(f, r)]
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(p.fenChar)
                }
            }
            if (empty > 0) sb.append(empty)
            if (r > 0) sb.append('/')
        }
        sb.append(' ').append(if (sideToMove == Color.WHITE) 'w' else 'b').append(' ')
        if (castling == CastleRights.NONE) {
            sb.append('-')
        } else {
            if ((castling and CastleRights.WHITE_OO) != 0) sb.append('K')
            if ((castling and CastleRights.WHITE_OOO) != 0) sb.append('Q')
            if ((castling and CastleRights.BLACK_OO) != 0) sb.append('k')
            if ((castling and CastleRights.BLACK_OOO) != 0) sb.append('q')
        }
        sb.append(' ').append(Squares.name(epSquare))
        sb.append(' ').append(halfmoveClock)
        sb.append(' ').append(fullmoveNumber)
        return sb.toString()
    }

    fun isSquareAttacked(sq: Int, by: Color, customBoard: Array<Piece?> = board): Boolean {
        val tf = Squares.fileOf(sq)
        val tr = Squares.rankOf(sq)

        // Pawn attacks
        val pawnRank = if (by == Color.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = tf + df
                if (pf in 0..7) {
                    val p = customBoard[Squares.of(pf, pawnRank)]
                    if (p != null && p.color == by && p.type == PieceType.PAWN) return true
                }
            }
        }

        // Knight attacks
        for (i in KNIGHT_DF.indices) {
            val nf = tf + KNIGHT_DF[i]
            val nr = tr + KNIGHT_DR[i]
            if (Squares.isValid(nf, nr)) {
                val p = customBoard[Squares.of(nf, nr)]
                if (p != null && p.color == by && p.type == PieceType.KNIGHT) return true
            }
        }

        // King attacks
        for (i in KING_DF.indices) {
            val kf = tf + KING_DF[i]
            val kr = tr + KING_DR[i]
            if (Squares.isValid(kf, kr)) {
                val p = customBoard[Squares.of(kf, kr)]
                if (p != null && p.color == by && p.type == PieceType.KING) return true
            }
        }

        // Diagonal sliders (bishop / queen)
        for (d in 0 until 4) {
            var f = tf + DIAG_DF[d]
            var r = tr + DIAG_DR[d]
            while (Squares.isValid(f, r)) {
                val p = customBoard[Squares.of(f, r)]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += DIAG_DF[d]
                r += DIAG_DR[d]
            }
        }

        // Orthogonal sliders (rook / queen)
        for (d in 0 until 4) {
            var f = tf + ORTHO_DF[d]
            var r = tr + ORTHO_DR[d]
            while (Squares.isValid(f, r)) {
                val p = customBoard[Squares.of(f, r)]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        return true
                    }
                    break
                }
                f += ORTHO_DF[d]
                r += ORTHO_DR[d]
            }
        }
        return false
    }

    fun attackersTo(sq: Int, by: Color, customBoard: Array<Piece?> = board): List<Int> {
        val result = ArrayList<Int>(8)
        val tf = Squares.fileOf(sq)
        val tr = Squares.rankOf(sq)

        val pawnRank = if (by == Color.WHITE) tr - 1 else tr + 1
        if (pawnRank in 0..7) {
            for (df in intArrayOf(-1, 1)) {
                val pf = tf + df
                if (pf in 0..7) {
                    val psq = Squares.of(pf, pawnRank)
                    val p = customBoard[psq]
                    if (p != null && p.color == by && p.type == PieceType.PAWN) result.add(psq)
                }
            }
        }
        for (i in KNIGHT_DF.indices) {
            val nf = tf + KNIGHT_DF[i]
            val nr = tr + KNIGHT_DR[i]
            if (Squares.isValid(nf, nr)) {
                val nsq = Squares.of(nf, nr)
                val p = customBoard[nsq]
                if (p != null && p.color == by && p.type == PieceType.KNIGHT) result.add(nsq)
            }
        }
        for (i in KING_DF.indices) {
            val kf = tf + KING_DF[i]
            val kr = tr + KING_DR[i]
            if (Squares.isValid(kf, kr)) {
                val ksq = Squares.of(kf, kr)
                val p = customBoard[ksq]
                if (p != null && p.color == by && p.type == PieceType.KING) result.add(ksq)
            }
        }
        for (d in 0 until 4) {
            var f = tf + DIAG_DF[d]
            var r = tr + DIAG_DR[d]
            while (Squares.isValid(f, r)) {
                val s = Squares.of(f, r)
                val p = customBoard[s]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.BISHOP || p.type == PieceType.QUEEN)) {
                        result.add(s)
                    }
                    break
                }
                f += DIAG_DF[d]
                r += DIAG_DR[d]
            }
        }
        for (d in 0 until 4) {
            var f = tf + ORTHO_DF[d]
            var r = tr + ORTHO_DR[d]
            while (Squares.isValid(f, r)) {
                val s = Squares.of(f, r)
                val p = customBoard[s]
                if (p != null) {
                    if (p.color == by && (p.type == PieceType.ROOK || p.type == PieceType.QUEEN)) {
                        result.add(s)
                    }
                    break
                }
                f += ORTHO_DF[d]
                r += ORTHO_DR[d]
            }
        }
        return result
    }

    fun inCheck(color: Color = sideToMove): Boolean {
        val ksq = kingSquare(color)
        return ksq != Squares.NONE && isSquareAttacked(ksq, color.opposite())
    }

    fun makeMoveCopy(move: ChessMove): ChessPosition {
        val next = copy()
        next.applyMove(move)
        return next
    }

    fun applyMove(move: ChessMove) {
        val moved = board[move.from] ?: error("No piece on ${Squares.name(move.from)}")
        val us = moved.color
        val them = us.opposite()
        val captured = if (move.isEnPassant) {
            val capSq = if (us == Color.WHITE) move.to - 8 else move.to + 8
            val c = board[capSq]
            board[capSq] = null
            c
        } else {
            board[move.to]
        }

        board[move.from] = null
        board[move.to] = if (move.promotion != null) Piece(us, move.promotion) else moved

        if (move.isCastleKing) {
            val rFrom = if (us == Color.WHITE) Squares.H1 else Squares.H8
            val rTo = if (us == Color.WHITE) Squares.F1 else Squares.F8
            board[rTo] = board[rFrom]
            board[rFrom] = null
        } else if (move.isCastleQueen) {
            val rFrom = if (us == Color.WHITE) Squares.A1 else Squares.A8
            val rTo = if (us == Color.WHITE) Squares.D1 else Squares.D8
            board[rTo] = board[rFrom]
            board[rFrom] = null
        }

        // Update castling rights
        if (move.from == Squares.E1 || move.to == Squares.E1) castling = castling and (CastleRights.WHITE_OO or CastleRights.WHITE_OOO).inv()
        if (move.from == Squares.A1 || move.to == Squares.A1) castling = castling and CastleRights.WHITE_OOO.inv()
        if (move.from == Squares.H1 || move.to == Squares.H1) castling = castling and CastleRights.WHITE_OO.inv()
        if (move.from == Squares.E8 || move.to == Squares.E8) castling = castling and (CastleRights.BLACK_OO or CastleRights.BLACK_OOO).inv()
        if (move.from == Squares.A8 || move.to == Squares.A8) castling = castling and CastleRights.BLACK_OOO.inv()
        if (move.from == Squares.H8 || move.to == Squares.H8) castling = castling and CastleRights.BLACK_OO.inv()

        epSquare = if (move.isDoublePush) {
            if (us == Color.WHITE) move.from + 8 else move.from - 8
        } else {
            Squares.NONE
        }

        halfmoveClock = if (moved.type == PieceType.PAWN || captured != null) 0 else halfmoveClock + 1
        if (us == Color.BLACK) fullmoveNumber++
        sideToMove = them
    }

    fun generateLegalMoves(): List<ChessMove> {
        val us = sideToMove
        val them = us.opposite()
        val pseudo = ArrayList<ChessMove>(48)

        for (sq in 0..63) {
            val p = board[sq] ?: continue
            if (p.color != us) continue
            val f = Squares.fileOf(sq)
            val r = Squares.rankOf(sq)

            when (p.type) {
                PieceType.PAWN -> {
                    val dir = if (us == Color.WHITE) 1 else -1
                    val startRank = if (us == Color.WHITE) 1 else 6
                    val promoRank = if (us == Color.WHITE) 7 else 0
                    val nr = r + dir
                    if (nr in 0..7) {
                        val oneSq = Squares.of(f, nr)
                        if (board[oneSq] == null) {
                            if (nr == promoRank) {
                                for (pt in PROMO_TYPES) pseudo.add(ChessMove(sq, oneSq, promotion = pt))
                            } else {
                                pseudo.add(ChessMove(sq, oneSq))
                                if (r == startRank) {
                                    val twoSq = Squares.of(f, r + 2 * dir)
                                    if (board[twoSq] == null) {
                                        pseudo.add(ChessMove(sq, twoSq, isDoublePush = true))
                                    }
                                }
                            }
                        }
                        for (df in intArrayOf(-1, 1)) {
                            val nf = f + df
                            if (nf !in 0..7) continue
                            val capSq = Squares.of(nf, nr)
                            val target = board[capSq]
                            if (target != null && target.color == them) {
                                if (nr == promoRank) {
                                    for (pt in PROMO_TYPES) {
                                        pseudo.add(ChessMove(sq, capSq, promotion = pt, isCapture = true))
                                    }
                                } else {
                                    pseudo.add(ChessMove(sq, capSq, isCapture = true))
                                }
                            } else if (capSq == epSquare) {
                                pseudo.add(ChessMove(sq, capSq, isCapture = true, isEnPassant = true))
                            }
                        }
                    }
                }
                PieceType.KNIGHT -> {
                    for (i in KNIGHT_DF.indices) {
                        val nf = f + KNIGHT_DF[i]
                        val nr = r + KNIGHT_DR[i]
                        if (!Squares.isValid(nf, nr)) continue
                        val to = Squares.of(nf, nr)
                        val t = board[to]
                        if (t == null) pseudo.add(ChessMove(sq, to))
                        else if (t.color == them) pseudo.add(ChessMove(sq, to, isCapture = true))
                    }
                }
                PieceType.BISHOP -> genSliding(sq, them, DIAG_DF, DIAG_DR, pseudo)
                PieceType.ROOK -> genSliding(sq, them, ORTHO_DF, ORTHO_DR, pseudo)
                PieceType.QUEEN -> {
                    genSliding(sq, them, DIAG_DF, DIAG_DR, pseudo)
                    genSliding(sq, them, ORTHO_DF, ORTHO_DR, pseudo)
                }
                PieceType.KING -> {
                    for (i in KING_DF.indices) {
                        val nf = f + KING_DF[i]
                        val nr = r + KING_DR[i]
                        if (!Squares.isValid(nf, nr)) continue
                        val to = Squares.of(nf, nr)
                        val t = board[to]
                        if (t == null) pseudo.add(ChessMove(sq, to))
                        else if (t.color == them) pseudo.add(ChessMove(sq, to, isCapture = true))
                    }
                    if (!inCheck(us)) {
                        if (us == Color.WHITE) {
                            if ((castling and CastleRights.WHITE_OO) != 0 &&
                                board[Squares.F1] == null && board[Squares.G1] == null &&
                                board[Squares.H1] == Piece(Color.WHITE, PieceType.ROOK) &&
                                !isSquareAttacked(Squares.F1, Color.BLACK) &&
                                !isSquareAttacked(Squares.G1, Color.BLACK)
                            ) {
                                pseudo.add(ChessMove(Squares.E1, Squares.G1, isCastleKing = true))
                            }
                            if ((castling and CastleRights.WHITE_OOO) != 0 &&
                                board[Squares.B1] == null && board[Squares.C1] == null &&
                                board[Squares.D1] == null &&
                                board[Squares.A1] == Piece(Color.WHITE, PieceType.ROOK) &&
                                !isSquareAttacked(Squares.D1, Color.BLACK) &&
                                !isSquareAttacked(Squares.C1, Color.BLACK)
                            ) {
                                pseudo.add(ChessMove(Squares.E1, Squares.C1, isCastleQueen = true))
                            }
                        } else {
                            if ((castling and CastleRights.BLACK_OO) != 0 &&
                                board[Squares.F8] == null && board[Squares.G8] == null &&
                                board[Squares.H8] == Piece(Color.BLACK, PieceType.ROOK) &&
                                !isSquareAttacked(Squares.F8, Color.WHITE) &&
                                !isSquareAttacked(Squares.G8, Color.WHITE)
                            ) {
                                pseudo.add(ChessMove(Squares.E8, Squares.G8, isCastleKing = true))
                            }
                            if ((castling and CastleRights.BLACK_OOO) != 0 &&
                                board[Squares.B8] == null && board[Squares.C8] == null &&
                                board[Squares.D8] == null &&
                                board[Squares.A8] == Piece(Color.BLACK, PieceType.ROOK) &&
                                !isSquareAttacked(Squares.D8, Color.WHITE) &&
                                !isSquareAttacked(Squares.C8, Color.WHITE)
                            ) {
                                pseudo.add(ChessMove(Squares.E8, Squares.C8, isCastleQueen = true))
                            }
                        }
                    }
                }
            }
        }

        return pseudo.filter { m -> !makeMoveCopy(m).inCheck(us) }
    }

    private fun genSliding(
        from: Int,
        them: Color,
        dfs: IntArray,
        drs: IntArray,
        out: MutableList<ChessMove>
    ) {
        val f0 = Squares.fileOf(from)
        val r0 = Squares.rankOf(from)
        for (d in dfs.indices) {
            var f = f0 + dfs[d]
            var r = r0 + drs[d]
            while (Squares.isValid(f, r)) {
                val to = Squares.of(f, r)
                val target = board[to]
                if (target == null) {
                    out.add(ChessMove(from, to))
                } else {
                    if (target.color == them) out.add(ChessMove(from, to, isCapture = true))
                    break
                }
                f += dfs[d]
                r += drs[d]
            }
        }
    }

    fun isCheckmate(): Boolean = inCheck() && generateLegalMoves().isEmpty()
    fun isStalemate(): Boolean = !inCheck() && generateLegalMoves().isEmpty()

    fun isInsufficientMaterial(): Boolean {
        var pawnsOrMajor = false
        val bishops = ArrayList<Int>(4)
        var knights = 0
        for (sq in 0..63) {
            val p = board[sq] ?: continue
            when (p.type) {
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> pawnsOrMajor = true
                PieceType.BISHOP -> bishops.add(sq)
                PieceType.KNIGHT -> knights++
                PieceType.KING -> Unit
            }
        }
        if (pawnsOrMajor) return false
        val minors = knights + bishops.size
        if (minors <= 1) return true
        if (knights == 0 && bishops.size == 2) {
            return Squares.isLight(bishops[0]) == Squares.isLight(bishops[1])
        }
        return false
    }

    fun givesCheck(move: ChessMove): Boolean = makeMoveCopy(move).inCheck(sideToMove.opposite())

    fun parseUci(uci: String): ChessMove? {
        val t = uci.trim().lowercase()
        if (t.length !in 4..5) return null
        val from = Squares.parse(t.substring(0, 2))
        val to = Squares.parse(t.substring(2, 4))
        if (from == Squares.NONE || to == Squares.NONE) return null
        val promo = if (t.length == 5) {
            when (t[4]) {
                'n' -> PieceType.KNIGHT
                'b' -> PieceType.BISHOP
                'r' -> PieceType.ROOK
                'q' -> PieceType.QUEEN
                else -> return null
            }
        } else null
        return generateLegalMoves().firstOrNull {
            it.from == from && it.to == to && it.promotion == promo
        }
    }

    fun parseSan(sanRaw: String): ChessMove? {
        val clean = sanRaw
            .trim()
            .replace("0", "O")
            .replace("−", "-")
            .replace("–", "-")
            .replace("—", "-")
            .filterNot { it == '+' || it == '#' || it == '!' || it == '?' }
        if (clean.isEmpty()) return null

        val legal = generateLegalMoves()
        if (clean == "O-O") return legal.firstOrNull { it.isCastleKing }
        if (clean == "O-O-O") return legal.firstOrNull { it.isCastleQueen }

        var body = clean
        var promo: PieceType? = null
        val eqIdx = body.indexOf('=')
        if (eqIdx >= 0) {
            if (eqIdx + 1 >= body.length) return null
            promo = PieceType.fromChar(body[eqIdx + 1]) ?: return null
            if (promo == PieceType.PAWN || promo == PieceType.KING) return null
            body = body.substring(0, eqIdx)
        } else if (body.length >= 3 && body.last() in charArrayOf('Q', 'R', 'B', 'N')) {
            promo = PieceType.fromChar(body.last())
            body = body.dropLast(1)
        }

        val stripped = body.filterNot { it == 'x' || it == 'X' || it == ':' || it == '-' }
        if (stripped.length < 2) return null
        val to = Squares.parse(stripped.takeLast(2))
        if (to == Squares.NONE) return null
        val prefix = stripped.dropLast(2)

        val pieceType: PieceType
        var idx = 0
        if (prefix.isNotEmpty() && prefix[0] in charArrayOf('N', 'B', 'R', 'Q', 'K')) {
            pieceType = PieceType.fromChar(prefix[0]) ?: return null
            idx = 1
        } else {
            pieceType = PieceType.PAWN
        }

        var disambFile = -1
        var disambRank = -1
        while (idx < prefix.length) {
            val ch = prefix[idx]
            when (ch) {
                in 'a'..'h' -> disambFile = ch - 'a'
                in '1'..'8' -> disambRank = ch - '1'
                else -> return null
            }
            idx++
        }

        val matches = legal.filter { m ->
            val p = board[m.from] ?: return@filter false
            p.type == pieceType &&
                m.to == to &&
                (disambFile == -1 || Squares.fileOf(m.from) == disambFile) &&
                (disambRank == -1 || Squares.rankOf(m.from) == disambRank) &&
                m.promotion == promo
        }
        return if (matches.size == 1) matches[0] else null
    }

    fun toSan(move: ChessMove): String {
        val piece = board[move.from] ?: return move.toUci()
        val base = when {
            move.isCastleKing -> "O-O"
            move.isCastleQueen -> "O-O-O"
            piece.type == PieceType.PAWN -> {
                val sb = StringBuilder()
                if (move.isCapture) {
                    sb.append(('a'.code + Squares.fileOf(move.from)).toChar()).append('x')
                }
                sb.append(Squares.name(move.to))
                if (move.promotion != null) {
                    sb.append('=').append(move.promotion.symbol)
                }
                sb.toString()
            }
            else -> {
                val legal = generateLegalMoves()
                val conflicts = legal.filter {
                    it != move && it.to == move.to && board[it.from]?.type == piece.type
                }
                val sb = StringBuilder().append(piece.type.symbol)
                if (conflicts.isNotEmpty()) {
                    val sameFile = conflicts.any { Squares.fileOf(it.from) == Squares.fileOf(move.from) }
                    val sameRank = conflicts.any { Squares.rankOf(it.from) == Squares.rankOf(move.from) }
                    if (!sameFile) sb.append(('a'.code + Squares.fileOf(move.from)).toChar())
                    else if (!sameRank) sb.append(('1'.code + Squares.rankOf(move.from)).toChar())
                    else sb.append(Squares.name(move.from))
                }
                if (move.isCapture) sb.append('x')
                sb.append(Squares.name(move.to))
                sb.toString()
            }
        }
        val after = makeMoveCopy(move)
        return when {
            after.isCheckmate() -> "$base#"
            after.inCheck() -> "$base+"
            else -> base
        }
    }

    /**
     * Static Exchange Evaluation (SEE) returning the net centipawn gain/loss of playing [move]
     * from the mover's perspective (negative values mean the moved piece is lost/sacrificed).
     */
    fun see(move: ChessMove): Int {
        if (move.isCastle) return 0
        val attacker = board[move.from] ?: return 0
        val tmp = board.copyOf()
        val us = attacker.color

        val initialGain = when {
            move.isEnPassant -> {
                val capSq = if (us == Color.WHITE) move.to - 8 else move.to + 8
                tmp[capSq] = null
                PieceType.PAWN.seeValue
            }
            else -> tmp[move.to]?.type?.seeValue ?: 0
        } + if (move.promotion != null) move.promotion.seeValue - PieceType.PAWN.seeValue else 0

        val movedValue = (move.promotion ?: attacker.type).seeValue
        tmp[move.from] = null
        tmp[move.to] = Piece(us, move.promotion ?: attacker.type)

        val gains = IntArray(32)
        var d = 0
        gains[0] = initialGain
        var side = us.opposite()
        var currentVal = movedValue

        while (d < 30) {
            val attackers = attackersTo(move.to, side, tmp)
            if (attackers.isEmpty()) break
            val lvaSq = attackers.minByOrNull { tmp[it]!!.type.seeValue } ?: break
            val lva = tmp[lvaSq]!!
            d++
            gains[d] = currentVal - gains[d - 1]
            if (maxOf(-gains[d - 1], gains[d]) < 0) break
            tmp[lvaSq] = null
            tmp[move.to] = lva
            currentVal = lva.type.seeValue
            side = side.opposite()
            if (lva.type == PieceType.KING) {
                if (attackersTo(move.to, side, tmp).isNotEmpty()) d--
                break
            }
        }
        for (i in d - 1 downTo 0) {
            gains[i] = -maxOf(-gains[i], gains[i + 1])
        }
        return gains[0]
    }

    fun seeGe(move: ChessMove, threshold: Int): Boolean = see(move) >= threshold

    companion object {
        private val KNIGHT_DF = intArrayOf(-2, -2, -1, -1, 1, 1, 2, 2)
        private val KNIGHT_DR = intArrayOf(-1, 1, -2, 2, -2, 2, -1, 1)
        private val KING_DF = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        private val KING_DR = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        private val DIAG_DF = intArrayOf(1, 1, -1, -1)
        private val DIAG_DR = intArrayOf(1, -1, 1, -1)
        private val ORTHO_DF = intArrayOf(1, -1, 0, 0)
        private val ORTHO_DR = intArrayOf(0, 0, 1, -1)
        private val PROMO_TYPES = arrayOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

        fun startpos(): ChessPosition = fromFen(STARTPOS_FEN)!!

        fun fromFen(fenRaw: String): ChessPosition? {
            val parts = fenRaw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (parts.size < 2) return null

            val board = arrayOfNulls<Piece>(64)
            var rank = 7
            var file = 0
            var wKings = 0
            var bKings = 0
            for (ch in parts[0]) {
                when {
                    ch == '/' -> {
                        if (file != 8 || rank == 0) return null
                        rank--
                        file = 0
                    }
                    ch in '1'..'8' -> {
                        file += (ch - '0')
                        if (file > 8) return null
                    }
                    else -> {
                        val p = Piece.fromFenChar(ch) ?: return null
                        if (file >= 8) return null
                        board[Squares.of(file, rank)] = p
                        if (p.type == PieceType.KING) {
                            if (p.color == Color.WHITE) wKings++ else bKings++
                        }
                        file++
                    }
                }
            }
            if (rank != 0 || file != 8 || wKings != 1 || bKings != 1) return null

            val stm = when (parts[1]) {
                "w" -> Color.WHITE
                "b" -> Color.BLACK
                else -> return null
            }

            var castling = CastleRights.NONE
            if (parts.size >= 3 && parts[2] != "-") {
                for (ch in parts[2]) {
                    castling = when (ch) {
                        'K' -> castling or CastleRights.WHITE_OO
                        'Q' -> castling or CastleRights.WHITE_OOO
                        'k' -> castling or CastleRights.BLACK_OO
                        'q' -> castling or CastleRights.BLACK_OOO
                        else -> return null
                    }
                }
            }

            val epSq = if (parts.size >= 4 && parts[3] != "-") {
                val s = Squares.parse(parts[3])
                if (s == Squares.NONE) return null
                val er = Squares.rankOf(s)
                if ((stm == Color.WHITE && er != 5) || (stm == Color.BLACK && er != 2)) return null
                s
            } else {
                Squares.NONE
            }

            val halfmove = if (parts.size >= 5) parts[4].toIntOrNull()?.takeIf { it >= 0 } ?: return null else 0
            val fullmove = if (parts.size >= 6) parts[5].toIntOrNull()?.takeIf { it >= 1 } ?: return null else 1

            val pos = ChessPosition(board, stm, castling, epSq, halfmove, fullmove)
            if (pos.inCheck(stm.opposite())) return null
            return pos
        }
    }
}
