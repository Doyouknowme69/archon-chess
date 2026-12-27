package com.archon.chess.openings

import com.archon.chess.analysis.EcoCategory
import com.archon.chess.analysis.EcoEntry
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.TacticalMotifDetector
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares

/**
 * Generates crisp, genuine move-by-move coaching notes for any entry in the
 * 3,865-line World Opening Encyclopedia using [ChessPosition] geometry and
 * [TacticalMotifDetector] (center control, development, castling, captures,
 * checks, gambit sacrifices, and tactical motifs).
 */
object OpeningMoveExplainer {

    private val CENTER_SQUARES = setOf("d4", "e4", "d5", "e5")
    private val EXTENDED_CENTER = setOf("c4", "f4", "c5", "f5", "c3", "d3", "e3", "f3", "c6", "d6", "e6", "f6")

    fun toPlayableCourse(entry: EcoEntry): OpeningCourse {
        val mappedCat = when (entry.category) {
            EcoCategory.GAMBIT -> OpeningCategory.GAMBIT
            EcoCategory.TRAP -> OpeningCategory.TRAP
            else -> OpeningCategory.OPENING
        }
        val accent = when (mappedCat) {
            OpeningCategory.OPENING -> 0xFFE6B85C
            OpeningCategory.GAMBIT -> 0xFFE5935F
            OpeningCategory.TRAP -> 0xFF38C985
        }
        var pos = ChessPosition.startpos()
        val steps = ArrayList<OpeningStep>(entry.movesUci.size)
        for ((idx, uci) in entry.movesUci.withIndex()) {
            val mv = pos.parseUci(uci) ?: break
            val san = pos.toSan(mv)
            val note = explainMove(pos, uci, san, idx, entry.category == EcoCategory.GAMBIT)
            steps.add(OpeningStep(mv.toUci(), note))
            pos = pos.makeMoveCopy(mv)
        }
        val safeId = "eco_${entry.eco}_${entry.movesUci.joinToString("").hashCode().toUInt()}"
        val diff = when {
            steps.size <= 6 -> "Beginner"
            steps.size <= 12 -> "Club"
            else -> "Master"
        }
        return OpeningCourse(
            id = safeId,
            title = entry.name,
            eco = entry.eco,
            side = entry.side,
            category = mappedCat,
            difficulty = diff,
            tagline = "${entry.eco} • ${entry.category.label} (${steps.size} plies) — World Encyclopedia.",
            accentHex = accent,
            lines = listOf(
                OpeningLine(
                    id = "${safeId}_line",
                    title = "Encyclopedia Line",
                    summary = "${entry.name} (${entry.eco}).",
                    steps = steps
                )
            ),
            isViral = false
        )
    }

    fun explainMove(
        before: ChessPosition,
        uci: String,
        san: String,
        ply: Int,
        isGambitLine: Boolean
    ): String {
        val mv = before.parseUci(uci) ?: return "Theory move $san."
        val piece = before.pieceAt(mv.from) ?: return "Theory move $san."
        val after = before.makeMoveCopy(mv)
        val destName = Squares.name(mv.to)
        val isCheck = after.inCheck()

        if (after.isCheckmate()) return "$san# delivers checkmate!"
        if (mv.isCastle) {
            return if (san.startsWith("O-O-O")) "$san castles queenside, activating the rook to d1/d8."
            else "$san secures the king and connects the rooks early."
        }
        if (isCheck) {
            return "$san gives check, seizing immediate forcing initiative."
        }
        if (mv.isCapture) {
            val victim = before.pieceAt(mv.to)?.type ?: if (mv.isEnPassant) PieceType.PAWN else null
            return if (victim == PieceType.PAWN && isGambitLine && ply in 2..10) {
                "$san captures the pawn in this sharp gambit — open lines and tempo matter most."
            } else if (victim != null && victim != PieceType.PAWN) {
                "$san trades off the ${victim.name.lowercase()} on $destName to reshape the position."
            } else {
                "$san captures on $destName, opening files and changing the central pawn tension."
            }
        }
        val insight = TacticalMotifDetector.detect(before, mv, mv.toUci(), MoveClass.GOOD, listOf(mv.toUci()))
        val tacticalTag = insight.motifs.firstOrNull()?.label
        if (piece.type == PieceType.PAWN) {
            return when {
                destName in CENTER_SQUARES -> "$san stakes an immediate claim in the classical center."
                destName in EXTENDED_CENTER -> "$san supports central control and opens piece lines."
                isGambitLine && ply in 2..8 -> "$san pushes dynamically to stir gambit tension."
                else -> "$san prepares wing space or a fianchetto structure on $destName."
            }
        }
        val baseDev = when (piece.type) {
            PieceType.KNIGHT -> "$san develops the knight toward active central squares."
            PieceType.BISHOP -> "$san activates the bishop along the diagonal through $destName."
            PieceType.QUEEN -> "$san brings the queen to $destName to support key threats."
            PieceType.ROOK -> "$san activates the rook onto a useful file."
            PieceType.KING -> "$san repositions the king safely."
            PieceType.PAWN -> "$san advances."
        }
        return if (tacticalTag != null && tacticalTag != "King Safety") "$baseDev ($tacticalTag)" else baseDev
    }
}
