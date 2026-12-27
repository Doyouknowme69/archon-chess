package com.archon.chess.analysis

import com.archon.chess.engine.AnalysisEngine
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EngineLine
import com.archon.chess.engine.EngineSearchResult
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.GamePhase
import com.archon.chess.pgn.ParsedGame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

enum class ReviewDepthMode(val label: String, val depth: Int, val movetimeMs: Long) {
    FAST("Fast (d10)", 10, 140L),
    DEEP("Deep (d12)", 12, 350L)
}

data class EvalPoint(
    val ply: Int,
    val whiteEval: EvalScore,
    val whiteEp: Double
)

data class ReviewedMove(
    val ply: Int,
    val san: String,
    val uci: String,
    val side: Color,
    val fenBefore: String,
    val fenAfter: String,
    val moveClass: MoveClass,
    val evalBeforeWhite: EvalScore,
    val evalAfterWhite: EvalScore,
    val epBefore: Double,
    val epAfter: Double,
    val epLoss: Double,
    val moveAccuracy: Double,
    val bestMoveUci: String,
    val bestMoveSan: String,
    val bestPvUci: List<String>,
    val secondLineUci: List<String>,
    val thirdLineUci: List<String>,
    val phase: GamePhase,
    val coach: CoachInsight,
    val clockText: String? = null
)

data class DrillItem(
    val ply: Int,
    val fenBefore: String,
    val playedSan: String,
    val bestMoveUci: String,
    val bestMoveSan: String,
    val moveClass: MoveClass,
    val hint: String
)

data class ReviewProgress(
    val running: Boolean = false,
    val currentPly: Int = 0,
    val totalPlies: Int = 0,
    val statusText: String = ""
) {
    val fraction: Float get() = if (totalPlies > 0) currentPly.toFloat() / totalPlies else 0f
}

data class GameReviewReport(
    val game: ParsedGame,
    val opening: EcoEntry?,
    val reviewedMoves: List<ReviewedMove>,
    val evalGraph: List<EvalPoint>,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val whiteEstimatedElo: Int,
    val blackEstimatedElo: Int,
    val whiteCounts: Map<MoveClass, Int>,
    val blackCounts: Map<MoveClass, Int>,
    val whitePhaseGrades: List<PhaseGrade>,
    val blackPhaseGrades: List<PhaseGrade>,
    val retryQueue: List<DrillItem>,
    val keyMoments: List<ReviewedMove> = emptyList(),
    val depthMode: ReviewDepthMode = ReviewDepthMode.FAST,
    val usedServerEvals: Boolean = false
)

/**
 * Orchestrates full Chess.com-grade Game Review over a [ParsedGame] using `MultiPV 3`
 * against [AnalysisEngine] (backed by `libarchon.so` in production).
 *
 * Strictly checks terminal states (checkmate / stalemate / draw) BEFORE searching so
 * finished boards never evaluate as `0.00`, normalizes all evals to White POV, and
 * reuses Lichess `[%eval ...]` annotations when present in Fast mode.
 */
class GameReviewEngine(
    private val engine: AnalysisEngine,
    private val ecoTrie: EcoOpeningTrie
) {
    private val _progress = MutableStateFlow(ReviewProgress())
    val progress: StateFlow<ReviewProgress> = _progress.asStateFlow()

    suspend fun reviewGame(
        game: ParsedGame,
        depth: Int = ReviewDepthMode.FAST.depth,
        movetimeMs: Long = ReviewDepthMode.FAST.movetimeMs,
        mode: ReviewDepthMode = ReviewDepthMode.FAST
    ): GameReviewReport {
        val total = game.moves.size
        _progress.value = ReviewProgress(running = true, currentPly = 0, totalPlies = total, statusText = "Analyzing opening...")

        val reviewed = ArrayList<ReviewedMove>(total)
        val graph = ArrayList<EvalPoint>(total + 1)
        val historyUci = ArrayList<String>(total)

        val opening = ecoTrie.findOpening(game.uciMoves)
        val bookDepth = ecoTrie.bookDepth(game.uciMoves)

        val serverEvalsCount = game.moves.count { parsePgnEvalWhitePov(it.evalHintText) != null }
        val reuseServerEvals = mode == ReviewDepthMode.FAST && total >= 6 && serverEvalsCount >= (total * 3) / 4

        var priorOppEpLoss = 0.0
        val startPos = ChessPosition.fromFen(game.startFen) ?: ChessPosition.startpos()

        var cachedBeforeResult: EngineSearchResult? = if (isTerminalPosition(startPos)) {
            null
        } else {
            try {
                engine.analyze(game.startFen, emptyList(), depth = depth, movetimeMs = movetimeMs, multiPv = 3)
            } catch (e: CancellationException) {
                _progress.value = ReviewProgress()
                throw e
            }
        }

        val initWhiteEval = if (isTerminalPosition(startPos)) {
            terminalWhiteEval(startPos)
        } else {
            val initEval = cachedBeforeResult?.lines?.firstOrNull()?.eval ?: EvalScore(0)
            toWhitePov(initEval, startPos.sideToMove)
        }
        graph.add(EvalPoint(ply = 0, whiteEval = initWhiteEval, whiteEp = ExpectedPoints.fromScore(initWhiteEval)))

        try {
            for ((idx, pm) in game.moves.withIndex()) {
                _progress.value = ReviewProgress(
                    running = true,
                    currentPly = idx + 1,
                    totalPlies = total,
                    statusText = "Reviewing ${idx + 1}/$total: ${pm.san}"
                )

                val posBefore = ChessPosition.fromFen(pm.fenBefore) ?: break
                val posAfter = posBefore.makeMoveCopy(pm.move)
                val isBook = idx < bookDepth && ecoTrie.isBookPosition(historyUci + pm.uci)

                val serverBeforeWhite = if (reuseServerEvals) {
                    if (idx == 0) initWhiteEval else parsePgnEvalWhitePov(game.moves[idx - 1].evalHintText)
                } else null
                val serverAfterWhite = if (reuseServerEvals) parsePgnEvalWhitePov(pm.evalHintText) else null

                val linesBefore = cachedBeforeResult?.lines.orEmpty()
                val bestLine: EngineLine? = linesBefore.getOrNull(0)
                val secondLine: EngineLine? = linesBefore.getOrNull(1)
                val thirdLine: EngineLine? = linesBefore.getOrNull(2)

                var bestMoveUci = bestLine?.firstMoveUci ?: cachedBeforeResult?.bestMoveUci?.takeIf { it != "0000" && it.isNotBlank() } ?: pm.uci
                var bestEvalMover = bestLine?.eval
                    ?: serverBeforeWhite?.let { fromWhitePov(it, pm.side) }
                    ?: EvalScore(0)
                var secondEvalMover = secondLine?.eval
                var bestPv = bestLine?.pvUci?.takeIf { it.isNotEmpty() } ?: listOf(bestMoveUci)

                historyUci.add(pm.uci)

                // CRITICAL: Explicitly handle terminal states BEFORE calling engine.analyze on posAfter!
                val afterIsCheckmate = posAfter.isCheckmate()
                val afterIsDraw = !afterIsCheckmate && isDrawPosition(posAfter)
                var afterResult: EngineSearchResult? = null
                val playedEvalMover: EvalScore = when {
                    afterIsCheckmate -> {
                        // Mover just delivered checkmate -> strictly winning mate score (+MATE_CP, mateInMoves = 0).
                        EvalScore(EvalScore.MATE_CP, isMate = true, mateInMoves = 0)
                    }
                    afterIsDraw -> {
                        EvalScore(0)
                    }
                    serverAfterWhite != null && serverBeforeWhite != null -> {
                        val approxAfter = fromWhitePov(serverAfterWhite, pm.side)
                        val approxLoss = ExpectedPoints.epLoss(fromWhitePov(serverBeforeWhite, pm.side), approxAfter)
                        // If a big swing occurs (or no PV is cached yet), run local MultiPV 3 for exact bestMove + PV line.
                        if (!isBook && approxLoss >= 0.05) {
                            val localBefore = cachedBeforeResult ?: engine.analyze(
                                pm.fenBefore, emptyList(), depth = depth, movetimeMs = movetimeMs, multiPv = 3
                            )
                            localBefore.lines.firstOrNull()?.let { l0 ->
                                bestMoveUci = l0.firstMoveUci ?: localBefore.bestMoveUci.ifBlank { bestMoveUci }
                                // Keep bestEvalMover on the same server Stockfish scale when server evals are active.
                                secondEvalMover = localBefore.lines.getOrNull(1)?.eval
                                bestPv = l0.pvUci.ifEmpty { listOf(bestMoveUci) }
                            }
                        }
                        approxAfter
                    }
                    else -> {
                        afterResult = engine.analyze(
                            game.startFen,
                            historyUci.toList(),
                            depth = depth,
                            movetimeMs = movetimeMs,
                            multiPv = 3
                        )
                        val oppEval = afterResult.lines.firstOrNull()?.eval ?: EvalScore(0)
                        oppEval.negated()
                    }
                }

                // If we reused Lichess eval for bestEvalMover and didn't overwrite it locally, keep serverWhite POV consistent.
                if (afterIsCheckmate) {
                    bestMoveUci = pm.uci
                    bestPv = listOf(pm.uci)
                }

                val cls = MoveClassifier.classify(
                    ClassificationInput(
                        positionBefore = posBefore,
                        playedMove = pm.move,
                        bestMoveUci = bestMoveUci,
                        bestEval = bestEvalMover,
                        secondEval = secondEvalMover,
                        playedEval = playedEvalMover,
                        isBookMove = isBook && !afterIsCheckmate,
                        priorOpponentEpLoss = priorOppEpLoss
                    )
                )

                val moveAcc = when {
                    cls.moveClass == MoveClass.BOOK -> 100.0
                    afterIsCheckmate -> 100.0
                    else -> AccuracyCalculator.moveAccuracy(cls.epLoss)
                }
                val phase = posBefore.gamePhase(idx)
                val bestSan = posBefore.parseUci(bestMoveUci)?.let { posBefore.toSan(it) } ?: bestMoveUci

                val coach = TacticalMotifDetector.detect(
                    before = posBefore,
                    played = pm.move,
                    bestMoveUci = bestMoveUci,
                    moveClass = cls.moveClass,
                    bestPvUci = bestPv
                )

                val evalBeforeWhite = toWhitePov(bestEvalMover, pm.side)
                val evalAfterWhite = when {
                    afterIsCheckmate -> EvalScore(
                        cp = if (pm.side == Color.WHITE) EvalScore.MATE_CP else -EvalScore.MATE_CP,
                        isMate = true,
                        mateInMoves = 0
                    )
                    afterIsDraw -> EvalScore(0)
                    else -> toWhitePov(playedEvalMover, pm.side)
                }

                reviewed.add(
                    ReviewedMove(
                        ply = idx + 1,
                        san = pm.san,
                        uci = pm.uci,
                        side = pm.side,
                        fenBefore = pm.fenBefore,
                        fenAfter = pm.fenAfter,
                        moveClass = cls.moveClass,
                        evalBeforeWhite = evalBeforeWhite,
                        evalAfterWhite = evalAfterWhite,
                        epBefore = cls.epBefore,
                        epAfter = cls.epAfter,
                        epLoss = cls.epLoss,
                        moveAccuracy = moveAcc,
                        bestMoveUci = bestMoveUci,
                        bestMoveSan = bestSan,
                        bestPvUci = bestPv,
                        secondLineUci = secondLine?.pvUci.orEmpty(),
                        thirdLineUci = thirdLine?.pvUci.orEmpty(),
                        phase = phase,
                        coach = coach,
                        clockText = pm.clockText
                    )
                )

                graph.add(
                    EvalPoint(
                        ply = idx + 1,
                        whiteEval = evalAfterWhite,
                        whiteEp = ExpectedPoints.fromScore(evalAfterWhite)
                    )
                )

                priorOppEpLoss = if (isBook || afterIsCheckmate) 0.0 else cls.epLoss
                cachedBeforeResult = afterResult
            }
        } finally {
            _progress.value = ReviewProgress(running = false, currentPly = reviewed.size, totalPlies = total, statusText = "Done")
        }

        val whiteMoves = reviewed.filter { it.side == Color.WHITE }
        val blackMoves = reviewed.filter { it.side == Color.BLACK }

        val wAcc = AccuracyCalculator.overallAccuracy(whiteMoves.map { it.epBefore }, whiteMoves.map { it.moveAccuracy })
        val bAcc = AccuracyCalculator.overallAccuracy(blackMoves.map { it.epBefore }, blackMoves.map { it.moveAccuracy })

        val wCounts = MoveClass.entries.associateWith { mc -> whiteMoves.count { it.moveClass == mc } }
        val bCounts = MoveClass.entries.associateWith { mc -> blackMoves.count { it.moveClass == mc } }

        val wPhases = AccuracyCalculator.phaseGrades(whiteMoves.map { Triple(it.phase, it.epBefore, it.moveAccuracy) })
        val bPhases = AccuracyCalculator.phaseGrades(blackMoves.map { Triple(it.phase, it.epBefore, it.moveAccuracy) })

        val retry = reviewed
            .filter {
                it.moveClass in listOf(MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS) &&
                    it.bestMoveUci != it.uci &&
                    !(it.evalAfterWhite.isMate && it.evalAfterWhite.mateInMoves == 0)
            }
            .map {
                DrillItem(
                    ply = it.ply,
                    fenBefore = it.fenBefore,
                    playedSan = it.san,
                    bestMoveUci = it.bestMoveUci,
                    bestMoveSan = it.bestMoveSan,
                    moveClass = it.moveClass,
                    hint = it.coach.motifs.firstOrNull()?.label ?: "Find a stronger move"
                )
            }

        val keyMoments = reviewed
            .filter {
                it.moveClass in listOf(
                    MoveClass.BRILLIANT,
                    MoveClass.GREAT,
                    MoveClass.BLUNDER,
                    MoveClass.MISS,
                    MoveClass.MISTAKE
                ) || (it.evalAfterWhite.isMate && it.evalAfterWhite.mateInMoves == 0)
            }
            .sortedByDescending { rm ->
                when {
                    rm.evalAfterWhite.isMate && rm.evalAfterWhite.mateInMoves == 0 -> 10.0
                    rm.moveClass == MoveClass.BRILLIANT -> 9.0
                    rm.moveClass == MoveClass.BLUNDER -> 8.0 + rm.epLoss
                    rm.moveClass == MoveClass.MISS -> 7.0 + rm.epLoss
                    rm.moveClass == MoveClass.GREAT -> 6.0
                    else -> 5.0 + rm.epLoss
                }
            }
            .take(8)
            .sortedBy { it.ply }

        return GameReviewReport(
            game = game,
            opening = opening,
            reviewedMoves = reviewed,
            evalGraph = graph,
            whiteAccuracy = wAcc,
            blackAccuracy = bAcc,
            whiteEstimatedElo = AccuracyCalculator.estimateElo(wAcc, game.blackElo),
            blackEstimatedElo = AccuracyCalculator.estimateElo(bAcc, game.whiteElo),
            whiteCounts = wCounts,
            blackCounts = bCounts,
            whitePhaseGrades = wPhases,
            blackPhaseGrades = bPhases,
            retryQueue = retry,
            keyMoments = keyMoments,
            depthMode = mode,
            usedServerEvals = reuseServerEvals
        )
    }

    companion object {
        fun toWhitePov(score: EvalScore, sideToMove: Color): EvalScore =
            if (sideToMove == Color.WHITE) score else score.negated()

        fun fromWhitePov(whiteScore: EvalScore, sideToMove: Color): EvalScore =
            if (sideToMove == Color.WHITE) whiteScore else whiteScore.negated()

        fun isTerminalPosition(pos: ChessPosition): Boolean =
            pos.isCheckmate() || isDrawPosition(pos)

        fun isDrawPosition(pos: ChessPosition): Boolean =
            pos.isStalemate() || pos.isInsufficientMaterial() || pos.halfmoveClock >= 100

        fun terminalWhiteEval(pos: ChessPosition): EvalScore = when {
            pos.isCheckmate() -> {
                val whiteWon = pos.sideToMove == Color.BLACK
                EvalScore(if (whiteWon) EvalScore.MATE_CP else -EvalScore.MATE_CP, isMate = true, mateInMoves = 0)
            }
            else -> EvalScore(0)
        }

        /** Parses Lichess `[%eval +1.25]` or `[%eval #-3]` annotations (always White POV). */
        fun parsePgnEvalWhitePov(raw: String?): EvalScore? {
            if (raw.isNullOrBlank()) return null
            val t = raw.trim()
            return if (t.startsWith("#")) {
                val m = t.removePrefix("#").toIntOrNull() ?: return null
                when {
                    m > 0 -> EvalScore(EvalScore.MATE_CP, isMate = true, mateInMoves = m)
                    m < 0 -> EvalScore(-EvalScore.MATE_CP, isMate = true, mateInMoves = m)
                    else -> EvalScore(EvalScore.MATE_CP, isMate = true, mateInMoves = 0)
                }
            } else {
                val pawns = t.toDoubleOrNull() ?: return null
                EvalScore((pawns * 100.0).toInt().coerceIn(-4000, 4000))
            }
        }
    }
}
