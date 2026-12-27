package com.archon.chess.analysis

import com.archon.chess.engine.EvalScore
import kotlin.math.exp

/**
 * Expected Points (win probability) model from the mover's perspective:
 *     EP(cp) = 1 / (1 + exp(-0.00368208 * cp))
 * Forced mates map strictly monotonically outside all finite centipawn evaluations.
 */
object ExpectedPoints {
    private const val K = 0.00368208

    fun fromCentipawns(cp: Int): Double = 1.0 / (1.0 + exp(-K * cp.coerceIn(-4000, 4000)))

    fun fromScore(score: EvalScore): Double {
        if (score.isMate) {
            return if (score.mateInMoves > 0) {
                // M1 (0.999999) > M2 (0.999998) > ... >= 0.999900 > EP(+2400)
                (0.999999 - (score.mateInMoves.coerceAtLeast(1) - 1) * 1e-6).coerceAtLeast(0.999900)
            } else {
                val dist = (-score.mateInMoves).coerceAtLeast(1)
                (0.000001 + (dist - 1) * 1e-6).coerceAtMost(0.000100)
            }
        }
        return fromCentipawns(score.cp)
    }

    /** Positive EP loss experienced by the mover when moving from [bestEval] to [afterEval]. */
    fun epLoss(bestEval: EvalScore, playedEval: EvalScore): Double =
        (fromScore(bestEval) - fromScore(playedEval)).coerceIn(0.0, 1.0)

    /** True if [played] either allowed a forced mate against mover or blew a forced mate for mover. */
    fun isMateBlunder(best: EvalScore, played: EvalScore): Boolean {
        val allowedMate = played.isMate && played.mateInMoves < 0 && !(best.isMate && best.mateInMoves < 0)
        val blewMate = best.isMate && best.mateInMoves > 0 && !played.isMate && fromScore(played) < 0.85
        return allowedMate || blewMate
    }
}
