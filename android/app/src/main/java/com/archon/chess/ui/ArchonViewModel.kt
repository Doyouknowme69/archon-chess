package com.archon.chess.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.archon.chess.analysis.DrillItem
import com.archon.chess.analysis.EcoOpeningTrie
import com.archon.chess.analysis.ExplorerMove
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
import com.archon.chess.net.GamePlatform
import com.archon.chess.net.ImportResult
import com.archon.chess.net.OnlineGameImporter
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourse
import com.archon.chess.openings.OpeningLine
import com.archon.chess.openings.OpeningMode
import com.archon.chess.openings.OpeningTrainerState
import com.archon.chess.openings.PracticeStyle
import com.archon.chess.pgn.InputKind
import com.archon.chess.pgn.ParseOutcome
import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.theme.BoardTheme
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(val label: String) {
    HOME("Home"),
    PLAY("Play"),
    OPENINGS("Openings"),
    REVIEW("Review"),
    BRAIN("Brain"),
    ANALYZE("Analyze") // Accessed cleanly from Home / Review (keeps bottom bar spacious at 5 tabs)
}

@Immutable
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

@Immutable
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

@Immutable
data class OnlineSyncProgress(
    val running: Boolean = false,
    val currentGame: Int = 0,
    val totalGames: Int = 0,
    val statusText: String = "",
    val learnedCount: Int = 0,
    val error: String? = null
) {
    val fraction: Float
        get() = if (totalGames <= 0) 0f else (currentGame.toFloat() / totalGames.toFloat()).coerceIn(0f, 1f)
}

class ArchonViewModel(application: Application) : AndroidViewModel(application) {
    private val settingsStore = SettingsStore(application)
    private val repository = SavedGamesRepository(application)
    private val sound = SoundController(application)
    private val engine = ArchonEngine()

    private var ecoTrie = EcoOpeningTrie()
    private var activeReviewEngine: GameReviewEngine = GameReviewEngine(engine, ecoTrie)

    private val expFile = File(application.filesDir, "archon.exp")
    private val customNnueFile = File(application.filesDir, "custom.nnue")

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _settings = MutableStateFlow(settingsStore.load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _engineReady = MutableStateFlow(false)
    val engineReady: StateFlow<Boolean> = _engineReady.asStateFlow()

    // PGN / FEN Import (inside Review tab)
    private val _showReviewImport = MutableStateFlow(false)
    val showReviewImport: StateFlow<Boolean> = _showReviewImport.asStateFlow()

    private val _pasteInput = MutableStateFlow("")
    val pasteInput: StateFlow<String> = _pasteInput.asStateFlow()

    private val _parseOutcome = MutableStateFlow(ParseOutcome(InputKind.EMPTY))
    val parseOutcome: StateFlow<ParseOutcome> = _parseOutcome.asStateFlow()

    private val _importedGames = MutableStateFlow<List<ParsedGame>>(emptyList())
    val importedGames: StateFlow<List<ParsedGame>> = _importedGames.asStateFlow()

    private val _importBusy = MutableStateFlow(false)
    val importBusy: StateFlow<Boolean> = _importBusy.asStateFlow()

    private val _savedGames = MutableStateFlow<List<SavedGameRecord>>(emptyList())
    val savedGames: StateFlow<List<SavedGameRecord>> = _savedGames.asStateFlow()

    // Review
    private val _reviewProgress = MutableStateFlow(ReviewProgress())
    val reviewProgress: StateFlow<ReviewProgress> = _reviewProgress.asStateFlow()

    private val _reviewState = MutableStateFlow(ReviewUiState())
    val reviewState: StateFlow<ReviewUiState> = _reviewState.asStateFlow()

    // Play (Bots / Engine / Pass & Play)
    private val _playState = MutableStateFlow(PlayState())
    val playState: StateFlow<PlayState> = _playState.asStateFlow()

    private val _lowTimeHapticTick = MutableStateFlow(0)
    val lowTimeHapticTick: StateFlow<Int> = _lowTimeHapticTick.asStateFlow()

    // Opening Courses Trainer
    private val _openingState = MutableStateFlow(OpeningTrainerState())
    val openingState: StateFlow<OpeningTrainerState> = _openingState.asStateFlow()

    // Analysis Board
    private val _analysisState = MutableStateFlow(AnalysisState())
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    // Brain, Settings & Lichess/Chess.com Auto-Learn Sync
    val nnueInfo: StateFlow<String> = engine.nnueInfo
    val expCount: StateFlow<Long> = engine.expCount
    private val _benchmarkNps = MutableStateFlow<Long?>(null)
    val benchmarkNps: StateFlow<Long?> = _benchmarkNps.asStateFlow()
    private val _brainBusy = MutableStateFlow(false)
    val brainBusy: StateFlow<Boolean> = _brainBusy.asStateFlow()
    private val _syncProgress = MutableStateFlow(OnlineSyncProgress())
    val syncProgress: StateFlow<OnlineSyncProgress> = _syncProgress.asStateFlow()

    private var analysisJob: Job? = null
    private var reviewJob: Job? = null
    private var botJob: Job? = null
    private var clockJob: Job? = null
    private var previewJob: Job? = null
    private var openingJob: Job? = null
    private var syncJob: Job? = null
    private var lastLowTimeWarnSec = -1

    init {
        sound.enabled = _settings.value.soundEnabled
        bootstrapAssetsAndStorage()
        refreshSavedGames()
    }

    private fun bootstrapAssetsAndStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val s = _settings.value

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

            if (expFile.exists()) {
                engine.loadExpFile(expFile.absolutePath)
            } else {
                engine.saveExpFile(expFile.absolutePath)
            }

            if (s.syzygyPath.isNotBlank()) {
                val active = engine.setSyzygyPath(s.syzygyPath)
                _analysisState.update {
                    it.copy(syzygyStatus = if (active) "Active: ${File(s.syzygyPath).name}" else "No .rtbw files found")
                }
            }

            try {
                val ecoJson = app.assets.open("eco_openings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                ecoTrie = EcoOpeningTrie.fromCompactJson(ecoJson)
                activeReviewEngine = GameReviewEngine(engine, ecoTrie)
                updateAnalysisOpening()
            } catch (_: Exception) {
                // Keep empty Trie safely if asset missing
            }

            engine.refreshStatus()
            _engineReady.value = engine.isAvailable
        }
    }

    fun selectTab(tab: AppTab) {
        if (_selectedTab.value == AppTab.ANALYZE && tab != AppTab.ANALYZE) {
            stopAnalysis()
        }
        _selectedTab.value = tab
    }

    fun openPlayMode(mode: PlayMode) {
        setPlayMode(mode)
        selectTab(AppTab.PLAY)
    }

    fun openReviewImport() {
        _showReviewImport.value = true
        selectTab(AppTab.REVIEW)
    }

    fun toggleReviewImport(show: Boolean? = null) {
        _showReviewImport.value = show ?: !_showReviewImport.value
    }

    fun quickPlay() {
        selectTab(AppTab.PLAY)
        if (!_playState.value.gameActive) {
            setPlayMode(PlayMode.BOTS)
            startNewPlayGame()
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private fun postBanner(msg: String) {
        _statusBanner.value = msg
    }

    // -------------------------------------------------------------------------
    // Paste / Import (inside Review tab)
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
    // Game Review
    // -------------------------------------------------------------------------
    fun startGameReview(game: ParsedGame, source: String = "Paste", existingId: Long? = null, isArchonLoss: Boolean = false) {
        reviewJob?.cancel()
        stopAnalysis()
        _showReviewImport.value = false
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
            } catch (e: CancellationException) {
                throw e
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

    fun reviewStep(delta: Int) = reviewJumpToPly(_reviewState.value.currentPly + delta)
    fun toggleReviewFlip() = _reviewState.update { it.copy(flipped = !it.flipped) }
    fun toggleReviewGraph() = _reviewState.update { it.copy(showEvalGraph = !it.showEvalGraph) }
    fun toggleReviewArrowMode() = _reviewState.update { it.copy(arrowMode = !it.arrowMode) }
    fun toggleReviewUserArrow(from: Int, to: Int) =
        _reviewState.update { st -> st.copy(userArrows = toggleArrowInList(st.userArrows, from, to)) }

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
                it.copy(drillFeedback = "$attemptedSan isn't best. Hint: ${item.hint}. Try again.")
            }
        }
    }

    // -------------------------------------------------------------------------
    // Play (Bots / Engine / Pass & Play)
    // -------------------------------------------------------------------------
    fun setPlayMode(mode: PlayMode) {
        val cur = _playState.value
        if (cur.mode == mode) return
        botJob?.cancel()
        clockJob?.cancel()
        engine.stop()
        _playState.update {
            it.copy(
                mode = mode,
                gameActive = false,
                engineThinking = false,
                paused = false,
                gameResult = null,
                resultReason = null,
                showResultModal = false,
                hintMoveUci = null,
                coachMessage = null,
                botSpeech = null,
                flipped = if (mode == PlayMode.PASS_AND_PLAY) false else it.flipped,
                statusText = when (mode) {
                    PlayMode.BOTS -> "Pick a bot to configure your match"
                    PlayMode.ENGINE -> "Configure ARCHON NNUE sparring"
                    PlayMode.PASS_AND_PLAY -> "Set names, clock & orientation"
                }
            )
        }
    }

    fun setBotCategory(cat: BotCategory) = _playState.update { it.copy(botCategory = cat) }
    fun selectBotPreset(preset: BotPreset) = _playState.update { it.copy(activeBot = preset) }
    fun setCustomBotElo(elo: Int) {
        val clamped = elo.coerceIn(500, 2850)
        _playState.update { it.copy(customElo = clamped) }
        updateSettings { it.copy(botElo = clamped) }
    }
    fun setSidePreference(pref: SidePreference) = _playState.update { it.copy(sidePreference = pref) }
    fun setSelectedOpening(openingId: String) = _playState.update { it.copy(selectedOpeningId = openingId) }
    fun setCustomFenInput(fen: String) = _playState.update { it.copy(customFenInput = fen) }
    fun setShowLiveEvalBar(enabled: Boolean) = _playState.update { it.copy(showLiveEvalBar = enabled) }

    fun selectTimeControl(tc: TimeControlPreset) {
        _playState.update {
            it.copy(timeControl = tc, whiteTimeMs = tc.initialMs, blackTimeMs = tc.initialMs)
        }
    }

    fun setOrientationMode(mode: OrientationMode) {
        _playState.update { st ->
            val flipped = when (mode) {
                OrientationMode.FACE_TO_FACE, OrientationMode.FIXED -> false
                OrientationMode.AUTO_FLIP -> st.gameActive && st.position.sideToMove == Color.BLACK
            }
            st.copy(orientationMode = mode, flipped = flipped)
        }
    }

    fun setPlayerNames(white: String, black: String) {
        _playState.update {
            it.copy(
                whitePlayerName = white.ifBlank { "White" }.take(18),
                blackPlayerName = black.ifBlank { "Black" }.take(18)
            )
        }
    }

    fun togglePlayFlip() = _playState.update { it.copy(flipped = !it.flipped) }
    fun togglePausePlay() = _playState.update { if (!it.gameActive) it else it.copy(paused = !it.paused) }
    fun dismissResultModal() = _playState.update { it.copy(showResultModal = false) }

    fun startBotMatch(bot: BotPreset, sidePref: SidePreference, timeControl: TimeControlPreset) {
        botJob?.cancel()
        clockJob?.cancel()
        engine.stop()
        engine.newGame()
        lastLowTimeWarnSec = -1

        val next = PlaySessionLogic.configureBotMatch(
            state = _playState.value,
            bot = bot,
            sidePref = sidePref,
            timeControl = timeControl,
            randomWhite = Random.nextBoolean()
        )
        _playState.value = next
        _selectedTab.value = AppTab.PLAY
        startClockLoop()
        if (next.position.sideToMove != next.playerColor) {
            triggerBotMove()
        }
    }

    fun startNewPlayGame() {
        val st = _playState.value
        if (st.mode == PlayMode.BOTS) {
            startBotMatch(st.activeBot, st.sidePreference, st.timeControl)
            return
        }
        botJob?.cancel()
        clockJob?.cancel()
        engine.stop()
        engine.newGame()
        lastLowTimeWarnSec = -1

        val tc = st.timeControl
        val resolvedColor = if (st.mode == PlayMode.PASS_AND_PLAY) Color.WHITE else {
            PlaySessionLogic.resolveSidePreference(st.sidePreference, Random.nextBoolean())
        }

        var startFen = STARTPOS_FEN
        var initUci = emptyList<String>()
        var initSan = emptyList<String>()
        var startPos = ChessPosition.startpos()

        if (st.mode == PlayMode.ENGINE) {
            val trimmedFen = st.customFenInput.trim()
            if (trimmedFen.isNotEmpty()) {
                val parsed = ChessPosition.fromFen(trimmedFen)
                if (parsed == null) postBanner("Invalid starting FEN — using standard position.")
                else {
                    startFen = trimmedFen
                    startPos = parsed
                }
            } else {
                val opening = ENGINE_OPENINGS.firstOrNull { it.id == st.selectedOpeningId }
                if (opening != null && opening.movesUci.isNotEmpty()) {
                    var tmp = ChessPosition.startpos()
                    val uList = mutableListOf<String>()
                    val sList = mutableListOf<String>()
                    for (u in opening.movesUci) {
                        val m = tmp.parseUci(u) ?: break
                        sList.add(tmp.toSan(m))
                        uList.add(m.toUci())
                        tmp = tmp.makeMoveCopy(m)
                    }
                    startPos = tmp
                    initUci = uList
                    initSan = sList
                }
            }
        }

        val flipped = when {
            st.mode == PlayMode.PASS_AND_PLAY && st.orientationMode == OrientationMode.AUTO_FLIP ->
                startPos.sideToMove == Color.BLACK
            st.mode == PlayMode.PASS_AND_PLAY -> false
            else -> resolvedColor == Color.BLACK
        }
        val engineToMove = (st.mode != PlayMode.PASS_AND_PLAY) && (startPos.sideToMove != resolvedColor)

        _playState.value = st.copy(
            startFen = startFen,
            initialMovesUci = initUci,
            position = startPos,
            movesUci = initUci,
            movesSan = initSan,
            playerColor = resolvedColor,
            whiteTimeMs = tc.initialMs,
            blackTimeMs = tc.initialMs,
            paused = false,
            gameActive = true,
            engineThinking = false,
            gameResult = null,
            resultReason = null,
            showResultModal = false,
            showDrawOfferDialog = false,
            drawOfferedBy = null,
            hintMoveUci = null,
            coachMessage = null,
            liveEvalWhite = EvalScore(0),
            botSpeech = null,
            lastSavedMemoryCount = null,
            flipped = flipped,
            statusText = when {
                st.mode == PlayMode.PASS_AND_PLAY -> "${if (startPos.sideToMove == Color.WHITE) st.whitePlayerName else st.blackPlayerName} to move"
                engineToMove -> "ARCHON is thinking"
                else -> "Your move"
            }
        )

        startClockLoop()
        if (engineToMove) triggerBotMove()
    }

    private fun startClockLoop() {
        clockJob?.cancel()
        if (_playState.value.timeControl == TimeControlPreset.UNLIMITED) return
        clockJob = viewModelScope.launch {
            var lastWallMs = System.currentTimeMillis()
            while (_playState.value.gameActive) {
                val cur = _playState.value
                val activeMs = if (cur.position.sideToMove == Color.WHITE) cur.whiteTimeMs else cur.blackTimeMs
                delay(if (activeMs in 1..20_000L) 100L else 250L)
                val now = System.currentTimeMillis()
                val delta = (now - lastWallMs).coerceIn(0L, 1000L)
                lastWallMs = now

                val beforeTick = _playState.value
                if (!beforeTick.gameActive || beforeTick.paused) continue
                val afterTick = PlaySessionLogic.tickClock(beforeTick, delta)
                _playState.value = afterTick

                val remMs = if (afterTick.position.sideToMove == Color.WHITE) afterTick.whiteTimeMs else afterTick.blackTimeMs
                if (afterTick.gameActive && remMs in 1..20_000L && _settings.value.hapticsEnabled) {
                    val sec = ((remMs + 999L) / 1000L).toInt()
                    if (sec != lastLowTimeWarnSec && sec <= 20) {
                        lastLowTimeWarnSec = sec
                        _lowTimeHapticTick.value += 1
                    }
                }
                if (!afterTick.gameActive) break
            }
        }
    }

    fun onPlayerBotMove(move: ChessMove) {
        val before = _playState.value.position
        val outcome = PlaySessionLogic.applyHumanMove(_playState.value, move)
        if (!outcome.accepted) return

        _playState.value = outcome.state
        outcome.move?.let { sound.playMove(it, outcome.givesCheck) }

        if (_settings.value.liveCoachEnabled && outcome.state.mode != PlayMode.PASS_AND_PLAY && outcome.move != null) {
            updateLiveCoachAfterMove(before, outcome.move)
        }
        if (!outcome.state.gameActive) {
            clockJob?.cancel()
            return
        }
        if (outcome.shouldTriggerEngine) triggerBotMove()
    }

    private fun updateLiveCoachAfterMove(before: ChessPosition, move: ChessMove) {
        val after = before.makeMoveCopy(move)
        val msg = when {
            after.isCheckmate() -> "Checkmate! Decisive finish."
            after.inCheck() -> "Check — mind the king's escape squares."
            MoveClassifier.isGenuineNonPawnSacrifice(before, move) -> "Bold sacrifice — verify the follow-up tactics."
            else -> null
        }
        if (msg != null) _playState.update { it.copy(coachMessage = msg) }
    }

    private fun triggerBotMove() {
        val snap = _playState.value
        if (!snap.gameActive || snap.mode == PlayMode.PASS_AND_PLAY) return
        botJob?.cancel()
        botJob = viewModelScope.launch {
            _playState.update { it.copy(engineThinking = true) }
            try {
                val cfg = _settings.value
                val isBots = snap.mode == PlayMode.BOTS
                val targetElo = if (isBots) snap.activeBot.elo.coerceAtMost(2800) else snap.customElo.coerceAtMost(2800)
                val limit = if (isBots) snap.activeBot.limitStrength else (targetElo < 2800)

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

                val moveTime = if (limit) 520L else 1000L
                val searchRes = engine.analyze(snap.startFen, snap.movesUci, depth = 0, movetimeMs = moveTime, multiPv = 1)
                val current = _playState.value
                if (!current.gameActive || current.mode == PlayMode.PASS_AND_PLAY) return@launch

                val topLine = searchRes.lines.firstOrNull()
                val whiteEval = if (topLine != null) {
                    if (current.position.sideToMove == Color.WHITE) topLine.eval else topLine.eval.negated()
                } else current.liveEvalWhite

                val outcome = PlaySessionLogic.applyEngineMove(current, searchRes.bestMoveUci)
                _playState.value = outcome.state.copy(liveEvalWhite = whiteEval)
                if (outcome.accepted && outcome.move != null) {
                    sound.playMove(outcome.move, outcome.givesCheck)
                }
                if (!outcome.state.gameActive) clockJob?.cancel()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _playState.update { it.copy(statusText = "Engine paused — your move") }
            } finally {
                _playState.update { it.copy(engineThinking = false) }
            }
        }
    }

    fun requestHint() {
        val cur = _playState.value
        if (!cur.gameActive || cur.engineThinking || cur.mode == PlayMode.PASS_AND_PLAY) return
        viewModelScope.launch {
            val cfg = _settings.value
            engine.applyConfig(
                EngineConfig(threads = cfg.threads, hashMb = cfg.hashMb, multiPv = 1, limitStrength = false, useNnue = cfg.useNnue)
            )
            val res = engine.analyze(cur.startFen, cur.movesUci, depth = 9, multiPv = 1)
            _playState.update { it.copy(hintMoveUci = res.bestMoveUci, coachMessage = "Hint: consider ${res.bestMoveUci}") }
        }
    }

    fun takebackBotMove() {
        val cur = _playState.value
        if (cur.engineThinking) return
        val dropCount = if (cur.mode == PlayMode.PASS_AND_PLAY) 1 else 2
        if (cur.movesUci.size < dropCount) return
        val newUci = cur.movesUci.dropLast(dropCount)
        val newSan = cur.movesSan.dropLast(dropCount)
        var pos = ChessPosition.fromFen(cur.startFen) ?: ChessPosition.startpos()
        for (u in newUci) {
            pos = pos.parseUci(u)?.let { pos.makeMoveCopy(it) } ?: break
        }
        val flipped = if (cur.mode == PlayMode.PASS_AND_PLAY && cur.orientationMode == OrientationMode.AUTO_FLIP) {
            pos.sideToMove == Color.BLACK
        } else cur.flipped
        _playState.update {
            it.copy(
                position = pos,
                movesUci = newUci,
                movesSan = newSan,
                hintMoveUci = null,
                flipped = flipped,
                gameActive = true,
                gameResult = null,
                resultReason = null,
                showResultModal = false,
                statusText = if (it.mode == PlayMode.PASS_AND_PLAY) {
                    "Undid move — ${if (pos.sideToMove == Color.WHITE) it.whitePlayerName else it.blackPlayerName} to move"
                } else "Took back move — your turn"
            )
        }
    }

    fun offerDraw() {
        val cur = _playState.value
        if (!cur.gameActive) return
        if (cur.mode == PlayMode.PASS_AND_PLAY) {
            _playState.update { it.copy(showDrawOfferDialog = true, drawOfferedBy = cur.position.sideToMove) }
        } else {
            finishPlayGame("1/2-1/2", "Draw by mutual agreement")
        }
    }

    fun respondDrawOffer(accept: Boolean) {
        _playState.update { it.copy(showDrawOfferDialog = false, drawOfferedBy = null) }
        if (accept) finishPlayGame("1/2-1/2", "Draw by mutual agreement")
    }

    fun resignBotGame() {
        val cur = _playState.value
        if (!cur.gameActive) return
        if (cur.mode == PlayMode.PASS_AND_PLAY) {
            val resigner = cur.position.sideToMove
            val res = if (resigner == Color.WHITE) "0-1" else "1-0"
            val winnerName = if (resigner == Color.WHITE) cur.blackPlayerName else cur.whitePlayerName
            finishPlayGame(res, "$winnerName wins by resignation")
        } else {
            finishPlayGame(if (cur.playerColor == Color.WHITE) "0-1" else "1-0", "You resigned")
        }
    }

    private fun finishPlayGame(result: String, message: String) {
        engine.stop()
        botJob?.cancel()
        clockJob?.cancel()
        _playState.update {
            it.copy(
                gameActive = false,
                engineThinking = false,
                paused = false,
                gameResult = result,
                resultReason = message,
                showResultModal = true,
                statusText = message
            )
        }
    }

    fun buildCurrentBotPgn(): String {
        val st = _playState.value
        val (white, black, event) = when (st.mode) {
            PlayMode.PASS_AND_PLAY -> Triple(st.whitePlayerName, st.blackPlayerName, "ARCHON Pass & Play")
            PlayMode.ENGINE -> Triple(
                if (st.playerColor == Color.WHITE) "You" else "ARCHON (${st.customElo})",
                if (st.playerColor == Color.BLACK) "You" else "ARCHON (${st.customElo})",
                "ARCHON Engine Sparring"
            )
            PlayMode.BOTS -> Triple(
                if (st.playerColor == Color.WHITE) "You" else st.activeBot.name,
                if (st.playerColor == Color.BLACK) "You" else st.activeBot.name,
                "ARCHON Bot Match"
            )
        }
        val res = st.gameResult ?: "*"
        val sb = StringBuilder()
        sb.appendLine("[Event \"$event\"]")
        sb.appendLine("[Site \"ARCHON Android\"]")
        sb.appendLine("[White \"$white\"]")
        sb.appendLine("[Black \"$black\"]")
        sb.appendLine("[Result \"$res\"]")
        if (st.startFen != STARTPOS_FEN) {
            sb.appendLine("[SetUp \"1\"]")
            sb.appendLine("[FEN \"${st.startFen}\"]")
        }
        sb.appendLine()
        for (i in st.movesSan.indices) {
            if (i % 2 == 0) sb.append("${i / 2 + 1}. ")
            sb.append(st.movesSan[i]).append(' ')
        }
        sb.append(res)
        return sb.toString()
    }

    fun reviewCurrentBotGame() {
        val game = PgnFenParser.detectAndParse(buildCurrentBotPgn()).games.firstOrNull() ?: return
        val st = _playState.value
        val botColor = st.playerColor.opposite()
        val archonLost = st.mode != PlayMode.PASS_AND_PLAY && (
            (botColor == Color.WHITE && st.gameResult == "0-1") ||
                (botColor == Color.BLACK && st.gameResult == "1-0")
            )
        val sourceLabel = when (st.mode) {
            PlayMode.PASS_AND_PLAY -> "Pass & Play"
            PlayMode.ENGINE -> "Engine (${st.customElo})"
            PlayMode.BOTS -> "Bot (${st.activeBot.name})"
        }
        _playState.update { it.copy(showResultModal = false) }
        startGameReview(game, source = sourceLabel, isArchonLoss = archonLost)
    }

    fun saveBotGameToMemory() {
        val st = _playState.value
        if (st.movesUci.isEmpty()) return
        viewModelScope.launch {
            _brainBusy.value = true
            val botColor = st.playerColor.opposite()
            val learned = engine.teachFromGame(st.startFen, st.movesUci, botColor, dropThresholdCp = 120, researchDepth = 8)
            engine.saveExpFile(expFile.absolutePath)
            val rivalName = if (st.mode == PlayMode.BOTS) st.activeBot.name else "ARCHON (${st.customElo})"
            withContext(Dispatchers.IO) {
                repository.insert(
                    SavedGameRecord(
                        title = "You vs $rivalName",
                        white = if (st.playerColor == Color.WHITE) "You" else rivalName,
                        black = if (st.playerColor == Color.BLACK) "You" else rivalName,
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
            postBanner("Saved $learned corrections to archon.exp")
        }
    }

    // -------------------------------------------------------------------------
    // Opening Courses (Learn + Rating-Controlled Practice / Live Sparring)
    // -------------------------------------------------------------------------
    fun setOpeningSide(side: Color) = _openingState.update { it.copy(selectedSide = side) }
    fun setOpeningCategory(category: OpeningCategory?) = _openingState.update { it.copy(selectedCategory = category) }
    fun setOpeningMode(mode: OpeningMode) {
        openingJob?.cancel()
        _openingState.update {
            it.copy(mode = mode, sparringStarted = false, showHint = mode == OpeningMode.LEARN)
        }
        val cur = _openingState.value
        if (cur.activeCourse != null && cur.activeLine != null) {
            startOpeningLine(cur.activeCourse, cur.activeLine, mode)
        }
    }
    fun setPracticeStyle(style: PracticeStyle) = _openingState.update { it.copy(practiceStyle = style) }
    fun setPracticeElo(elo: Int) = _openingState.update { it.copy(practiceElo = elo.coerceIn(600, 2800)) }
    fun closeActiveOpening() {
        openingJob?.cancel()
        _openingState.update { it.copy(activeCourse = null, activeLine = null, sparringStarted = false) }
    }
    fun toggleOpeningHint() = _openingState.update { it.copy(showHint = !it.showHint) }

    fun startOpeningLine(course: OpeningCourse, line: OpeningLine, mode: OpeningMode = _openingState.value.mode) {
        openingJob?.cancel()
        val startPos = ChessPosition.startpos()
        val feedback = if (mode == OpeningMode.LEARN) {
            line.steps.firstOrNull()?.let { first ->
                if (course.side == Color.WHITE) first.note else "Opponent's opening move playing..."
            } ?: "Follow the highlighted move."
        } else {
            if (course.side == Color.WHITE) "Play White's opening move from memory."
            else "Opponent plays move 1..."
        }
        _openingState.update {
            it.copy(
                activeCourse = course,
                activeLine = line,
                mode = mode,
                sparringStarted = false,
                engineThinking = false,
                position = startPos,
                movesUci = emptyList(),
                movesSan = emptyList(),
                stepIndex = 0,
                attempts = 0,
                correctAttempts = 0,
                showHint = (mode == OpeningMode.LEARN),
                lineCompleted = false,
                feedback = feedback
            )
        }
        if (course.side == Color.BLACK) {
            autoPlayOpeningOpponentStep()
        }
    }

    private fun autoPlayOpeningOpponentStep() {
        val cur = _openingState.value
        val line = cur.activeLine ?: return
        val step = line.steps.getOrNull(cur.stepIndex) ?: return
        openingJob?.cancel()
        openingJob = viewModelScope.launch {
            delay(380)
            val now = _openingState.value
            val mv = now.position.parseUci(step.uci) ?: return@launch
            val san = now.position.toSan(mv)
            val after = now.position.makeMoveCopy(mv)
            sound.playMove(mv, after.inCheck())
            val nextIdx = now.stepIndex + 1
            val nextStep = line.steps.getOrNull(nextIdx)
            val done = nextStep == null
            if (done) markLineMastered(line.id)
            _openingState.update {
                it.copy(
                    position = after,
                    movesUci = it.movesUci + mv.toUci(),
                    movesSan = it.movesSan + san,
                    stepIndex = nextIdx,
                    lineCompleted = done,
                    feedback = when {
                        done -> "Line mastered! ${if (it.mode == OpeningMode.PRACTICE && it.practiceStyle == PracticeStyle.LIVE_SPARRING) "Ready to spar!" else "Try the next line or Practice mode."}"
                        it.mode == OpeningMode.LEARN -> "Opponent played $san. Your move: ${nextStep?.note.orEmpty()}"
                        else -> "Opponent played $san. Your turn!"
                    }
                )
            }
            if (done && _openingState.value.mode == OpeningMode.PRACTICE && _openingState.value.practiceStyle == PracticeStyle.LIVE_SPARRING) {
                triggerOpeningSparringReplyIfNeeded()
            }
        }
    }

    fun onOpeningUserMove(move: ChessMove) {
        val st = _openingState.value
        val course = st.activeCourse ?: return
        val line = st.activeLine ?: return
        if (st.engineThinking) return

        // If already in Live Sparring beyond theory, delegate to engine sparring.
        if (st.sparringStarted) {
            if (st.position.sideToMove != course.side) return
            val san = st.position.toSan(move)
            val after = st.position.makeMoveCopy(move)
            sound.playMove(move, after.inCheck())
            _openingState.update {
                it.copy(
                    position = after,
                    movesUci = it.movesUci + move.toUci(),
                    movesSan = it.movesSan + san,
                    feedback = "Live sparring at Elo ${it.practiceElo}..."
                )
            }
            triggerOpeningSparringReplyIfNeeded()
            return
        }

        val expected = line.steps.getOrNull(st.stepIndex) ?: return
        if (st.position.sideToMove != course.side) return

        if (move.toUci() == expected.uci) {
            val san = st.position.toSan(move)
            val after = st.position.makeMoveCopy(move)
            sound.playMove(move, after.inCheck())
            val nextIdx = st.stepIndex + 1
            val done = nextIdx >= line.steps.size
            if (done) markLineMastered(line.id)
            _openingState.update {
                it.copy(
                    position = after,
                    movesUci = it.movesUci + move.toUci(),
                    movesSan = it.movesSan + san,
                    stepIndex = nextIdx,
                    attempts = it.attempts + 1,
                    correctAttempts = it.correctAttempts + 1,
                    streak = it.streak + 1,
                    lineCompleted = done,
                    showHint = (it.mode == OpeningMode.LEARN),
                    feedback = if (done) {
                        if (it.mode == OpeningMode.PRACTICE && it.practiceStyle == PracticeStyle.LIVE_SPARRING) {
                            "Theory complete ($san)! Entering Live Sparring at Elo ${it.practiceElo}."
                        } else {
                            "Line mastered! Great move: ${expected.note}"
                        }
                    } else {
                        "Correct — $san! ${expected.note}"
                    }
                )
            }
            if (!done) {
                autoPlayOpeningOpponentStep()
            } else if (st.mode == OpeningMode.PRACTICE && st.practiceStyle == PracticeStyle.LIVE_SPARRING) {
                _openingState.update { it.copy(sparringStarted = true) }
                triggerOpeningSparringReplyIfNeeded()
            }
        } else {
            val attemptedSan = st.position.toSan(move)
            val expectedSan = st.position.parseUci(expected.uci)?.let { st.position.toSan(it) } ?: expected.uci
            _openingState.update {
                it.copy(
                    attempts = it.attempts + 1,
                    streak = 0,
                    showHint = true,
                    feedback = if (it.mode == OpeningMode.LEARN) {
                        "Try $expectedSan instead — ${expected.note}"
                    } else {
                        "$attemptedSan isn't the line move. Look at the highlighted square ($expectedSan): ${expected.note}"
                    }
                )
            }
        }
    }

    private fun triggerOpeningSparringReplyIfNeeded() {
        val cur = _openingState.value
        val course = cur.activeCourse ?: return
        if (cur.position.sideToMove == course.side) return
        if (cur.position.isCheckmate() || cur.position.isStalemate()) return
        openingJob?.cancel()
        openingJob = viewModelScope.launch {
            _openingState.update { it.copy(engineThinking = true, sparringStarted = true) }
            try {
                val cfg = _settings.value
                val elo = cur.practiceElo
                engine.applyConfig(
                    EngineConfig(
                        threads = cfg.threads,
                        hashMb = cfg.hashMb,
                        multiPv = 1,
                        limitStrength = elo < 2800,
                        uciElo = elo,
                        useExp = cfg.useExp,
                        useNnue = cfg.useNnue
                    )
                )
                val res = engine.analyze(STARTPOS_FEN, cur.movesUci, depth = 0, movetimeMs = 520L, multiPv = 1)
                val now = _openingState.value
                val mv = now.position.parseUci(res.bestMoveUci) ?: now.position.generateLegalMoves().firstOrNull()
                    ?: return@launch
                val san = now.position.toSan(mv)
                val after = now.position.makeMoveCopy(mv)
                sound.playMove(mv, after.inCheck())
                _openingState.update {
                    it.copy(
                        position = after,
                        movesUci = it.movesUci + mv.toUci(),
                        movesSan = it.movesSan + san,
                        feedback = "ARCHON ($elo) played $san. Your move."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _openingState.update { it.copy(engineThinking = false) }
            }
        }
    }

    fun continueOpeningInFullMatch() {
        val st = _openingState.value
        val course = st.activeCourse ?: return
        botJob?.cancel()
        clockJob?.cancel()
        openingJob?.cancel()
        engine.stop()

        _playState.value = _playState.value.copy(
            mode = PlayMode.ENGINE,
            startFen = STARTPOS_FEN,
            initialMovesUci = st.movesUci,
            position = st.position,
            movesUci = st.movesUci,
            movesSan = st.movesSan,
            playerColor = course.side,
            customElo = st.practiceElo,
            timeControl = TimeControlPreset.RAPID_10_0,
            whiteTimeMs = TimeControlPreset.RAPID_10_0.initialMs,
            blackTimeMs = TimeControlPreset.RAPID_10_0.initialMs,
            flipped = course.side == Color.BLACK,
            gameActive = true,
            engineThinking = false,
            paused = false,
            gameResult = null,
            resultReason = null,
            showResultModal = false,
            statusText = if (st.position.sideToMove == course.side) "Your move (Elo ${st.practiceElo})" else "ARCHON is thinking"
        )
        _selectedTab.value = AppTab.PLAY
        startClockLoop()
        if (st.position.sideToMove != course.side) triggerBotMove()
    }

    private fun markLineMastered(lineId: String) {
        if (lineId in _settings.value.masteredLineIds) return
        updateSettings { it.copy(masteredLineIds = it.masteredLineIds + lineId) }
    }

    // -------------------------------------------------------------------------
    // Analysis Board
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
        _analysisState.value.position.parseUci(uci)?.let(::onAnalysisMove)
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

    fun toggleAnalysisFlip() = _analysisState.update { it.copy(flipped = !it.flipped) }
    fun toggleAnalysisArrowMode() = _analysisState.update { it.copy(arrowMode = !it.arrowMode) }
    fun toggleAnalysisUserArrow(from: Int, to: Int) =
        _analysisState.update { it.copy(userArrows = toggleArrowInList(it.userArrows, from, to)) }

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
    // Brain, Settings & Easy Lichess / Chess.com Mistake-Learning Sync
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

    fun syncAndLearnOnlineMistakes(platform: GamePlatform, usernameRaw: String, maxGames: Int) {
        val username = usernameRaw.trim()
        if (username.isEmpty()) {
            _syncProgress.value = OnlineSyncProgress(error = "Enter a valid ${platform.label} username.")
            return
        }
        updateSettings {
            it.copy(syncPlatform = platform.name, syncUsername = username, syncGameCount = maxGames)
        }
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            _brainBusy.value = true
            _syncProgress.value = OnlineSyncProgress(
                running = true,
                currentGame = 0,
                totalGames = maxGames,
                statusText = "Fetching recent games from ${platform.label}..."
            )
            try {
                when (val res = OnlineGameImporter.fetchRecentGames(platform, username, maxGames = maxGames)) {
                    is ImportResult.Error -> {
                        _syncProgress.value = OnlineSyncProgress(running = false, error = res.message)
                        postBanner(res.message)
                    }
                    is ImportResult.Success -> {
                        val games = res.games
                        if (games.isEmpty()) {
                            _syncProgress.value = OnlineSyncProgress(running = false, error = "No public games found for $username.")
                            return@launch
                        }
                        var totalLearned = 0
                        games.forEachIndexed { idx, g ->
                            _syncProgress.value = OnlineSyncProgress(
                                running = true,
                                currentGame = idx + 1,
                                totalGames = games.size,
                                statusText = "Scanning game ${idx + 1}/${games.size}: ${g.summaryTitle}",
                                learnedCount = totalLearned
                            )
                            val userIsWhite = g.white.equals(username, ignoreCase = true)
                            val userIsBlack = g.black.equals(username, ignoreCase = true)
                            var gameLearned = 0
                            if (userIsWhite || !userIsBlack) {
                                gameLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.WHITE, dropThresholdCp = 150, researchDepth = 7)
                            }
                            if (userIsBlack || !userIsWhite) {
                                gameLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.BLACK, dropThresholdCp = 150, researchDepth = 7)
                            }
                            totalLearned += gameLearned
                            withContext(Dispatchers.IO) {
                                repository.insert(
                                    SavedGameRecord(
                                        title = g.summaryTitle,
                                        white = g.white,
                                        black = g.black,
                                        result = g.result,
                                        opening = ecoTrie.findOpening(g.uciMoves)?.name ?: "",
                                        pgn = g.rawPgn,
                                        source = "${platform.label} Sync",
                                        mistakeCount = gameLearned,
                                        isArchonLoss = gameLearned > 0
                                    )
                                )
                            }
                        }
                        engine.saveExpFile(expFile.absolutePath)
                        refreshSavedGames()
                        _syncProgress.value = OnlineSyncProgress(
                            running = false,
                            currentGame = games.size,
                            totalGames = games.size,
                            learnedCount = totalLearned,
                            statusText = "Done! Learned $totalLearned corrections from ${games.size} games."
                        )
                        postBanner("Synced ${games.size} games — learned $totalLearned mistakes!")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _syncProgress.value = OnlineSyncProgress(running = false, error = "Sync failed: ${e.message}")
            } finally {
                _brainBusy.value = false
            }
        }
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

    fun setBoardTheme(theme: BoardTheme) = updateSettings { it.copy(boardTheme = theme) }

    private fun toggleArrowInList(list: List<BoardArrow>, from: Int, to: Int): List<BoardArrow> {
        val existing = list.indexOfFirst { it.fromSq == from && it.toSq == to }
        return if (existing >= 0) list.toMutableList().also { it.removeAt(existing) }
        else list + BoardArrow(from, to, ComposeColor(0xCCE6B85C), 0.14f)
    }

    override fun onCleared() {
        super.onCleared()
        botJob?.cancel()
        clockJob?.cancel()
        openingJob?.cancel()
        syncJob?.cancel()
        engine.close()
        sound.release()
    }
}
