package com.archon.chess.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.archon.chess.analysis.DrillItem
import com.archon.chess.analysis.EcoOpeningTrie
import com.archon.chess.analysis.ExplorerMove
import com.archon.chess.analysis.ExpectedPoints
import com.archon.chess.analysis.GameReviewEngine
import com.archon.chess.analysis.GameReviewReport
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.MoveClassifier
import com.archon.chess.analysis.ReviewProgress
import com.archon.chess.audio.SoundController
import com.archon.chess.data.SavedGameRecord
import com.archon.chess.data.SavedGamesRepository
import com.archon.chess.data.SettingsStore
import com.archon.chess.data.UserSettings
import com.archon.chess.engine.ArchonEngine
import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EngineConfig
import com.archon.chess.engine.EngineLine
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.STARTPOS_FEN
import com.archon.chess.engine.Squares
import com.archon.chess.net.GamePlatform
import com.archon.chess.net.ImportResult
import com.archon.chess.net.OnlineGameImporter
import com.archon.chess.pgn.ParseOutcome
import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.theme.BoardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.graphics.Color as ComposeColor

enum class AppTab(val label: String) {
    PASTE("Paste"),
    REVIEW("Review"),
    PLAY("Play"),
    ANALYZE("Analyze"),
    BRAIN("Brain")
}

data class BotPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val elo: Int,
    val limitStrength: Boolean = true
)

val BOT_PRESETS = listOf(
    BotPreset("beginner", "Beginner", "Friendly learner", 600),
    BotPreset("club", "Club", "Solid club player", 1200),
    BotPreset("tactician", "Tactician", "Sharp tactical eye", 1600),
    BotPreset("master", "Master", "Candidate / FM+", 2100),
    BotPreset("gm", "Grandmaster", "Positional crusher", 2500),
    BotPreset("archon", "Archon Unchained", "Full NEON strength", 2800, limitStrength = false)
)

enum class TimeControlPreset(val label: String, val initialSeconds: Int, val incSeconds: Int) {
    BULLET("1+0", 60, 0),
    BLITZ("3+2", 180, 2),
    RAPID("10+0", 600, 0),
    UNLIMITED("No Clock", 0, 0)
}

data class PlayState(
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val playerColor: Color = Color.WHITE,
    val activeBot: BotPreset = BOT_PRESETS[1],
    val customElo: Int = 1200,
    val useCustomElo: Boolean = false,
    val timeControl: TimeControlPreset = TimeControlPreset.RAPID,
    val whiteTimeSec: Int = 600,
    val blackTimeSec: Int = 600,
    val gameActive: Boolean = false,
    val engineThinking: Boolean = false,
    val statusText: String = "Choose a bot and tap New Game",
    val gameResult: String? = null,
    val hintMoveUci: String? = null,
    val coachMessage: String? = null,
    val lastSavedMemoryCount: Int? = null,
    val flipped: Boolean = false
)

data class AnalysisState(
    val startFen: String = STARTPOS_FEN,
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val multiPv: Int = 3,
    val flipped: Boolean = false,
    val arrowMode: Boolean = false,
    val userArrows: List<BoardArrow> = emptyList(),
    val lines: List<EngineLine> = emptyList(),
    val isRunning: Boolean = false,
    val openingName: String = "Starting Position",
    val openingEco: String = "",
    val explorerMoves: List<ExplorerMove> = emptyList(),
    val syzygyStatus: String = "Not configured"
)

data class ReviewUiState(
    val report: GameReviewReport? = null,
    val currentPly: Int = 0,
    val flipped: Boolean = false,
    val showEvalGraph: Boolean = true,
    val arrowMode: Boolean = false,
    val userArrows: List<BoardArrow> = emptyList(),
    val previewActive: Boolean = false,
    val previewPosition: ChessPosition? = null,
    val drillActive: Boolean = false,
    val drillIndex: Int = 0,
    val drillFeedback: String? = null,
    val savedGameId: Long? = null
)

class ArchonViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val repository = SavedGamesRepository(application)
    private val sound = SoundController(application)
    private val engine = ArchonEngine()

    private var ecoTrie = EcoOpeningTrie()
    private var activeReviewEngine: GameReviewEngine = GameReviewEngine(engine, ecoTrie)

    private val expFile = File(application.filesDir, "archon.exp")
    private val customNnueFile = File(application.filesDir, "custom.nnue")

    private val _selectedTab = MutableStateFlow(AppTab.PASTE)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    // Tab 1: Paste / Import
    private val _pasteInput = MutableStateFlow("")
    val pasteInput: StateFlow<String> = _pasteInput.asStateFlow()

    private val _parseOutcome = MutableStateFlow(ParseOutcome(com.archon.chess.pgn.InputKind.EMPTY))
    val parseOutcome: StateFlow<ParseOutcome> = _parseOutcome.asStateFlow()

    private val _importedGames = MutableStateFlow<List<ParsedGame>>(emptyList())
    val importedGames: StateFlow<List<ParsedGame>> = _importedGames.asStateFlow()

    private val _importBusy = MutableStateFlow(false)
    val importBusy: StateFlow<Boolean> = _importBusy.asStateFlow()

    private val _savedGames = MutableStateFlow<List<SavedGameRecord>>(emptyList())
    val savedGames: StateFlow<List<SavedGameRecord>> = _savedGames.asStateFlow()

    // Tab 2: Review
    private val _reviewProgress = MutableStateFlow(ReviewProgress())
    val reviewProgress: StateFlow<ReviewProgress> = _reviewProgress.asStateFlow()

    private val _reviewState = MutableStateFlow(ReviewUiState())
    val reviewState: StateFlow<ReviewUiState> = _reviewState.asStateFlow()

    // Tab 3: Play Bots
    private val _playState = MutableStateFlow(PlayState())
    val playState: StateFlow<PlayState> = _playState.asStateFlow()

    // Tab 4: Analysis Board
    private val _analysisState = MutableStateFlow(AnalysisState())
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    // Tab 5: Brain & Settings
    val nnueInfo: StateFlow<String> = engine.nnueInfo
    val expCount: StateFlow<Long> = engine.expCount
    private val _benchmarkNps = MutableStateFlow<Long?>(null)
    val benchmarkNps: StateFlow<Long?> = _benchmarkNps.asStateFlow()
    private val _brainBusy = MutableStateFlow(false)
    val brainBusy: StateFlow<Boolean> = _brainBusy.asStateFlow()

    private var analysisJob: Job? = null
    private var reviewJob: Job? = null
    private var botJob: Job? = null
    private var clockJob: Job? = null
    private var previewJob: Job? = null

    init {
        sound.enabled = _settings.value.soundEnabled
        bootstrapAssetsAndStorage()
        refreshSavedGames()
    }

    private fun bootstrapAssetsAndStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val s = _settings.value

            // 1. Apply safe 6GB RAM engine defaults first.
            engine.applyConfig(
                EngineConfig(
                    threads = s.threads,
                    hashMb = s.hashMb,
                    multiPv = 3,
                    showWdl = true,
                    useExp = s.useExp,
                    useNnue = s.useNnue
                )
            )

            // 2. Load custom .nnue if previously imported, else load bundled archon-default.nnue from AssetManager bytes.
            var nnueLoaded = false
            if (s.customNnuePath.isNotBlank() && File(s.customNnuePath).exists()) {
                nnueLoaded = engine.loadNnueFile(s.customNnuePath)
            }
            if (!nnueLoaded) {
                try {
                    val bytes = app.assets.open("archon-default.nnue").use { it.readBytes() }
                    engine.loadNnueBytes(bytes, "archon-default.nnue")
                } catch (_: Exception) {
                    engine.refreshStatus()
                }
            }

            // 3. Initialize persistent archon.exp experience memory in filesDir.
            if (expFile.exists()) {
                engine.loadExpFile(expFile.absolutePath)
            } else {
                engine.saveExpFile(expFile.absolutePath)
            }

            // 4. Optional Syzygy tablebases.
            if (s.syzygyPath.isNotBlank()) {
                val active = engine.setSyzygyPath(s.syzygyPath)
                _analysisState.update {
                    it.copy(syzygyStatus = if (active) "Active: ${File(s.syzygyPath).name}" else "No .rtbw files found")
                }
            }

            // 5. Load bundled offline CC0 ECO opening book (3,865 named lines).
            try {
                val ecoJson = app.assets.open("eco_openings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                ecoTrie = EcoOpeningTrie.fromCompactJson(ecoJson)
                activeReviewEngine = GameReviewEngine(engine, ecoTrie)
                updateAnalysisOpening()
            } catch (_: Exception) {
                // Keep empty Trie safely if asset missing
            }

            engine.refreshStatus()
        }
    }

    fun selectTab(tab: AppTab) {
        if (_selectedTab.value == AppTab.ANALYZE && tab != AppTab.ANALYZE) {
            stopAnalysis()
        }
        _selectedTab.value = tab
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private fun postBanner(msg: String) {
        _statusBanner.value = msg
    }

    // -------------------------------------------------------------------------
    // Tab 1: Paste / Import
    // -------------------------------------------------------------------------
    fun onPasteInputChanged(text: String) {
        _pasteInput.value = text
        _parseOutcome.value = PgnFenParser.detectAndParse(text)
    }

    fun importFromPgnUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val text = getApplication<Application>().contentResolver
                    .openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!text.isNullOrBlank()) {
                    withContext(Dispatchers.Main) {
                        onPasteInputChanged(text)
                        postBanner("Loaded PGN file (${_parseOutcome.value.badgeText})")
                    }
                } else {
                    postBanner("Selected file is empty.")
                }
            } catch (e: Exception) {
                postBanner("Failed to read file: ${e.message}")
            }
        }
    }

    fun fetchOnlineGames(platform: GamePlatform, username: String) {
        viewModelScope.launch {
            _importBusy.value = true
            _importedGames.value = emptyList()
            when (val res = OnlineGameImporter.fetchRecentGames(platform, username, maxGames = 20)) {
                is ImportResult.Success -> {
                    _importedGames.value = res.games
                    postBanner("Imported ${res.games.size} games from ${res.sourceLabel}")
                }
                is ImportResult.Error -> postBanner(res.message)
            }
            _importBusy.value = false
        }
    }

    fun analyzeCurrentPaste() {
        val outcome = _parseOutcome.value
        when {
            outcome.games.isNotEmpty() -> startGameReview(outcome.games.first(), source = "Paste")
            outcome.fen != null -> openFenInAnalysis(outcome.fen)
            else -> postBanner(outcome.error ?: "Paste a valid PGN or FEN first.")
        }
    }

    fun openFenInAnalysis(fen: String) {
        val pos = ChessPosition.fromFen(fen) ?: run {
            postBanner("Invalid FEN position.")
            return
        }
        stopAnalysis()
        _analysisState.update {
            it.copy(
                startFen = fen,
                position = pos,
                movesUci = emptyList(),
                movesSan = emptyList(),
                lines = emptyList(),
                userArrows = emptyList()
            )
        }
        updateAnalysisOpening()
        _selectedTab.value = AppTab.ANALYZE
        startAnalysis()
    }

    fun loadSavedGameForReview(record: SavedGameRecord) {
        val outcome = PgnFenParser.detectAndParse(record.pgn)
        val game = outcome.games.firstOrNull() ?: run {
            postBanner("Could not re-parse saved PGN.")
            return
        }
        startGameReview(game, source = record.source, existingId = record.id)
    }

    fun deleteSavedGame(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.delete(id)
            refreshSavedGames()
        }
    }

    private fun refreshSavedGames() {
        viewModelScope.launch(Dispatchers.IO) {
            _savedGames.value = repository.getAll()
        }
    }

    // -------------------------------------------------------------------------
    // Tab 2: Game Review
    // -------------------------------------------------------------------------
    fun startGameReview(game: ParsedGame, source: String = "Paste", existingId: Long? = null, isArchonLoss: Boolean = false) {
        reviewJob?.cancel()
        stopAnalysis()
        _selectedTab.value = AppTab.REVIEW
        _reviewState.value = ReviewUiState()

        reviewJob = viewModelScope.launch {
            val savedId = existingId ?: withContext(Dispatchers.IO) {
                repository.insert(
                    SavedGameRecord(
                        title = game.summaryTitle,
                        white = game.white,
                        black = game.black,
                        result = game.result,
                        opening = "",
                        pgn = game.rawPgn,
                        source = source,
                        isArchonLoss = isArchonLoss
                    )
                )
            }
            refreshSavedGames()

            val collector = launch {
                activeReviewEngine.progress.collect { _reviewProgress.value = it }
            }
            try {
                val cfg = _settings.value
                engine.applyConfig(
                    EngineConfig(
                        threads = cfg.threads,
                        hashMb = cfg.hashMb,
                        multiPv = 3,
                        showWdl = true,
                        limitStrength = false,
                        useExp = cfg.useExp,
                        useNnue = cfg.useNnue
                    )
                )
                val report = activeReviewEngine.reviewGame(game, depth = 8)
                val mistakes = report.reviewedMoves.count {
                    it.moveClass in listOf(MoveClass.MISTAKE, MoveClass.BLUNDER, MoveClass.MISS)
                }
                withContext(Dispatchers.IO) {
                    repository.updateReviewSummary(
                        savedId,
                        report.opening?.name ?: "",
                        report.whiteAccuracy,
                        report.blackAccuracy,
                        mistakes
                    )
                }
                refreshSavedGames()
                _reviewState.value = ReviewUiState(
                    report = report,
                    currentPly = if (report.reviewedMoves.isNotEmpty()) 1 else 0,
                    savedGameId = savedId
                )
            } catch (_: Exception) {
                _reviewProgress.value = ReviewProgress(running = false)
            } finally {
                collector.cancel()
            }
        }
    }

    fun cancelReview() {
        engine.stop()
        reviewJob?.cancel()
        _reviewProgress.value = ReviewProgress(running = false)
    }

    fun reviewJumpToPly(ply: Int) {
        previewJob?.cancel()
        val report = _reviewState.value.report ?: return
        val clamped = ply.coerceIn(0, report.reviewedMoves.size)
        _reviewState.update {
            it.copy(
                currentPly = clamped,
                previewActive = false,
                previewPosition = null,
                drillActive = false,
                drillFeedback = null
            )
        }
        if (clamped > 0) {
            val rm = report.reviewedMoves[clamped - 1]
            if (rm.moveClass == MoveClass.BRILLIANT) {
                sound.playBrilliant()
            } else {
                val before = ChessPosition.fromFen(rm.fenBefore)
                val mv = before?.parseUci(rm.uci)
                if (before != null && mv != null) {
                    sound.playMove(mv, before.givesCheck(mv))
                }
            }
        }
    }

    fun reviewStep(delta: Int) {
        reviewJumpToPly(_reviewState.value.currentPly + delta)
    }

    fun toggleReviewFlip() {
        _reviewState.update { it.copy(flipped = !it.flipped) }
    }

    fun toggleReviewGraph() {
        _reviewState.update { it.copy(showEvalGraph = !it.showEvalGraph) }
    }

    fun toggleReviewArrowMode() {
        _reviewState.update { it.copy(arrowMode = !it.arrowMode) }
    }

    fun toggleReviewUserArrow(from: Int, to: Int) {
        _reviewState.update { st ->
            val updated = toggleArrowInList(st.userArrows, from, to)
            st.copy(userArrows = updated)
        }
    }

    fun showBestLinePreview() {
        val st = _reviewState.value
        val report = st.report ?: return
        if (st.currentPly <= 0 || st.currentPly > report.reviewedMoves.size) return
        val rm = report.reviewedMoves[st.currentPly - 1]
        val pv = rm.bestPvUci
        if (pv.isEmpty()) return

        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            var pos = ChessPosition.fromFen(rm.fenBefore) ?: return@launch
            _reviewState.update { it.copy(previewActive = true, previewPosition = pos) }
            for (uci in pv.take(6)) {
                delay(650)
                val mv = pos.parseUci(uci) ?: break
                sound.playMove(mv, pos.givesCheck(mv))
                pos = pos.makeMoveCopy(mv)
                _reviewState.update { it.copy(previewPosition = pos) }
            }
            delay(1000)
            _reviewState.update { it.copy(previewActive = false, previewPosition = null) }
        }
    }

    fun startRetryMistakesDrill() {
        val report = _reviewState.value.report ?: return
        if (report.retryQueue.isEmpty()) {
            postBanner("No mistakes to drill in this game!")
            return
        }
        val first = report.retryQueue.first()
        _reviewState.update {
            it.copy(
                drillActive = true,
                drillIndex = 0,
                currentPly = first.ply,
                drillFeedback = "Find a better move than ${first.playedSan} (${first.hint})"
            )
        }
    }

    fun submitDrillMove(move: ChessMove) {
        val st = _reviewState.value
        val report = st.report ?: return
        val item: DrillItem = report.retryQueue.getOrNull(st.drillIndex) ?: return
        if (move.toUci() == item.bestMoveUci) {
            sound.playBrilliant()
            val nextIdx = st.drillIndex + 1
            if (nextIdx >= report.retryQueue.size) {
                _reviewState.update {
                    it.copy(
                        drillActive = false,
                        drillFeedback = "Drill complete! All ${report.retryQueue.size} mistakes solved."
                    )
                }
                postBanner("Retry Mistakes drill completed!")
            } else {
                val next = report.retryQueue[nextIdx]
                _reviewState.update {
                    it.copy(
                        drillIndex = nextIdx,
                        currentPly = next.ply,
                        drillFeedback = "Correct (${item.bestMoveSan})! Next: beat ${next.playedSan} (${next.hint})"
                    )
                }
            }
        } else {
            val pos = ChessPosition.fromFen(item.fenBefore)
            val attemptedSan = pos?.toSan(move) ?: move.toUci()
            _reviewState.update {
                it.copy(drillFeedback = "$attemptedSan isn't best. Hint: ${item.hint}. Try again!")
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tab 3: Play Bots
    // -------------------------------------------------------------------------
    fun selectBotPreset(preset: BotPreset) {
        _playState.update {
            it.copy(activeBot = preset, useCustomElo = false, customElo = preset.elo)
        }
    }

    fun setCustomBotElo(elo: Int) {
        val clamped = elo.coerceIn(400, 2800)
        _playState.update { it.copy(customElo = clamped, useCustomElo = true) }
        updateSettings { it.copy(botElo = clamped) }
    }

    fun selectTimeControl(tc: TimeControlPreset) {
        _playState.update {
            it.copy(
                timeControl = tc,
                whiteTimeSec = tc.initialSeconds,
                blackTimeSec = tc.initialSeconds
            )
        }
    }

    fun togglePlayerColor() {
        _playState.update {
            val next = it.playerColor.opposite()
            it.copy(playerColor = next, flipped = (next == Color.BLACK))
        }
    }

    fun togglePlayFlip() {
        _playState.update { it.copy(flipped = !it.flipped) }
    }

    fun startNewBotGame() {
        botJob?.cancel()
        clockJob?.cancel()
        engine.stop()
        engine.newGame()

        val st = _playState.value
        val tc = st.timeControl
        _playState.value = st.copy(
            position = ChessPosition.startpos(),
            movesUci = emptyList(),
            movesSan = emptyList(),
            whiteTimeSec = tc.initialSeconds,
            blackTimeSec = tc.initialSeconds,
            gameActive = true,
            engineThinking = false,
            gameResult = null,
            hintMoveUci = null,
            coachMessage = null,
            lastSavedMemoryCount = null,
            statusText = if (st.playerColor == Color.WHITE) "Your move" else "${st.activeBot.name} is thinking..."
        )
        startClockLoop()
        if (st.playerColor == Color.BLACK) {
            triggerBotMove()
        }
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        val tc = _playState.value.timeControl
        if (tc == TimeControlPreset.UNLIMITED) return
        clockJob = viewModelScope.launch {
            while (_playState.value.gameActive) {
                delay(1000)
                val cur = _playState.value
                if (!cur.gameActive) break
                if (cur.position.sideToMove == Color.WHITE) {
                    val left = (cur.whiteTimeSec - 1).coerceAtLeast(0)
                    if (left == 0) {
                        finishBotGame("0-1", "Time out — Black wins")
                        break
                    }
                    _playState.update { it.copy(whiteTimeSec = left) }
                } else {
                    val left = (cur.blackTimeSec - 1).coerceAtLeast(0)
                    if (left == 0) {
                        finishBotGame("1-0", "Time out — White wins")
                        break
                    }
                    _playState.update { it.copy(blackTimeSec = left) }
                }
            }
        }
    }

    fun onPlayerBotMove(move: ChessMove) {
        val st = _playState.value
        if (!st.gameActive || st.engineThinking) return
        if (st.position.sideToMove != st.playerColor) return

        val before = st.position
        val san = before.toSan(move)
        val after = before.makeMoveCopy(move)
        sound.playMove(move, after.inCheck())

        val inc = st.timeControl.incSeconds
        val newW = if (st.playerColor == Color.WHITE) st.whiteTimeSec + inc else st.whiteTimeSec
        val newB = if (st.playerColor == Color.BLACK) st.blackTimeSec + inc else st.blackTimeSec

        _playState.update {
            it.copy(
                position = after,
                movesUci = it.movesUci + move.toUci(),
                movesSan = it.movesSan + san,
                whiteTimeSec = newW,
                blackTimeSec = newB,
                hintMoveUci = null,
                statusText = "${it.activeBot.name} is thinking..."
            )
        }

        if (_settings.value.liveCoachEnabled) {
            updateLiveCoachAfterMove(before, move)
        }

        if (!checkAndFinishIfOver(after)) {
            triggerBotMove()
        }
    }

    private fun updateLiveCoachAfterMove(before: ChessPosition, move: ChessMove) {
        // Lightweight tactical note using pure geometry (never blocks bot move).
        val after = before.makeMoveCopy(move)
        val msg = when {
            after.isCheckmate() -> "Checkmate! Decisive finish."
            after.inCheck() -> "Check! Watch king escape squares."
            MoveClassifier.isGenuineNonPawnSacrifice(before, move) -> "Bold sacrifice — verify the follow-up tactics!"
            else -> null
        }
        if (msg != null) {
            _playState.update { it.copy(coachMessage = msg) }
        }
    }

    private fun triggerBotMove() {
        val cur = _playState.value
        if (!cur.gameActive) return
        botJob?.cancel()
        botJob = viewModelScope.launch {
            _playState.update { it.copy(engineThinking = true) }
            val cfg = _settings.value
            val targetElo = if (cur.useCustomElo) cur.customElo else cur.activeBot.elo
            val limit = if (cur.useCustomElo) targetElo < 2800 else cur.activeBot.limitStrength

            engine.applyConfig(
                EngineConfig(
                    threads = cfg.threads,
                    hashMb = cfg.hashMb,
                    multiPv = 1,
                    showWdl = true,
                    limitStrength = limit,
                    uciElo = targetElo,
                    useExp = cfg.useExp,
                    useNnue = cfg.useNnue
                )
            )

            val moveTime = if (limit) 600L else 1200L
            val res = engine.analyze(STARTPOS_FEN, cur.movesUci, depth = 0, movetimeMs = moveTime, multiPv = 1)
            val before = _playState.value.position
            val botMove = before.parseUci(res.bestMoveUci) ?: before.generateLegalMoves().firstOrNull()
            if (botMove == null || !_playState.value.gameActive) {
                _playState.update { it.copy(engineThinking = false) }
                return@launch
            }
            val san = before.toSan(botMove)
            val after = before.makeMoveCopy(botMove)
            sound.playMove(botMove, after.inCheck())

            val inc = _playState.value.timeControl.incSeconds
            _playState.update {
                it.copy(
                    position = after,
                    movesUci = it.movesUci + botMove.toUci(),
                    movesSan = it.movesSan + san,
                    whiteTimeSec = if (it.playerColor == Color.BLACK) it.whiteTimeSec + inc else it.whiteTimeSec,
                    blackTimeSec = if (it.playerColor == Color.WHITE) it.blackTimeSec + inc else it.blackTimeSec,
                    engineThinking = false,
                    statusText = "Your move"
                )
            }
            checkAndFinishIfOver(after)
        }
    }

    fun requestHint() {
        val cur = _playState.value
        if (!cur.gameActive || cur.engineThinking) return
        viewModelScope.launch {
            val cfg = _settings.value
            engine.applyConfig(
                EngineConfig(threads = cfg.threads, hashMb = cfg.hashMb, multiPv = 1, limitStrength = false, useNnue = cfg.useNnue)
            )
            val res = engine.analyze(STARTPOS_FEN, cur.movesUci, depth = 9, multiPv = 1)
            _playState.update { it.copy(hintMoveUci = res.bestMoveUci, coachMessage = "Hint: consider ${res.bestMoveUci}") }
        }
    }

    fun takebackBotMove() {
        val cur = _playState.value
        if (cur.movesUci.size < 2 || cur.engineThinking) return
        val newUci = cur.movesUci.dropLast(2)
        val newSan = cur.movesSan.dropLast(2)
        var pos = ChessPosition.startpos()
        for (u in newUci) {
            pos = pos.parseUci(u)?.let { pos.makeMoveCopy(it) } ?: break
        }
        _playState.update {
            it.copy(
                position = pos,
                movesUci = newUci,
                movesSan = newSan,
                hintMoveUci = null,
                statusText = "Took back move — your turn"
            )
        }
    }

    fun resignBotGame() {
        val cur = _playState.value
        if (!cur.gameActive) return
        val res = if (cur.playerColor == Color.WHITE) "0-1" else "1-0"
        finishBotGame(res, "You resigned")
    }

    private fun checkAndFinishIfOver(pos: ChessPosition): Boolean {
        return when {
            pos.isCheckmate() -> {
                val res = if (pos.sideToMove == Color.WHITE) "0-1" else "1-0"
                val text = if (pos.sideToMove == _playState.value.playerColor) "Checkmate — Bot wins" else "Checkmate — You win!"
                finishBotGame(res, text)
                true
            }
            pos.isStalemate() -> {
                finishBotGame("1/2-1/2", "Draw by stalemate")
                true
            }
            pos.isInsufficientMaterial() -> {
                finishBotGame("1/2-1/2", "Draw by insufficient material")
                true
            }
            pos.halfmoveClock >= 100 -> {
                finishBotGame("1/2-1/2", "Draw by 50-move rule")
                true
            }
            else -> false
        }
    }

    private fun finishBotGame(result: String, message: String) {
        engine.stop()
        botJob?.cancel()
        clockJob?.cancel()
        _playState.update {
            it.copy(gameActive = false, engineThinking = false, gameResult = result, statusText = message)
        }
    }

    fun buildCurrentBotPgn(): String {
        val st = _playState.value
        val white = if (st.playerColor == Color.WHITE) "You" else st.activeBot.name
        val black = if (st.playerColor == Color.BLACK) "You" else st.activeBot.name
        val res = st.gameResult ?: "*"
        val sb = StringBuilder()
        sb.appendLine("[Event \"ARCHON Offline Bot Game\"]")
        sb.appendLine("[Site \"ARCHON Android\"]")
        sb.appendLine("[White \"$white\"]")
        sb.appendLine("[Black \"$black\"]")
        sb.appendLine("[Result \"$res\"]")
        sb.appendLine()
        for (i in st.movesSan.indices) {
            if (i % 2 == 0) sb.append("${i / 2 + 1}. ")
            sb.append(st.movesSan[i]).append(' ')
        }
        sb.append(res)
        return sb.toString()
    }

    fun reviewCurrentBotGame() {
        val outcome = PgnFenParser.detectAndParse(buildCurrentBotPgn())
        val game = outcome.games.firstOrNull() ?: return
        val st = _playState.value
        val botColor = st.playerColor.opposite()
        val archonLost = (botColor == Color.WHITE && st.gameResult == "0-1") ||
            (botColor == Color.BLACK && st.gameResult == "1-0")
        startGameReview(game, source = "Bot (${st.activeBot.name})", isArchonLoss = archonLost)
    }

    fun saveBotGameToMemory() {
        val st = _playState.value
        if (st.movesUci.isEmpty()) return
        viewModelScope.launch {
            _brainBusy.value = true
            val botColor = st.playerColor.opposite()
            val learned = engine.teachFromGame(STARTPOS_FEN, st.movesUci, botColor, dropThresholdCp = 120, researchDepth = 8)
            engine.saveExpFile(expFile.absolutePath)
            withContext(Dispatchers.IO) {
                repository.insert(
                    SavedGameRecord(
                        title = "You vs ${st.activeBot.name}",
                        white = if (st.playerColor == Color.WHITE) "You" else st.activeBot.name,
                        black = if (st.playerColor == Color.BLACK) "You" else st.activeBot.name,
                        result = st.gameResult ?: "*",
                        opening = ecoTrie.findOpening(st.movesUci)?.name ?: "",
                        pgn = buildCurrentBotPgn(),
                        source = "Bot Game",
                        mistakeCount = learned,
                        isArchonLoss = true
                    )
                )
            }
            refreshSavedGames()
            _playState.update { it.copy(lastSavedMemoryCount = learned) }
            _brainBusy.value = false
            postBanner("Saved $learned learned corrections to archon.exp")
        }
    }

    // -------------------------------------------------------------------------
    // Tab 4: Analysis Board
    // -------------------------------------------------------------------------
    fun toggleAnalysisRun() {
        if (_analysisState.value.isRunning) stopAnalysis() else startAnalysis()
    }

    fun startAnalysis() {
        analysisJob?.cancel()
        val st = _analysisState.value
        analysisJob = viewModelScope.launch {
            val cfg = _settings.value
            engine.applyConfig(
                EngineConfig(
                    threads = cfg.threads,
                    hashMb = cfg.hashMb,
                    multiPv = st.multiPv,
                    showWdl = true,
                    limitStrength = false,
                    useExp = cfg.useExp,
                    useNnue = cfg.useNnue
                )
            )
            _analysisState.update { it.copy(isRunning = true) }
            val lineCollector = launch {
                engine.liveLines.collect { lines ->
                    _analysisState.update { it.copy(lines = lines) }
                }
            }
            try {
                engine.analyze(st.startFen, st.movesUci, depth = 0, movetimeMs = 0L, multiPv = st.multiPv)
            } finally {
                lineCollector.cancel()
                _analysisState.update { it.copy(isRunning = false) }
            }
        }
    }

    fun stopAnalysis() {
        engine.stop()
        analysisJob?.cancel()
        _analysisState.update { it.copy(isRunning = false) }
    }

    fun onAnalysisMove(move: ChessMove) {
        val wasRunning = _analysisState.value.isRunning
        if (wasRunning) stopAnalysis()
        val before = _analysisState.value.position
        val san = before.toSan(move)
        val after = before.makeMoveCopy(move)
        sound.playMove(move, after.inCheck())
        _analysisState.update {
            it.copy(
                position = after,
                movesUci = it.movesUci + move.toUci(),
                movesSan = it.movesSan + san,
                lines = emptyList()
            )
        }
        updateAnalysisOpening()
        if (wasRunning) startAnalysis()
    }

    fun playAnalysisUci(uci: String) {
        val mv = _analysisState.value.position.parseUci(uci) ?: return
        onAnalysisMove(mv)
    }

    fun undoAnalysisMove() {
        val cur = _analysisState.value
        if (cur.movesUci.isEmpty()) return
        val wasRunning = cur.isRunning
        if (wasRunning) stopAnalysis()
        val newUci = cur.movesUci.dropLast(1)
        val newSan = cur.movesSan.dropLast(1)
        var pos = ChessPosition.fromFen(cur.startFen) ?: ChessPosition.startpos()
        for (u in newUci) {
            pos = pos.parseUci(u)?.let { pos.makeMoveCopy(it) } ?: break
        }
        _analysisState.update {
            it.copy(position = pos, movesUci = newUci, movesSan = newSan, lines = emptyList())
        }
        updateAnalysisOpening()
        if (wasRunning) startAnalysis()
    }

    fun resetAnalysisBoard() {
        stopAnalysis()
        _analysisState.update {
            it.copy(
                startFen = STARTPOS_FEN,
                position = ChessPosition.startpos(),
                movesUci = emptyList(),
                movesSan = emptyList(),
                lines = emptyList(),
                userArrows = emptyList()
            )
        }
        updateAnalysisOpening()
    }

    fun setAnalysisMultiPv(pv: Int) {
        val clamped = pv.coerceIn(1, 3)
        val wasRunning = _analysisState.value.isRunning
        if (wasRunning) stopAnalysis()
        _analysisState.update { it.copy(multiPv = clamped) }
        if (wasRunning) startAnalysis()
    }

    fun toggleAnalysisFlip() {
        _analysisState.update { it.copy(flipped = !it.flipped) }
    }

    fun toggleAnalysisArrowMode() {
        _analysisState.update { it.copy(arrowMode = !it.arrowMode) }
    }

    fun toggleAnalysisUserArrow(from: Int, to: Int) {
        _analysisState.update { it.copy(userArrows = toggleArrowInList(it.userArrows, from, to)) }
    }

    private fun updateAnalysisOpening() {
        val st = _analysisState.value
        if (st.startFen != STARTPOS_FEN) {
            _analysisState.update { it.copy(openingName = "Custom Position", openingEco = "", explorerMoves = emptyList()) }
            return
        }
        val entry = ecoTrie.findOpening(st.movesUci)
        val cont = ecoTrie.continuations(st.movesUci, maxResults = 8)
        _analysisState.update {
            it.copy(
                openingName = entry?.name ?: if (st.movesUci.isEmpty()) "Starting Position" else "Out of Book",
                openingEco = entry?.eco ?: "",
                explorerMoves = cont
            )
        }
    }

    // -------------------------------------------------------------------------
    // Tab 5: Brain & Settings
    // -------------------------------------------------------------------------
    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        settingsStore.save(updated)
        sound.enabled = updated.soundEnabled
        engine.applyConfig(
            EngineConfig(
                threads = updated.threads,
                hashMb = updated.hashMb,
                multiPv = _analysisState.value.multiPv,
                showWdl = true,
                useExp = updated.useExp,
                useNnue = updated.useNnue
            )
        )
    }

    fun runBenchmark() {
        viewModelScope.launch {
            _brainBusy.value = true
            val nps = engine.benchmarkNps(depth = 7)
            _benchmarkNps.value = nps
            _brainBusy.value = false
            postBanner("NEON Benchmark: ${"%,d".format(nps)} NPS")
        }
    }

    fun learnFromSavedLossesNow() {
        viewModelScope.launch {
            _brainBusy.value = true
            val losses = withContext(Dispatchers.IO) {
                repository.getAll(limit = 30).filter { it.isArchonLoss || it.mistakeCount > 0 }
            }
            var totalLearned = 0
            for (rec in losses.take(10)) {
                val g = PgnFenParser.detectAndParse(rec.pgn).games.firstOrNull() ?: continue
                totalLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.WHITE, 150, 7)
                totalLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.BLACK, 150, 7)
            }
            engine.saveExpFile(expFile.absolutePath)
            _brainBusy.value = false
            postBanner("Learned $totalLearned corrections from ${losses.size.coerceAtMost(10)} games.")
        }
    }

    fun importCustomNnue(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _brainBusy.value = true
            try {
                val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes == null || bytes.isEmpty()) {
                    postBanner("Selected .nnue file is empty.")
                    return@launch
                }
                val ok = engine.loadNnueBytes(bytes, "custom.nnue")
                if (!ok) {
                    postBanner("Invalid .nnue file (failed \"ARCH\" magic or CRC32 check).")
                    return@launch
                }
                customNnueFile.writeBytes(bytes)
                withContext(Dispatchers.Main) {
                    updateSettings { it.copy(customNnuePath = customNnueFile.absolutePath, useNnue = true) }
                }
                postBanner("Loaded custom .nnue brain (${bytes.size / 1024} KB)!")
            } catch (e: Exception) {
                postBanner("Failed to import .nnue: ${e.message}")
            } finally {
                _brainBusy.value = false
            }
        }
    }

    fun setSyzygyFolderPath(path: String) {
        val cleaned = path.trim()
        val ok = engine.setSyzygyPath(cleaned)
        updateSettings { it.copy(syzygyPath = cleaned) }
        _analysisState.update {
            it.copy(
                syzygyStatus = when {
                    cleaned.isBlank() -> "Not configured"
                    ok -> "Active: ${File(cleaned).name}"
                    else -> "No .rtbw files at path"
                }
            )
        }
        postBanner(if (ok || cleaned.isBlank()) "Syzygy path updated." else "No readable Syzygy .rtbw files found.")
    }

    fun buildMistakeShareIntent(): Intent? {
        val bundle = repository.buildMistakePgnBundle()
        if (bundle.isBlank()) {
            postBanner("No saved games to export yet.")
            return null
        }
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "archon_mistakes.pgn")
        file.writeText(bundle, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/x-chess-pgn"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ARCHON Chess Mistake PGNs for NNUE Training")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun setBoardTheme(theme: BoardTheme) {
        updateSettings { it.copy(boardTheme = theme) }
    }

    private fun toggleArrowInList(list: List<BoardArrow>, from: Int, to: Int): List<BoardArrow> {
        val existing = list.indexOfFirst { it.fromSq == from && it.toSq == to }
        return if (existing >= 0) {
            list.toMutableList().also { it.removeAt(existing) }
        } else {
            list + BoardArrow(from, to, ComposeColor(0xCCFACC15), 0.14f)
        }
    }

    override fun onCleared() {
        super.onCleared()
        engine.close()
        sound.release()
    }
}
