package com.archon.chess.analysis

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares
import kotlin.math.abs

enum class TacticalMotif(val label: String) {
    FORK("Fork"),
    PIN("Pin"),
    SKEWER("Skewer"),
    DISCOVERED_CHECK("Discovered Check"),
    DISCOVERED_ATTACK("Discovered Attack"),
    HANGING_PIECE("Hanging Piece"),
    BACK_RANK_MATE("Back-Rank Mate"),
    TRAPPED_PIECE("Trapped Piece"),
    PASSED_PAWN("Passed Pawn"),
    KING_SAFETY("King Safety")
}

data class CoachInsight(
    val motifs: List<TacticalMotif>,
    val headline: String,
    val explanation: String
)

/**
 * Pure-geometry tactical motif detector generating crisp, honest Coach explanations.
 */
object TacticalMotifDetector {

    fun detect(
        before: ChessPosition,
        played: ChessMove,
        bestMoveUci: String,
        moveClass: MoveClass,
        bestPvUci: List<String>
    ): CoachInsight {
        val after = before.makeMoveCopy(played)
        val us = before.sideToMove
        val them = us.opposite()
        val motifs = LinkedHashSet<TacticalMotif>()
        val bestMove = before.parseUci(bestMoveUci)

        // Inspect both the played move (if good/brilliant) and the missed best move (if error).
        val focusMove = if (moveClass in listOf(MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS) && bestMove != null) {
            bestMove
        } else {
            played
        }
        val focusAfter = before.makeMoveCopy(focusMove)
        val movedPiece = before.pieceAt(focusMove.from)

        // 1. Back-rank mate threat or delivery
        if (isBackRankPattern(focusAfter, us, them)) {
            motifs.add(TacticalMotif.BACK_RANK_MATE)
        }

        // 2. Discovered check / discovered attack
        if (movedPiece != null && isDiscoveredCheck(before, focusAfter, focusMove, us, them)) {
            motifs.add(TacticalMotif.DISCOVERED_CHECK)
        } else if (movedPiece != null && isDiscoveredAttack(before, focusAfter, focusMove, us, them)) {
            motifs.add(TacticalMotif.DISCOVERED_ATTACK)
        }

        // 3. Fork (moved piece attacks 2+ valuable targets: King/Queen/Rook/undefended Minor)
        if (movedPiece != null && isFork(focusAfter, focusMove.to, us, them)) {
            motifs.add(TacticalMotif.FORK)
        }

        // 4. Pin / Skewer along line rays from moved piece
        if (movedPiece != null && (movedPiece.type == PieceType.BISHOP || movedPiece.type == PieceType.ROOK || movedPiece.type == PieceType.QUEEN)) {
            val rayMotif = detectPinOrSkewer(focusAfter, focusMove.to, us, them)
            if (rayMotif != null) motifs.add(rayMotif)
        }

        // 5. Hanging piece left by played move (for errors) or captured by focusMove
        if (moveClass in listOf(MoveClass.INACCURACY, MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS)) {
            if (hasHangingPiece(after, us, them)) motifs.add(TacticalMotif.HANGING_PIECE)
        } else if (focusMove.isCapture && before.attackersTo(focusMove.to, them).isEmpty()) {
            val victim = before.pieceAt(focusMove.to)
            if (victim != null && victim.type != PieceType.PAWN) motifs.add(TacticalMotif.HANGING_PIECE)
        }

        // 6. Passed pawn push/creation
        if (movedPiece?.type == PieceType.PAWN && isPassedPawn(focusAfter, focusMove.to, us)) {
            motifs.add(TacticalMotif.PASSED_PAWN)
        }

        // 7. Trapped piece (enemy minor/major has 0 safe escapes)
        if (hasTrappedPiece(focusAfter, them, us)) {
            motifs.add(TacticalMotif.TRAPPED_PIECE)
        }

        // 8. King safety (king exposed or castled/attacked near king ring)
        if (isKingExposed(after, us, them) || (focusAfter.inCheck(them) && !after.isCheckmate())) {
            motifs.add(TacticalMotif.KING_SAFETY)
        }

        val sanPlayed = before.toSan(played)
        val sanBest = bestMove?.let { before.toSan(it) } ?: bestMoveUci
        val primaryMotif = motifs.firstOrNull()
        val motifText = primaryMotif?.label

        val pvHint = if (bestPvUci.size >= 2) {
            " Best line: ${bestPvUci.take(4).joinToString(" ")}."
        } else ""

        val (headline, explanation) = when {
            after.isCheckmate() -> when (moveClass) {
                MoveClass.BRILLIANT -> "Brilliant Checkmate!" to
                    "$sanPlayed sacrifices material to deliver checkmate!${motifText?.let { " ($it)" } ?: ""}"
                MoveClass.GREAT -> "Checkmate!" to
                    "$sanPlayed finds the sole forced checkmate to finish the game!${motifText?.let { " ($it)" } ?: ""}"
                else -> "Checkmate!" to
                    "Checkmate! $sanPlayed cleanly finishes the game.${motifText?.let { " ($it)" } ?: ""}"
            }
            after.isStalemate() -> "Stalemate" to
                "$sanPlayed leaves the opponent with no legal moves — draw by stalemate."
            else -> when (moveClass) {
                MoveClass.BOOK -> "Book Move" to "$sanPlayed follows established opening theory."
                MoveClass.BRILLIANT -> "Brilliant Sacrifice!" to
                    "$sanPlayed offers material with deep tactical compensation${motifText?.let { " ($it)" } ?: ""} — the only move keeping the edge."
                MoveClass.GREAT -> "Great Move!" to
                    "$sanPlayed is the only critical move here${motifText?.let { ", using a $it motif" } ?: ""}."
                MoveClass.BEST -> "Best Move" to
                    "$sanPlayed is the engine's top choice${motifText?.let { " ($it)" } ?: ""}."
                MoveClass.EXCELLENT -> "Excellent" to
                    "$sanPlayed keeps nearly the full evaluation."
                MoveClass.GOOD -> "Good Move" to
                    "$sanPlayed is solid, though $sanBest scored slightly higher."
                MoveClass.INACCURACY -> "Inaccuracy" to
                    "$sanPlayed slips slightly. $sanBest was stronger${motifText?.let { " ($it)" } ?: ""}.$pvHint"
                MoveClass.MISTAKE -> "Mistake" to
                    "$sanPlayed loses noticeable advantage${motifText?.let { " due to $it" } ?: ""}. Prefer $sanBest.$pvHint"
                MoveClass.BLUNDER -> "Blunder" to
                    "$sanPlayed drops decisive material or allows mate${motifText?.let { " ($it)" } ?: ""}. $sanBest was needed.$pvHint"
                MoveClass.MISS -> "Missed Chance" to
                    "Your opponent slipped, and $sanPlayed missed the punishment. $sanBest seized the opportunity${motifText?.let { " ($it)" } ?: ""}.$pvHint"
            }
        }

        return CoachInsight(motifs.toList(), headline, explanation)
    }

    private fun isBackRankPattern(after: ChessPosition, us: Color, them: Color): Boolean {
        val enemyKing = after.kingSquare(them)
        if (enemyKing == Squares.NONE) return false
        val backRank = if (them == Color.BLACK) 7 else 0
        if (Squares.rankOf(enemyKing) != backRank) return false
        if (!after.inCheck(them)) return false
        val escapeRank = if (them == Color.BLACK) 6 else 1
        val kf = Squares.fileOf(enemyKing)
        var blockedEscapes = 0
        for (df in -1..1) {
            val nf = kf + df
            if (nf in 0..7) {
                val p = after.pieceAt(Squares.of(nf, escapeRank))
                if (p != null && p.color == them && p.type == PieceType.PAWN) blockedEscapes++
            }
        }
        return blockedEscapes >= 2 && after.attackersTo(enemyKing, us).any {
            val pt = after.pieceAt(it)?.type
            (pt == PieceType.ROOK || pt == PieceType.QUEEN) && Squares.rankOf(it) == backRank
        }
    }

    private fun isDiscoveredCheck(
        before: ChessPosition,
        after: ChessPosition,
        move: ChessMove,
        us: Color,
        them: Color
    ): Boolean {
        val ek = after.kingSquare(them)
        if (ek == Squares.NONE || !after.inCheck(them)) return false
        val checkers = after.attackersTo(ek, us)
        return checkers.any { it != move.to } && !before.inCheck(them)
    }

    private fun isDiscoveredAttack(
        before: ChessPosition,
        after: ChessPosition,
        move: ChessMove,
        us: Color,
        them: Color
    ): Boolean {
        for (sq in 0..63) {
            val target = after.pieceAt(sq) ?: continue
            if (target.color != them || target.type == PieceType.PAWN || target.type == PieceType.KING) continue
            val beforeAtt = before.attackersTo(sq, us)
            val afterAtt = after.attackersTo(sq, us)
            if (afterAtt.any { it != move.to && it !in beforeAtt }) return true
        }
        return false
    }

    private fun isFork(after: ChessPosition, fromSq: Int, us: Color, them: Color): Boolean {
        var valuableTargets = 0
        for (sq in 0..63) {
            val p = after.pieceAt(sq) ?: continue
            if (p.color != them || p.type == PieceType.PAWN) continue
            val attackers = after.attackersTo(sq, us)
            if (fromSq !in attackers) continue
            val isMajorOrKing = p.type == PieceType.KING || p.type == PieceType.QUEEN || p.type == PieceType.ROOK
            val undefended = after.attackersTo(sq, them).isEmpty()
            if (isMajorOrKing || undefended) valuableTargets++
        }
        return valuableTargets >= 2
    }

    private fun detectPinOrSkewer(after: ChessPosition, sliderSq: Int, us: Color, them: Color): TacticalMotif? {
        val slider = after.pieceAt(sliderSq) ?: return null
        val sf = Squares.fileOf(sliderSq)
        val sr = Squares.rankOf(sliderSq)
        val dirs = when (slider.type) {
            PieceType.BISHOP -> listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
            PieceType.ROOK -> listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
            else -> listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1, 1 to 0, -1 to 0, 0 to 1, 0 to -1)
        }
        for ((df, dr) in dirs) {
            var f = sf + df
            var r = sr + dr
            var first: PieceType? = null
            while (Squares.isValid(f, r)) {
                val p = after.pieceAt(Squares.of(f, r))
                if (p != null) {
                    if (p.color != them) break
                    if (first == null) {
                        first = p.type
                    } else {
                        if (p.type == PieceType.KING || p.type.seeValue > first.seeValue + 150) {
                            return TacticalMotif.PIN
                        }
                        if (first == PieceType.KING || first.seeValue > p.type.seeValue + 150) {
                            return TacticalMotif.SKEWER
                        }
                        break
                    }
                }
                f += df
                r += dr
            }
        }
        return null
    }

    private fun hasHangingPiece(pos: ChessPosition, victimColor: Color, attackerColor: Color): Boolean {
        for (sq in 0..63) {
            val p = pos.pieceAt(sq) ?: continue
            if (p.color != victimColor || p.type == PieceType.PAWN || p.type == PieceType.KING) continue
            if (pos.attackersTo(sq, attackerColor).isNotEmpty() && pos.attackersTo(sq, victimColor).isEmpty()) {
                return true
            }
        }
        return false
    }

    private fun isPassedPawn(pos: ChessPosition, sq: Int, color: Color): Boolean {
        val f = Squares.fileOf(sq)
        val r = Squares.rankOf(sq)
        val relRank = if (color == Color.WHITE) r else 7 - r
        if (relRank < 4) return false
        val range = if (color == Color.WHITE) (r + 1)..7 else 0 until r
        for (nr in range) {
            for (nf in (f - 1).coerceAtLeast(0)..(f + 1).coerceAtMost(7)) {
                val p = pos.pieceAt(Squares.of(nf, nr))
                if (p != null && p.color == color.opposite() && p.type == PieceType.PAWN) return false
            }
        }
        return true
    }

    private fun hasTrappedPiece(pos: ChessPosition, victimColor: Color, attackerColor: Color): Boolean {
        if (pos.sideToMove != victimColor) return false
        val legalByFrom = pos.generateLegalMoves().groupBy { it.from }
        for (sq in 0..63) {
            val p = pos.pieceAt(sq) ?: continue
            if (p.color != victimColor || p.type == PieceType.PAWN || p.type == PieceType.KING) continue
            if (pos.attackersTo(sq, attackerColor).isEmpty()) continue
            val escapes = legalByFrom[sq].orEmpty().filter { pos.see(it) >= -50 }
            if (escapes.isEmpty()) return true
        }
        return false
    }

    private fun isKingExposed(pos: ChessPosition, us: Color, them: Color): Boolean {
        val ksq = pos.kingSquare(us)
        if (ksq == Squares.NONE) return false
        val kf = Squares.fileOf(ksq)
        val kr = Squares.rankOf(ksq)
        var enemyPressure = 0
        for (df in -1..1) {
            for (dr in -1..1) {
                if (df == 0 && dr == 0) continue
                val nf = kf + df
                val nr = kr + dr
                if (Squares.isValid(nf, nr) && pos.isSquareAttacked(Squares.of(nf, nr), them)) {
                    enemyPressure++
                }
            }
        }
        return enemyPressure >= 3 && (pos.nonPawnMaterial(them) >= 1200)
    }
}
