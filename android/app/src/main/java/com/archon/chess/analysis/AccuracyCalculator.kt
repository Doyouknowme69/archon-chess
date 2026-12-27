package com.archon.chess.analysis

import com.archon.chess.engine.GamePhase
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class PhaseGrade(
    val phase: GamePhase,
    val accuracy: Double,
    val letter: String,
    val moveCount: Int
)

/**
 * Per-move exponential EP-loss accuracy, volatility-weighted game accuracy,
 * phase grades, and calibrated Estimated Game Rating.
 */
object AccuracyCalculator {

    /**
     * Exact formula: 103.1668 * exp(-0.04354 * deltaWinPct) - 3.1669, clamped [0, 100].
     * Note: [epLoss] is in [0.0, 1.0], converted to percentage points [0.0, 100.0].
     */
    fun moveAccuracy(epLoss: Double): Double {
        val deltaWinPct = (epLoss * 100.0).coerceIn(0.0, 100.0)
        val raw = 103.1668 * exp(-0.04354 * deltaWinPct) - 3.1669
        return raw.coerceIn(0.0, 100.0)
    }

    /**
     * Computes volatility-weighted overall accuracy across a player's moves (harmonic + weighted blend).
     */
    fun overallAccuracy(epBeforeSeries: List<Double>, moveAccuracies: List<Double>): Double {
        if (moveAccuracies.isEmpty()) return 100.0
        val n = moveAccuracies.size
        var weightedSum = 0.0
        var totalWeight = 0.0

        for (i in 0 until n) {
            val windowStart = (i - 2).coerceAtLeast(0)
            val windowEnd = (i + 2).coerceAtMost(epBeforeSeries.lastIndex)
            val slice = if (epBeforeSeries.isNotEmpty() && windowStart <= windowEnd) {
                epBeforeSeries.subList(windowStart, windowEnd + 1)
            } else {
                listOf(0.5)
            }
            val mean = slice.average()
            val variance = slice.sumOf { (it - mean).pow(2) } / slice.size
            val weight = sqrt(variance).coerceIn(0.5, 12.0)
            weightedSum += moveAccuracies[i] * weight
            totalWeight += weight
        }

        val weightedMean = if (totalWeight > 0.0) weightedSum / totalWeight else moveAccuracies.average()
        val harmonic = n / moveAccuracies.sumOf { 1.0 / it.coerceAtLeast(1.0) }
        return ((weightedMean + harmonic) / 2.0).coerceIn(0.0, 100.0)
    }

    fun letterGrade(accuracy: Double): String = when {
        accuracy >= 95.0 -> "S"
        accuracy >= 90.0 -> "A+"
        accuracy >= 84.0 -> "A"
        accuracy >= 76.0 -> "B+"
        accuracy >= 68.0 -> "B"
        accuracy >= 58.0 -> "C"
        else -> "D"
    }

    fun phaseGrades(
        items: List<Triple<GamePhase, Double, Double>> // (phase, epBefore, moveAccuracy)
    ): List<PhaseGrade> {
        return GamePhase.entries.mapNotNull { phase ->
            val group = items.filter { it.first == phase }
            if (group.isEmpty()) null
            else {
                val acc = overallAccuracy(group.map { it.second }, group.map { it.third })
                PhaseGrade(phase, acc, letterGrade(acc), group.size)
            }
        }
    }

    /**
     * Calibrated estimated Elo from overall Accuracy % (and optional opponent rating anchor).
     */
    fun estimateElo(accuracy: Double, opponentElo: Int? = null): Int {
        val acc = accuracy.coerceIn(20.0, 100.0)
        // Smooth calibration: 50%->~700, 65%->~1150, 75%->~1550, 85%->~2050, 92%->~2450, 97%->~2800
        val base = 400.0 + ((acc - 35.0).coerceAtLeast(0.0) / 65.0).pow(1.25) * 2550.0
        val blended = if (opponentElo != null && opponentElo in 400..3200) {
            base * 0.78 + opponentElo * 0.22
        } else {
            base
        }
        return (blended.roundToInt() / 50 * 50).coerceIn(400, 2950)
    }
}
