package com.archon.chess.learner

import android.content.Context
import androidx.compose.runtime.Immutable
import com.archon.chess.data.AutoLearnLogRecord
import com.archon.chess.data.SavedGamesRepository
import com.archon.chess.engine.ArchonEngine
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EngineConfig
import com.archon.chess.net.OnlineChessHub
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

@Immutable
data class AutoLearnProgress(
    val running: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val statusText: String = "",
    val goodPatternsLearned: Int = 0,
    val trapsAvoided: Int = 0,
    val error: String? = null
) {
    val fraction: Float
        get() = if (total <= 0) 0f else (current.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}

data class AutoLearnOutcome(
    val gamesStudied: Int,
    val goodPatterns: Int,
    val trapsAvoided: Int,
    val expTotal: Long,
    val summary: String
)

/**
 * Autonomous Online Self-Learning Engine ("ARCHON Auto-Learner").
 * Fetches fresh GM & top-player games (no login required), deduplicates via SQLite,
 * runs on-device C++20 ARM NEON engine analysis over opening transitions & eval swings,
 * reinforces `archon.exp` (good moves + blunder refutations), and appends training
 * records to `archon_auto_corpus.pgn` and `archon_auto_train.jsonl` for Colab NNUE evolution.
 */
class AutoLearnerEngine(
    private val context: Context,
    private val repository: SavedGamesRepository,
    private val engine: ArchonEngine,
    private val expFile: File
) {
    private val corpusPgnFile = File(context.filesDir, "archon_auto_corpus.pgn")
    private val corpusJsonlFile = File(context.filesDir, "archon_auto_train.jsonl")

    private val _progress = MutableStateFlow(AutoLearnProgress())
    val progress: StateFlow<AutoLearnProgress> = _progress.asStateFlow()

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
        engine.stop()
    }

    fun corpusPgnPath(): File = corpusPgnFile
    fun corpusJsonlPath(): File = corpusJsonlFile

    suspend fun runStudySession(
        batchSize: Int = 10,
        threads: Int = 2,
        hashMb: Int = 32
    ): AutoLearnOutcome = withContext(Dispatchers.Default) {
        cancelled = false
        val target = batchSize.coerceIn(5, 20)
        _progress.value = AutoLearnProgress(
            running = true,
            current = 0,
            total = target,
            statusText = "Connecting to Lichess & Chess.com top GM archives..."
        )
        try {
            val fetched = OnlineChessHub.fetchTopGmGamesForAutoLearn(target)
            if (fetched.isEmpty()) {
                val msg = "No fresh online GM games reachable (check connection or try later)."
                _progress.value = AutoLearnProgress(running = false, error = msg)
                return@withContext AutoLearnOutcome(0, 0, 0, engine.expCount.value, msg)
            }

            engine.applyConfig(
                EngineConfig(
                    threads = threads.coerceIn(1, 4),
                    hashMb = hashMb.coerceIn(16, 256),
                    multiPv = 1,
                    showWdl = true,
                    limitStrength = false,
                    useExp = true,
                    useNnue = true
                )
            )

            var studied = 0
            var totalGood = 0
            var totalTraps = 0

            val freshGames = fetched.filter { !repository.isGameSeen(it.gameKey) }
            val studyList = freshGames.ifEmpty { fetched.take(minOf(3, fetched.size)) }
            val total = studyList.size

            val pgnSb = StringBuilder()
            val jsonlSb = StringBuilder()

            for ((idx, item) in studyList.withIndex()) {
                if (cancelled) break
                val g = item.game
                if (g.moves.size < 8) continue

                _progress.value = AutoLearnProgress(
                    running = true,
                    current = idx + 1,
                    total = total,
                    statusText = "Studying ${g.summaryTitle} • ${idx + 1}/$total",
                    goodPatternsLearned = totalGood,
                    trapsAvoided = totalTraps
                )

                // 1. Learn blunder refutations (what to AVOID / PUNISH) via native C++ engine scan.
                val whiteTraps = engine.teachFromGame(g.startFen, g.uciMoves, Color.WHITE, dropThresholdCp = 150, researchDepth = 7)
                if (cancelled) break
                val blackTraps = engine.teachFromGame(g.startFen, g.uciMoves, Color.BLACK, dropThresholdCp = 150, researchDepth = 7)
                totalTraps += (whiteTraps + blackTraps)

                // 2. Capture high-accuracy opening transitions & key evals for Colab NNUE corpus.
                var pos = ChessPosition.fromFen(g.startFen) ?: ChessPosition.startpos()
                var prevEvalCp: Int? = null
                var goodInGame = 0
                for ((ply, pm) in g.moves.withIndex()) {
                    if (cancelled) break
                    val serverEvalCp = parseServerEvalCp(pm.evalHintText)
                    if (serverEvalCp != null && prevEvalCp != null) {
                        val delta = if (pm.side == Color.WHITE) prevEvalCp - serverEvalCp else serverEvalCp - prevEvalCp
                        // Strong consistent GM move (eval preserved within <= 25 cp in opening/middlegame)
                        if (ply in 4..44 && delta <= 25) {
                            goodInGame++
                            appendJsonl(jsonlSb, pm.fenBefore, pm.uci, serverEvalCp, g.result)
                        }
                    } else if (ply in 6..18 && ply % 4 == 0) {
                        // Sample key GM opening transition with lightweight local engine score
                        val res = engine.analyze(g.startFen, g.uciMoves.take(ply), depth = 6, multiPv = 1)
                        val line = res.lines.firstOrNull()
                        if (line != null && res.bestMoveUci.isNotBlank()) {
                            val cp = if (line.eval.isMate) (if (line.eval.mateInMoves >= 0) 3000 else -3000) else line.eval.cp
                            appendJsonl(jsonlSb, pm.fenBefore, res.bestMoveUci, cp, g.result)
                            goodInGame++
                        }
                    }
                    prevEvalCp = serverEvalCp ?: prevEvalCp
                    pos = pos.parseUci(pm.uci)?.let { pos.makeMoveCopy(it) } ?: break
                }

                totalGood += goodInGame
                pgnSb.append(g.rawPgn.trim()).append("\n\n")
                repository.markGameSeen(item.gameKey, item.source)
                studied++
            }

            if (pgnSb.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    corpusPgnFile.appendText(pgnSb.toString(), Charsets.UTF_8)
                    if (jsonlSb.isNotEmpty()) {
                        corpusJsonlFile.appendText(jsonlSb.toString(), Charsets.UTF_8)
                    }
                }
            }

            engine.saveExpFile(expFile.absolutePath)
            val expTotal = engine.expCount.value
            val summary = "Studied $studied online GM games • +$totalGood Good patterns, +$totalTraps Traps avoided • archon.exp now ${"%,d".format(expTotal)} positions"

            if (studied > 0) {
                repository.insertAutoLearnLog(
                    AutoLearnLogRecord(
                        timestampMs = System.currentTimeMillis(),
                        gamesStudied = studied,
                        goodPatterns = totalGood,
                        trapsAvoided = totalTraps,
                        expTotal = expTotal,
                        summary = summary
                    )
                )
            }

            _progress.value = AutoLearnProgress(
                running = false,
                current = studied,
                total = total,
                goodPatternsLearned = totalGood,
                trapsAvoided = totalTraps,
                statusText = summary
            )
            AutoLearnOutcome(studied, totalGood, totalTraps, expTotal, summary)
        } catch (e: CancellationException) {
            _progress.value = AutoLearnProgress(running = false, statusText = "Auto-learning paused.")
            throw e
        } catch (e: Exception) {
            val msg = "Auto-learn error: ${e.message ?: "unexpected failure"}"
            _progress.value = AutoLearnProgress(running = false, error = msg)
            AutoLearnOutcome(0, 0, 0, engine.expCount.value, msg)
        }
    }

    private fun parseServerEvalCp(evalText: String?): Int? {
        if (evalText.isNullOrBlank()) return null
        val t = evalText.trim()
        return if (t.startsWith("#")) {
            val m = t.removePrefix("#").toIntOrNull() ?: return null
            if (m >= 0) 3000 else -3000
        } else {
            val pawns = t.toDoubleOrNull() ?: return null
            (pawns * 100.0).toInt().coerceIn(-3000, 3000)
        }
    }

    private fun appendJsonl(sb: StringBuilder, fen: String, bestMove: String, evalCp: Int, result: String) {
        sb.append("{\"fen\":\"").append(fen)
            .append("\",\"best_move\":\"").append(bestMove)
            .append("\",\"eval_cp\":").append(evalCp)
            .append(",\"result\":\"").append(result)
            .append("\"}\n")
    }
}
