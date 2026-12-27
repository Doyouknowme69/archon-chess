package com.archon.chess.analysis

import com.archon.chess.engine.AnalysisEngine
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EngineLine
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.GamePhase
import com.archon.chess.pgn.ParsedGame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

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
    val retryQueue: List<DrillItem>
)

/**
 * Orchestrates full Chess.com-grade Game Review over a [ParsedGame] using `MultiPV 3`
 * against [AnalysisEngine] (backed by `libarchon.so` in production).
 */
class GameReviewEngine(
    private val engine: AnalysisEngine,
    private val ecoTrie: EcoOpeningTrie
) {
    private val _progress = MutableStateFlow(ReviewProgress())
    val progress: StateFlow<ReviewProgress> = _progress.asStateFlow()

    suspend fun reviewGame(
        game: ParsedGame,
        depth: Int = 10,
        movetimeMs: Long = 0L
    ): GameReviewReport {
        val total = game.moves.size
        _progress.value = ReviewProgress(running = true, currentPly = 0, totalPlies = total, statusText = "Analyzing opening...")

        val reviewed = ArrayList<ReviewedMove>(total)
        val graph = ArrayList<EvalPoint>(total + 1)
        val historyUci = ArrayList<String>(total)

        val opening = ecoTrie.findOpening(game.uciMoves)
        val bookDepth = ecoTrie.bookDepth(game.uciMoves)

        var priorOppEpLoss = 0.0
        var cachedBeforeResult = try {
            engine.analyze(game.startFen, emptyList(), depth = depth, movetimeMs = movetimeMs, multiPv = 3)
        } catch (e: CancellationException) {
            _progress.value = ReviewProgress()
            throw e
        }

        val startPos = ChessPosition.fromFen(game.startFen) ?: ChessPosition.startpos()
        val initEval = cachedBeforeResult.lines.firstOrNull()?.eval ?: EvalScore(0)
        val initWhiteEval = if (startPos.sideToMove == Color.WHITE) initEval else initEval.negated()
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
                val linesBefore = cachedBeforeResult.lines
                val bestLine: EngineLine? = linesBefore.getOrNull(0)
                val secondLine: EngineLine? = linesBefore.getOrNull(1)
                val thirdLine: EngineLine? = linesBefore.getOrNull(2)

                val bestMoveUci = bestLine?.firstMoveUci ?: cachedBeforeResult.bestMoveUci
                val bestEval = bestLine?.eval ?: EvalScore(0)
                val secondEval = secondLine?.eval

                historyUci.add(pm.uci)
                val afterResult = engine.analyze(
                    game.startFen,
                    historyUci.toList(),
                    depth = depth,
                    movetimeMs = movetimeMs,
                    multiPv = 3
                )
                val afterBestOppEval = afterResult.lines.firstOrNull()?.eval ?: EvalScore(0)
                val playedEval = afterBestOppEval.negated()

                val isBook = idx < bookDepth && ecoTrie.isBookPosition(historyUci)
                val cls = MoveClassifier.classify(
                    ClassificationInput(
                        positionBefore = posBefore,
                        playedMove = pm.move,
                        bestMoveUci = bestMoveUci,
                        bestEval = bestEval,
                        secondEval = secondEval,
                        playedEval = playedEval,
                        isBookMove = isBook,
                        priorOpponentEpLoss = priorOppEpLoss
                    )
                )

                val moveAcc = if (cls.moveClass == MoveClass.BOOK) 100.0 else AccuracyCalculator.moveAccuracy(cls.epLoss)
                val phase = posBefore.gamePhase(idx)
                val bestPv = bestLine?.pvUci ?: listOf(bestMoveUci)
                val bestSan = posBefore.parseUci(bestMoveUci)?.let { posBefore.toSan(it) } ?: bestMoveUci

                val coach = TacticalMotifDetector.detect(
                    before = posBefore,
                    played = pm.move,
                    bestMoveUci = bestMoveUci,
                    moveClass = cls.moveClass,
                    bestPvUci = bestPv
                )

                val evalBeforeWhite = if (pm.side == Color.WHITE) bestEval else bestEval.negated()
                val evalAfterWhite = if (pm.side == Color.WHITE) playedEval else playedEval.negated()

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

                priorOppEpLoss = if (isBook) 0.0 else cls.epLoss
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
            .filter { it.moveClass in listOf(MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS) && it.bestMoveUci != it.uci }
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
            retryQueue = retry
        )
    }
}
