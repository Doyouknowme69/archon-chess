package com.archon.chess.coach

import androidx.compose.runtime.Immutable
import com.archon.chess.analysis.ExpectedPoints
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.TacticalMotif
import com.archon.chess.analysis.TacticalMotifDetector
import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EvalScore

@Immutable
data class CoachPersona(
    val id: String,
    val name: String,
    val title: String,
    val specialty: String,
    val tagline: String,
    val accentHex: Long
)

val COACH_PERSONAS = listOf(
    CoachPersona(
        id = "levy",
        name = "Coach Levy",
        title = "Practical Attacks",
        specialty = "Tactical Vision",
        tagline = "Checks, captures, attacks — crisp, memorable habits.",
        accentHex = 0xFFE6B85C
    ),
    CoachPersona(
        id = "danny",
        name = "Coach Danny",
        title = "Club Fundamentals",
        specialty = "Piece Activity",
        tagline = "Warm, encouraging guidance on structure & coordination.",
        accentHex = 0xFF38C985
    ),
    CoachPersona(
        id = "magnus",
        name = "Coach Magnus",
        title = "Endgame Mastery",
        specialty = "Positional Squeeze",
        tagline = "Calm, surgical clarity on improving your worst piece.",
        accentHex = 0xFFE6B85C
    ),
    CoachPersona(
        id = "judit",
        name = "Coach Judit",
        title = "Fearless Initiative",
        specialty = "King Hunts",
        tagline = "Bold piece coordination and unrelenting attack plans.",
        accentHex = 0xFF10B981
    ),
    CoachPersona(
        id = "vishy",
        name = "Coach Vishy",
        title = "Fast Calculation",
        specialty = "Classical Structure",
        tagline = "Clean, energetic intuition for sharp central battles.",
        accentHex = 0xFF7CA7E8
    ),
    CoachPersona(
        id = "archon",
        name = "Coach ARCHON",
        title = "Concrete Lines",
        specialty = "Engine Precision",
        tagline = "Objective neural evaluation and exact forcing variations.",
        accentHex = 0xFFE6B85C
    )
)

@Immutable
data class CoachMoveFeedback(
    val san: String,
    val moveClass: MoveClass,
    val epLoss: Double,
    val message: String,
    val bestMoveUci: String?,
    val bestMoveSan: String?,
    val motif: TacticalMotif?,
    val shouldPauseForRetry: Boolean,
    val preMoveFen: String
)

@Immutable
data class CoachPlanAdvice(
    val threatFromSq: Int?,
    val threatToSq: Int?,
    val planFromSq: Int?,
    val planToSq: Int?,
    val explanation: String
)

@Immutable
data class CoachSessionState(
    val selectedCoach: CoachPersona = COACH_PERSONAS.first(),
    val opponentElo: Int = 1300,
    val playerColor: Color = Color.WHITE,
    val gameActive: Boolean = false,
    val engineThinking: Boolean = false,
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val flipped: Boolean = false,
    val gameResult: String? = null,
    val resultReason: String? = null,
    val lastFeedback: CoachMoveFeedback? = null,
    val feedbackKey: Int = 0,
    val blunderPausePending: Boolean = false,
    val pendingRetryFen: String? = null,
    val planAdvice: CoachPlanAdvice? = null,
    val blunderCount: Int = 0,
    val greatCount: Int = 0
)

/**
 * Pure domain logic for Play With Coach: live move grading, blunder pause triggers,
 * persona-voiced explanations, and "Ask Coach" threat/plan radar.
 */
object CoachModeEngine {

    fun shouldPauseForRetry(moveClass: MoveClass): Boolean =
        moveClass == MoveClass.MISTAKE || moveClass == MoveClass.BLUNDER

    fun evaluateHumanMove(
        coach: CoachPersona,
        before: ChessPosition,
        played: ChessMove,
        evalBeforeMover: EvalScore,
        evalAfterMover: EvalScore,
        bestMoveUci: String?,
        secondBestEvalMover: EvalScore? = null
    ): CoachMoveFeedback {
        val epBefore = ExpectedPoints.fromScore(evalBeforeMover)
        val epAfter = ExpectedPoints.fromScore(evalAfterMover)
        val epLoss = (epBefore - epAfter).coerceAtLeast(0.0)
        val gap = if (secondBestEvalMover != null) {
            (epBefore - ExpectedPoints.fromScore(secondBestEvalMover)).coerceAtLeast(0.0)
        } else 0.0

        val isTop = bestMoveUci != null && played.toUci() == bestMoveUci
        val moveClass = when {
            isTop && gap >= 0.12 -> MoveClass.GREAT
            isTop || epLoss <= 0.015 -> MoveClass.BEST
            epLoss <= 0.045 -> MoveClass.EXCELLENT
            epLoss <= 0.085 -> MoveClass.GOOD
            epLoss <= 0.14 -> MoveClass.INACCURACY
            epLoss <= 0.24 -> MoveClass.MISTAKE
            else -> MoveClass.BLUNDER
        }

        val san = before.toSan(played)
        val bestMv = bestMoveUci?.let { before.parseUci(it) }
        val bestSan = bestMv?.let { before.toSan(it) }
        val insight = TacticalMotifDetector.detect(
            before = before,
            played = played,
            bestMoveUci = bestMoveUci ?: played.toUci(),
            moveClass = moveClass,
            bestPvUci = listOfNotNull(bestMoveUci)
        )
        val primaryMotif = insight.motifs.firstOrNull()
        val msg = voiceMessage(coach.id, san, bestSan, moveClass, primaryMotif)

        return CoachMoveFeedback(
            san = san,
            moveClass = moveClass,
            epLoss = epLoss,
            message = msg,
            bestMoveUci = bestMoveUci,
            bestMoveSan = bestSan,
            motif = primaryMotif,
            shouldPauseForRetry = shouldPauseForRetry(moveClass),
            preMoveFen = before.toFen()
        )
    }

    fun buildAskCoachAdvice(
        coach: CoachPersona,
        position: ChessPosition,
        bestMoveUci: String?,
        oppThreatUci: String?
    ): CoachPlanAdvice {
        val planMv = bestMoveUci?.let { position.parseUci(it) }
        val planSan = planMv?.let { position.toSan(it) } ?: "improve your worst piece"
        val flippedPos = position.toFen().split(' ').let { parts ->
            if (parts.size >= 2) {
                val swapped = parts.toMutableList()
                swapped[1] = if (position.sideToMove == Color.WHITE) "b" else "w"
                if (swapped.size >= 4) swapped[3] = "-"
                ChessPosition.fromFen(swapped.joinToString(" "))
            } else null
        }
        val threatMv = if (oppThreatUci != null && flippedPos != null) flippedPos.parseUci(oppThreatUci) else null
        val threatSan = if (threatMv != null && flippedPos != null) flippedPos.toSan(threatMv) else null

        val prefix = when (coach.id) {
            "levy" -> "Quick scan:"
            "danny" -> "Here's the game plan:"
            "magnus" -> "Look simply:"
            "judit" -> "Play actively:"
            "vishy" -> "Calculate cleanly:"
            else -> "Engine plan:"
        }

        val text = buildString {
            append(prefix).append(' ')
            if (threatSan != null) {
                append("watch out for opponent's threat ($threatSan, red arrow). ")
            }
            append("Consider $planSan (gold arrow) to maximize piece activity.")
        }

        return CoachPlanAdvice(
            threatFromSq = threatMv?.from,
            threatToSq = threatMv?.to,
            planFromSq = planMv?.from,
            planToSq = planMv?.to,
            explanation = text
        )
    }

    private fun voiceMessage(
        coachId: String,
        san: String,
        bestSan: String?,
        mc: MoveClass,
        motif: TacticalMotif?
    ): String {
        val alt = bestSan?.takeIf { it != san } ?: "a quieter move"
        val motifNote = motif?.let { " (${it.label})" } ?: ""
        return when (mc) {
            MoveClass.BRILLIANT -> when (coachId) {
                "levy" -> "UNREAL! $san is a brilliant sacrifice$motifNote!"
                "judit" -> "Fearless! $san breaks the position wide open$motifNote."
                else -> "Brilliant move! $san delivers deep compensation$motifNote."
            }
            MoveClass.GREAT -> when (coachId) {
                "magnus" -> "Precise. $san was the only critical move here."
                "levy" -> "Clutch find! $san keeps you right in control$motifNote."
                else -> "Great move! $san is the standout resource$motifNote."
            }
            MoveClass.BEST, MoveClass.EXCELLENT -> when (coachId) {
                "danny" -> "Love $san — keeps every piece working together!"
                "magnus" -> "Clean, harmonious play with $san."
                "vishy" -> "Sharp and exact — $san hits the mark."
                "levy" -> "$san is textbook. Checks, captures, attacks covered."
                "judit" -> "$san keeps great forward pressure!"
                else -> "Top choice — $san preserves the full evaluation."
            }
            MoveClass.GOOD, MoveClass.BOOK -> when (coachId) {
                "danny" -> "Solid move ($san). Next, glance at your least active piece."
                else -> "$san works fine; $alt was marginally sharper."
            }
            MoveClass.INACCURACY -> when (coachId) {
                "levy" -> "$san slips a bit. Take a peek at $alt$motifNote."
                "magnus" -> "Small concession with $san. $alt kept better harmony."
                else -> "Inaccuracy: $san gives back a little edge. Prefer $alt$motifNote."
            }
            MoveClass.MISTAKE -> when (coachId) {
                "levy" -> "Hold on! $san drops real advantage$motifNote — try $alt?"
                "danny" -> "Good learning moment! $san slips$motifNote. Want to retry?"
                "judit" -> "Careful — $san hands over the initiative. Retry with $alt?"
                else -> "Mistake: $san loses ground$motifNote. Better was $alt."
            }
            MoveClass.BLUNDER -> when (coachId) {
                "levy" -> "Stop the clocks! $san drops big material$motifNote. Take it back!"
                "danny" -> "No worries — $san ran into a tactic$motifNote. Hit Retry!"
                "magnus" -> "Serious blunder ($san)$motifNote. Pause and find the defense."
                else -> "Blunder! $san gives away the game$motifNote. $alt was required."
            }
            MoveClass.MISS -> "Missed tactical chance with $san — $alt punished the mistake."
        }
    }
}
