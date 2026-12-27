package com.archon.chess.openings

import com.archon.chess.analysis.EcoCategory
import com.archon.chess.analysis.EcoEntry
import com.archon.chess.analysis.EcoOpeningTrie
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.TacticalMotifDetector
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.Squares

/**
 * Generates crisp, genuine move-by-move coaching notes for any entry in the
 * 3,865-line World Opening Encyclopedia using [ChessPosition] geometry and
 * [TacticalMotifDetector]. When [trie] is provided, short entries are
 * automatically extended to deeper ECO sub-variations (up to 18 plies) AND
 * enriched with up to 4 "What if opponent plays...?" branch lines!
 */
object OpeningMoveExplainer {

    private val CENTER_SQUARES = setOf("d4", "e4", "d5", "e5")
    private val EXTENDED_CENTER = setOf("c4", "f4", "c5", "f5", "c3", "d3", "e3", "f3", "c6", "d6", "e6", "f6")

    fun toPlayableCourse(entry: EcoEntry, trie: EcoOpeningTrie? = null): OpeningCourse {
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

        val extended = trie?.findDeepestExtension(entry.movesUci, maxPlies = 18) ?: entry
        val lines = ArrayList<OpeningLine>(5)
        val safeId = "eco_${entry.eco}_${entry.movesUci.joinToString("").hashCode().toUInt()}"
        val isGambit = entry.category == EcoCategory.GAMBIT

        lines.add(
            buildOpeningLine(
                id = "${safeId}_main",
                title = if (extended.movesUci.size > entry.movesUci.size) "Main: ${extended.name}" else "Main Line",
                summary = "${extended.name} (${extended.eco}).",
                plan = "Continue developing harmoniously after ${extended.name}: secure your king, connect rooks, and challenge the center.",
                movesUci = extended.movesUci,
                isGambit = isGambit
            )
        )

        if (trie != null) {
            val nextEntries = trie.findNextBranches(entry.movesUci, maxBranches = 5)
            val seen = HashSet<String>()
            seen.add(extended.movesUci.joinToString(","))
            for ((idx, br) in nextEntries.withIndex()) {
                val brExt = trie.findDeepestExtension(br.movesUci, maxPlies = 18) ?: br
                val sig = brExt.movesUci.joinToString(",")
                if (!seen.add(sig)) continue
                val divergePly = entry.movesUci.size.coerceAtMost(brExt.movesUci.lastIndex)
                val divergeSan = sanAtPly(brExt.movesUci, divergePly)
                val oppLabel = if (entry.side == Color.WHITE) "Black" else "White"
                lines.add(
                    buildOpeningLine(
                        id = "${safeId}_br_$idx",
                        title = "If $oppLabel plays $divergeSan (${br.eco})",
                        summary = br.name,
                        plan = "React actively to ${br.name} ($divergeSan): complete development and exploit any loosened squares.",
                        movesUci = brExt.movesUci,
                        isGambit = isGambit || br.category == EcoCategory.GAMBIT
                    )
                )
                if (lines.size >= 5) break
            }
        }

        val maxLen = lines.firstOrNull()?.steps?.size ?: entry.movesUci.size
        val diff = when {
            maxLen <= 6 -> "Beginner"
            maxLen <= 12 -> "Club"
            else -> "Master"
        }
        return OpeningCourse(
            id = safeId,
            title = entry.name,
            eco = entry.eco,
            side = entry.side,
            category = mappedCat,
            difficulty = diff,
            tagline = "${entry.eco} • ${entry.category.label} • ${lines.size} branch${if (lines.size > 1) "es" else ""} (up to $maxLen plies)",
            accentHex = accent,
            lines = lines,
            isViral = false
        )
    }

    fun buildNextBranchOptions(movesUci: List<String>, trie: EcoOpeningTrie): List<EcoBranchOption> {
        val conts = trie.continuations(movesUci, maxResults = 6)
        if (conts.isEmpty()) return emptyList()
        var pos = ChessPosition.startpos()
        for (u in movesUci) {
            val mv = pos.parseUci(u) ?: return emptyList()
            pos = pos.makeMoveCopy(mv)
        }
        val out = ArrayList<EcoBranchOption>(conts.size)
        for (c in conts) {
            val mv = pos.parseUci(c.uci) ?: continue
            val san = pos.toSan(mv)
            out.add(
                EcoBranchOption(
                    uci = c.uci,
                    san = san,
                    label = c.sampleOpening.ifBlank { "Continuation" },
                    eco = c.sampleEco,
                    lineCount = c.lineCount,
                    movesUci = movesUci + c.uci
                )
            )
        }
        return out
    }

    private fun buildOpeningLine(
        id: String,
        title: String,
        summary: String,
        plan: String,
        movesUci: List<String>,
        isGambit: Boolean
    ): OpeningLine {
        var pos = ChessPosition.startpos()
        val steps = ArrayList<OpeningStep>(movesUci.size)
        for ((idx, uci) in movesUci.withIndex()) {
            val mv = pos.parseUci(uci) ?: break
            val san = pos.toSan(mv)
            val note = explainMove(pos, uci, san, idx, isGambit)
            steps.add(OpeningStep(mv.toUci(), note))
            pos = pos.makeMoveCopy(mv)
        }
        return OpeningLine(id = id, title = title, summary = summary, steps = steps, plan = plan)
    }

    private fun sanAtPly(movesUci: List<String>, ply: Int): String {
        var pos = ChessPosition.startpos()
        var lastSan = movesUci.getOrNull(ply).orEmpty()
        for ((idx, u) in movesUci.withIndex()) {
            val mv = pos.parseUci(u) ?: break
            val san = pos.toSan(mv)
            if (idx == ply) {
                lastSan = san
                break
            }
            pos = pos.makeMoveCopy(mv)
        }
        return lastSan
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
