package com.archon.chess.analysis

import com.archon.chess.engine.EvalScore
import kotlin.math.exp

/**
 * Expected Points (win probability) model from the mover's perspective:
 *     EP(cp) = 1 / (1 + exp(-0.00368208 * cp))
 *     winPct = 50 + 50 * (2 * EP(cp) - 1) = 100 * EP(cp)
 * Forced mates (and delivered checkmate `mateInMoves == 0`) map strictly
 * monotonically outside all finite centipawn evaluations.
 */
object ExpectedPoints {
    private const val K = 0.00368208

    fun fromCentipawns(cp: Int): Double = 1.0 / (1.0 + exp(-K * cp.coerceIn(-4000, 4000)))

    fun fromScore(score: EvalScore): Double {
        if (score.isMate) {
            return when {
                score.mateInMoves == 0 -> if (score.cp >= 0) 1.0 else 0.0
                score.mateInMoves > 0 ->
                    (0.999999 - (score.mateInMoves.coerceAtLeast(1) - 1) * 1e-6).coerceAtLeast(0.999900)
                else -> {
                    val dist = (-score.mateInMoves).coerceAtLeast(1)
                    (0.000001 + (dist - 1) * 1e-6).coerceAtMost(0.000100)
                }
            }
        }
        return fromCentipawns(score.cp)
    }

    fun winPercent(score: EvalScore): Double {
        val ep = fromScore(score)
        return (50.0 + 50.0 * (2.0 * ep - 1.0)).coerceIn(0.0, 100.0)
    }

    /** Positive EP loss experienced by the mover when moving from [bestEval] to [playedEval]. */
    fun epLoss(bestEval: EvalScore, playedEval: EvalScore): Double =
        (fromScore(bestEval) - fromScore(playedEval)).coerceIn(0.0, 1.0)

    /** True if [played] either allowed a forced mate against mover or blew a forced mate for mover. */
    fun isMateBlunder(best: EvalScore, played: EvalScore): Boolean {
        // Delivering checkmate is NEVER a blunder.
        if (played.isMate && played.mateInMoves == 0 && played.cp >= 0) return false
        val bestWinningMate = best.isMate && (best.mateInMoves > 0 || (best.mateInMoves == 0 && best.cp > 0))
        val bestLosingMate = best.isMate && (best.mateInMoves < 0 || (best.mateInMoves == 0 && best.cp < 0))
        val playedWinningMate = played.isMate && (played.mateInMoves > 0 || (played.mateInMoves == 0 && played.cp > 0))
        val playedLosingMate = played.isMate && (played.mateInMoves < 0 || (played.mateInMoves == 0 && played.cp < 0))
        val allowedMate = playedLosingMate && !bestLosingMate
        val blewMate = bestWinningMate && !playedWinningMate && fromScore(played) < 0.85
        return allowedMate || blewMate
    }
}
