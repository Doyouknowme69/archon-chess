package com.archon.chess.analysis

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.PieceType

enum class MoveClass(
    val displayName: String,
    val glyph: String,
    val colorHex: Long
) {
    BOOK("Book", "B", 0xFFD7A86E),
    BRILLIANT("Brilliant", "!!", 0xFF26C6DA),
    GREAT("Great", "!", 0xFF5C9DF5),
    BEST("Best", "★", 0xFF66BB6A),
    EXCELLENT("Excellent", "✓", 0xFF81C784),
    GOOD("Good", "○", 0xFFA5D6A7),
    INACCURACY("Inaccuracy", "?!", 0xFFFBC02D),
    MISTAKE("Mistake", "?", 0xFFFF9800),
    BLUNDER("Blunder", "??", 0xFFEF5350),
    MISS("Miss", "✕", 0xFFE57373)
}

data class ClassificationInput(
    val positionBefore: ChessPosition,
    val playedMove: ChessMove,
    val bestMoveUci: String,
    val bestEval: EvalScore,
    val secondEval: EvalScore?,
    val playedEval: EvalScore,
    val isBookMove: Boolean,
    val priorOpponentEpLoss: Double
)

data class ClassificationResult(
    val moveClass: MoveClass,
    val epBefore: Double,
    val epAfter: Double,
    val epLoss: Double,
    val isSacrifice: Boolean,
    val isUniqueBest: Boolean
)

/**
 * Strict Chess.com-grade move classification powered by MultiPV 3 evaluations
 * and smooth Win-Probability loss (never raw centipawn subtraction).
 */
object MoveClassifier {

    fun classify(input: ClassificationInput): ClassificationResult {
        val posAfter = input.positionBefore.makeMoveCopy(input.playedMove)
        val deliversCheckmate = posAfter.isCheckmate()

        val epBest = ExpectedPoints.fromScore(input.bestEval)
        val epPlayed = if (deliversCheckmate) 1.0 else ExpectedPoints.fromScore(input.playedEval)
        val epLoss = if (deliversCheckmate) 0.0 else (epBest - epPlayed).coerceIn(0.0, 1.0)
        val epGap = if (input.secondEval != null) {
            (epBest - ExpectedPoints.fromScore(input.secondEval)).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val isPlayedBestMove = input.playedMove.toUci() == input.bestMoveUci
        val isSac = isGenuineNonPawnSacrifice(input.positionBefore, input.playedMove)

        // 1. Delivering checkmate can NEVER be an Inaccuracy, Mistake, Miss, or Blunder.
        if (deliversCheckmate) {
            val mateClass = when {
                isSac && epBest < 0.85 && input.secondEval != null && epGap >= 0.08 -> MoveClass.BRILLIANT
                input.secondEval != null && epGap >= 0.12 -> MoveClass.GREAT
                else -> MoveClass.BEST
            }
            return ClassificationResult(
                moveClass = mateClass,
                epBefore = epBest,
                epAfter = 1.0,
                epLoss = 0.0,
                isSacrifice = isSac,
                isUniqueBest = (input.secondEval != null && epGap >= 0.08)
            )
        }

        // 2. Opening book theory is never penalized.
        if (input.isBookMove) {
            return ClassificationResult(
                moveClass = MoveClass.BOOK,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = false,
                isUniqueBest = false
            )
        }

        // 3. Brilliant (!!): ALL 4 criteria mandatory.
        val isBrilliant =
            (isPlayedBestMove || epLoss <= 0.02) &&
                isSac &&
                epBest < 0.85 &&
                input.secondEval != null &&
                epGap >= 0.08

        if (isBrilliant) {
            return ClassificationResult(
                moveClass = MoveClass.BRILLIANT,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = true,
                isUniqueBest = true
            )
        }

        // 4. Great (!): Non-sacrifice uniquely critical best move or save.
        val isGreat = !isSac && input.secondEval != null && epGap >= 0.12 && (isPlayedBestMove || epLoss <= 0.02)
        if (isGreat) {
            return ClassificationResult(
                moveClass = MoveClass.GREAT,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = false,
                isUniqueBest = true
            )
        }

        // 5. Best-Move Guard: if user played the engine's exact #1 move, NEVER mark worse than BEST,
        //    even if search-depth noise fluctuated between consecutive plies.
        if (isPlayedBestMove) {
            return ClassificationResult(
                moveClass = MoveClass.BEST,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss.coerceAtMost(0.015),
                isSacrifice = isSac,
                isUniqueBest = false
            )
        }

        val winPctLoss = epLoss * 100.0

        // 6. Miss (✕): Opponent previously erred (>= 14% win chance) and player failed to punish (>= 10% loss).
        if (input.priorOpponentEpLoss >= 0.14 && winPctLoss >= 10.0) {
            return ClassificationResult(
                moveClass = MoveClass.MISS,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = isSac,
                isUniqueBest = false
            )
        }

        // 7. Mate blunder overrides small numeric differences (never fires on played checkmate or #1 move).
        if (ExpectedPoints.isMateBlunder(input.bestEval, input.playedEval)) {
            return ClassificationResult(
                moveClass = MoveClass.BLUNDER,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = isSac,
                isUniqueBest = false
            )
        }

        // 8. Smooth win-probability thresholds:
        //    < 1.5% -> Best | <= 3% -> Excellent | < 5% -> Good | >= 5% -> Inaccuracy
        //    >= 10% -> Mistake | >= 18% -> Blunder
        val moveClass = when {
            winPctLoss <= 1.5 -> MoveClass.BEST
            winPctLoss <= 3.0 -> MoveClass.EXCELLENT
            winPctLoss < 5.0 -> MoveClass.GOOD
            winPctLoss < 10.0 -> MoveClass.INACCURACY
            winPctLoss < 18.0 -> MoveClass.MISTAKE
            else -> MoveClass.BLUNDER
        }

        return ClassificationResult(
            moveClass = moveClass,
            epBefore = epBest,
            epAfter = epPlayed,
            epLoss = epLoss,
            isSacrifice = isSac,
            isUniqueBest = false
        )
    }

    /**
     * Checks whether [move] genuinely sacrifices or leaves a non-pawn piece tactically en prise
     * via direct SEE + material-delta verification on the resulting board.
     */
    fun isGenuineNonPawnSacrifice(posBefore: ChessPosition, move: ChessMove): Boolean {
        val movedPiece = posBefore.pieceAt(move.from) ?: return false
        val us = movedPiece.color
        val them = us.opposite()

        if (movedPiece.type != PieceType.PAWN && movedPiece.type != PieceType.KING) {
            if (posBefore.see(move) <= -150) {
                return true
            }
        }

        val after = posBefore.makeMoveCopy(move)
        val afterMaterial = after.totalMaterial(us) - after.totalMaterial(them)
        val beforeMaterial = posBefore.totalMaterial(us) - posBefore.totalMaterial(them)
        if (afterMaterial < beforeMaterial - 150) {
            return movedPiece.type != PieceType.PAWN
        }

        for (sq in 0..63) {
            val piece = after.pieceAt(sq) ?: continue
            if (piece.color != us || piece.type == PieceType.PAWN || piece.type == PieceType.KING) continue
            val enemyAttackers = after.attackersTo(sq, them)
            if (enemyAttackers.isEmpty()) continue
            val maxGain = after.generateLegalMoves()
                .filter { it.to == sq && it.isCapture }
                .maxOfOrNull { after.see(it) } ?: 0
            if (maxGain >= 160) {
                return true
            }
        }
        return false
    }
}
