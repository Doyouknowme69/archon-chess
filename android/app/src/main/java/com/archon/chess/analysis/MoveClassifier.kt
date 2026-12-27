package com.archon.chess.analysis

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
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
 * Strict Chess.com-grade move classification powered by MultiPV 3 evaluations.
 */
object MoveClassifier {

    fun classify(input: ClassificationInput): ClassificationResult {
        val epBest = ExpectedPoints.fromScore(input.bestEval)
        val epPlayed = ExpectedPoints.fromScore(input.playedEval)
        val epLoss = (epBest - epPlayed).coerceIn(0.0, 1.0)
        val epGap = if (input.secondEval != null) {
            (epBest - ExpectedPoints.fromScore(input.secondEval)).coerceAtLeast(0.0)
        } else {
            0.0
        }
        val isPlayedBestMove = input.playedMove.toUci() == input.bestMoveUci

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

        val isSac = isGenuineNonPawnSacrifice(input.positionBefore, input.playedMove)

        // Brilliant (!!): ALL 4 criteria mandatory.
        val isBrilliant =
            epLoss <= 0.02 &&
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

        // Great (!): Non-sacrifice uniquely critical best move or save.
        val isGreat = !isSac && input.secondEval != null && epGap >= 0.12 && epLoss <= 0.02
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

        // Miss (✕): Opponent just blundered/erred (>= 0.14 EP) and player failed to punish (>= 0.10 EP loss).
        if (input.priorOpponentEpLoss >= 0.14 && epLoss >= 0.10) {
            return ClassificationResult(
                moveClass = MoveClass.MISS,
                epBefore = epBest,
                epAfter = epPlayed,
                epLoss = epLoss,
                isSacrifice = isSac,
                isUniqueBest = false
            )
        }

        // Mate blunder overrides small numeric differences.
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

        val moveClass = when {
            isPlayedBestMove || epLoss <= 0.015 -> MoveClass.BEST
            epLoss <= 0.04 -> MoveClass.EXCELLENT
            epLoss <= 0.08 -> MoveClass.GOOD
            epLoss <= 0.14 -> MoveClass.INACCURACY
            epLoss <= 0.24 -> MoveClass.MISTAKE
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

        // 1. Direct sacrifice: moving a non-pawn piece onto an attacked/over-defended square where SEE <= -150
        //    (covers exchange sacrifices like R for B/N as well as full minor/queen sacrifices).
        if (movedPiece.type != PieceType.PAWN && movedPiece.type != PieceType.KING) {
            if (posBefore.see(move) <= -150) {
                return true
            }
        }

        // 2. Indirect / passive sacrifice: move leaves a friendly non-pawn piece hanging
        //    to a profitable opponent capture (opponent SEE >= +160).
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
