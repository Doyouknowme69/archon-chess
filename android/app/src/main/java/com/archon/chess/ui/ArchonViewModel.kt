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
import com.archon.chess.analysis.EcoCategory
import com.archon.chess.analysis.EcoEntry
import com.archon.chess.analysis.EcoOpeningTrie
import com.archon.chess.analysis.ExpectedPoints
import com.archon.chess.analysis.ExplorerMove
import com.archon.chess.analysis.GameReviewEngine
import com.archon.chess.analysis.GameReviewReport
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.MoveClassifier
import com.archon.chess.analysis.ReviewDepthMode
import com.archon.chess.analysis.ReviewProgress
import com.archon.chess.audio.SoundController
import com.archon.chess.coach.COACH_PERSONAS
import com.archon.chess.coach.CoachModeEngine
import com.archon.chess.coach.CoachPersona
import com.archon.chess.coach.CoachSessionState
import com.archon.chess.data.AutoLearnLogRecord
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
import com.archon.chess.learner.AutoLearnProgress
import com.archon.chess.learner.AutoLearnWorker
import com.archon.chess.learner.AutoLearnerEngine
import com.archon.chess.mistakes.MistakeTimeFormatter
import com.archon.chess.mistakes.UserMistakeRecord
import com.archon.chess.net.ConnectivityObserver
import com.archon.chess.net.ExplorerOnlineMove
import com.archon.chess.net.GamePlatform
import com.archon.chess.net.ImportResult
import com.archon.chess.net.OnlineChessHub
import com.archon.chess.net.OnlineGameImporter
import com.archon.chess.net.TablebaseResult
import com.archon.chess.openings.EcoBranchOption
import com.archon.chess.openings.OpeningBrowseTab
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourse
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.openings.OpeningFilterOption
import com.archon.chess.openings.OpeningLine
import com.archon.chess.openings.OpeningMode
import com.archon.chess.openings.OpeningMoveExplainer
import com.archon.chess.openings.OpeningTrainerState
import com.archon.chess.openings.PracticeStyle
import com.archon.chess.pgn.InputKind
import com.archon.chess.pgn.ParseOutcome
import com.archon.chess.pgn.ParsedGame
import com.archon.chess.pgn.PgnFenParser
import com.archon.chess.puzzles.OfflinePuzzleRepository
import com.archon.chess.puzzles.PuzzleItem
import com.archon.chess.puzzles.PuzzleMode
import com.archon.chess.puzzles.PuzzleRushState
import com.archon.chess.puzzles.PuzzleSource
import com.archon.chess.puzzles.PuzzleUiState
import com.archon.chess.puzzles.RushVariant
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
    PUZZLES("Puzzles"),
    OPENINGS("Openings"),
    REVIEW("Review"),
    BRAIN("Brain"),
    ANALYZE("Analyze"),
    MISTAKES("Mistakes")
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
    val onlineExplorerMoves: List<ExplorerOnlineMove> = emptyList(),
    val onlineTablebase: TablebaseResult? = null,
    val onlineCloudStatus: String = "",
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
    val savedGameId: Long? = null,
    val reviewDepthMode: ReviewDepthMode = ReviewDepthMode.FAST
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
    private val connectivity = ConnectivityObserver(application)
    private val dialogueEngine = BotDialogueEngine()

    @Volatile
    private var ecoTrie = EcoOpeningTrie()

    @Volatile
    private var activeReviewEngine: GameReviewEngine = GameReviewEngine(engine, ecoTrie)

    private val expFile = File(application.filesDir, "archon.exp")
    private val customNnueFile = File(application.filesDir, "custom.nnue")
    private val autoLearner = AutoLearnerEngine(application, repository, engine, expFile)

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

    private val _ecoEntryCount = MutableStateFlow(0)
    val ecoEntryCount: StateFlow<Int> = _ecoEntryCount.asStateFlow()

    private val _curatedCourseCount = MutableStateFlow(0)
    val curatedCourseCount: StateFlow<Int> = _curatedCourseCount.asStateFlow()

    // Analysis Board
    private val _analysisState = MutableStateFlow(AnalysisState())
    val analysisState: StateFlow<AnalysisState> = _analysisState.asStateFlow()

    // Milestone 9: Puzzles, Play Coach, Auto-Learner, Your Mistakes
    private val _puzzleState = MutableStateFlow(PuzzleUiState())
    val puzzleState: StateFlow<PuzzleUiState> = _puzzleState.asStateFlow()

    private val _coachState = MutableStateFlow(
        CoachSessionState(
            selectedCoach = COACH_PERSONAS.firstOrNull { it.id == _settings.value.selectedCoachId } ?: COACH_PERSONAS.first()
        )
    )
    val coachState: StateFlow<CoachSessionState> = _coachState.asStateFlow()

    private val _userMistakes = MutableStateFlow<List<UserMistakeRecord>>(emptyList())
    val userMistakes: StateFlow<List<UserMistakeRecord>> = _userMistakes.asStateFlow()

    private val _autoLearnLogs = MutableStateFlow<List<AutoLearnLogRecord>>(emptyList())
    val autoLearnLogs: StateFlow<List<AutoLearnLogRecord>> = _autoLearnLogs.asStateFlow()

    val autoLearnProgress: StateFlow<AutoLearnProgress> = autoLearner.progress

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
    private var coachJob: Job? = null
    private var puzzleJob: Job? = null
    private var rushTimerJob: Job? = null
    private var autoLearnJob: Job? = null
    private var onlineEnrichJob: Job? = null
    private var lastLowTimeWarnSec = -1
    private var rushQueue: List<PuzzleItem> = emptyList()
    private var rushIndex = 0
    private var activeMistakeId: Long? = null

    init {
        sound.enabled = _settings.value.soundEnabled
        bootstrapAssetsAndStorage()
        refreshSavedGames()
        refreshMistakesAndLogs()
        loadInitialPuzzleAndCaches()
    }

    private fun bootstrapAssetsAndStorage() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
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
                    } catch (_: Throwable) {
                        engine.refreshStatus()
                    }
                }

                try {
                    if (expFile.exists()) {
                        engine.loadExpFile(expFile.absolutePath)
                    } else {
                        engine.saveExpFile(expFile.absolutePath)
                    }
                } catch (_: Throwable) {
                }

                if (s.syzygyPath.isNotBlank()) {
                    try {
                        val active = engine.setSyzygyPath(s.syzygyPath)
                        _analysisState.update {
                            it.copy(syzygyStatus = if (active) "Active: ${File(s.syzygyPath).name}" else "No .rtbw files found")
                        }
                    } catch (_: Throwable) {
                    }
                }

                try {
                    val curatedJson = app.assets.open("curated_openings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val loadedCurated = OpeningCourseRepository.loadFromJson(curatedJson)
                    _curatedCourseCount.value = loadedCurated.size
                } catch (_: Throwable) {
                    // Keep empty safely if asset missing or malformed
                }

                var loadedEco = false
                try {
                    val ecoJson = app.assets.open("eco_openings.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    ecoTrie = EcoOpeningTrie.fromCompactJson(ecoJson)
                    _ecoEntryCount.value = ecoTrie.entryCount
                    activeReviewEngine = GameReviewEngine(engine, ecoTrie)
                    loadedEco = true
                } catch (_: Throwable) {
                    // Keep empty Trie safely if asset missing or malformed
                }

                engine.refreshStatus()
                _engineReady.value = engine.isAvailable

                if (loadedEco) {
                    withContext(Dispatchers.Main) {
                        updateAnalysisOpening()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                com.archon.chess.ArchonApp.reportNonFatalStartupIssue(getApplication(), "bootstrap", t)
                _engineReady.value = false
            }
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
            try {
                _savedGames.value = repository.getAll()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                com.archon.chess.ArchonApp.reportNonFatalStartupIssue(getApplication(), "saved_games", t)
            }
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
                val activeMode = _reviewState.value.reviewDepthMode
                val report = activeReviewEngine.reviewGame(
                    game = game,
                    depth = activeMode.depth,
                    movetimeMs = activeMode.movetimeMs,
                    mode = activeMode
                )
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
                    savedGameId = savedId,
                    reviewDepthMode = activeMode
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

    fun setReviewDepthMode(mode: ReviewDepthMode) =
        _reviewState.update { it.copy(reviewDepthMode = mode) }

    fun reReviewCurrentGame(mode: ReviewDepthMode) {
        val current = _reviewState.value.report ?: return
        val existingId = _reviewState.value.savedGameId
        _reviewState.update { it.copy(reviewDepthMode = mode) }
        startGameReview(current.game, source = current.game.event, existingId = existingId)
    }

    fun stopBestLinePreview() {
        previewJob?.cancel()
        _reviewState.update { it.copy(previewActive = false, previewPosition = null) }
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
                    PlayMode.COACH -> "Pick a coach & opponent strength to begin"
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
        dialogueEngine.reset()
        lastLowTimeWarnSec = -1

        val next = PlaySessionLogic.configureBotMatch(
            state = _playState.value,
            bot = bot,
            sidePref = sidePref,
            timeControl = timeControl,
            randomWhite = Random.nextBoolean()
        ).copy(botSpeech = dialogueEngine.say(bot.id, DialogueTrigger.GAME_START))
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
                val finalState = if (isBots && outcome.accepted && outcome.move != null) {
                    val openingName = ecoTrie.findOpening(outcome.state.movesUci)?.name
                    val trig = dialogueEngine.classifyMoveTrigger(
                        before = current.position,
                        move = outcome.move,
                        isBotMove = true,
                        isCheck = outcome.givesCheck,
                        botClockMs = if (current.playerColor == Color.WHITE) outcome.state.blackTimeMs else outcome.state.whiteTimeMs,
                        openingName = openingName,
                        plyCount = outcome.state.movesUci.size
                    )
                    val line = dialogueEngine.say(current.activeBot.id, trig, openingName)
                    outcome.state.copy(
                        liveEvalWhite = whiteEval,
                        botSpeech = line,
                        botSpeechId = outcome.state.botSpeechId + 1
                    )
                } else {
                    outcome.state.copy(liveEvalWhite = whiteEval)
                }
                _playState.value = finalState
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
            PlayMode.COACH -> {
                val cs = _coachState.value
                Triple(
                    if (cs.playerColor == Color.WHITE) "You" else "Sparring (${cs.opponentElo})",
                    if (cs.playerColor == Color.BLACK) "You" else "Sparring (${cs.opponentElo})",
                    "ARCHON Coach Session (${cs.selectedCoach.name})"
                )
            }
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
        val st = _playState.value
        if (st.mode == PlayMode.COACH) {
            reviewCurrentCoachGame()
            return
        }
        val game = PgnFenParser.detectAndParse(buildCurrentBotPgn()).games.firstOrNull() ?: return
        val botColor = st.playerColor.opposite()
        val archonLost = st.mode != PlayMode.PASS_AND_PLAY && (
            (botColor == Color.WHITE && st.gameResult == "0-1") ||
                (botColor == Color.BLACK && st.gameResult == "1-0")
            )
        val sourceLabel = when (st.mode) {
            PlayMode.COACH -> "Coach (${_coachState.value.selectedCoach.name})"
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
    fun setOpeningFilter(filter: OpeningFilterOption) = _openingState.update {
        val cat = when (filter) {
            OpeningFilterOption.OPENINGS -> OpeningCategory.OPENING
            OpeningFilterOption.GAMBITS -> OpeningCategory.GAMBIT
            OpeningFilterOption.TRAPS -> OpeningCategory.TRAP
            else -> null
        }
        it.copy(selectedFilter = filter, selectedCategory = cat)
    }
    fun setOpeningSearchQuery(query: String) = _openingState.update { it.copy(searchQuery = query) }
    fun setOpeningBrowseTab(tab: OpeningBrowseTab) = _openingState.update { it.copy(browseTab = tab) }
    fun setEcoVolumeFilter(volume: Char?) = _openingState.update { it.copy(ecoVolumeFilter = volume) }
    fun setEcoSideFilter(side: Color?) = _openingState.update { it.copy(ecoSideFilter = side) }
    fun setEcoCategoryFilter(cat: EcoCategory?) = _openingState.update { it.copy(ecoCategoryFilter = cat) }

    fun filterEcoEncyclopedia(
        query: String,
        side: Color?,
        category: EcoCategory?,
        ecoVolume: Char?
    ): List<EcoEntry> = ecoTrie.filterEncyclopedia(query, side, category, ecoVolume)

    fun startEncyclopediaEntry(entry: EcoEntry, mode: OpeningMode) {
        val course = OpeningMoveExplainer.toPlayableCourse(entry, ecoTrie)
        val line = course.lines.firstOrNull() ?: return
        startOpeningLine(course, line, mode)
    }

    fun startEcoBranchContinuation(option: EcoBranchOption) {
        val cur = _openingState.value
        val matched = ecoTrie.findOpening(option.movesUci)
            ?: EcoEntry(option.eco.ifBlank { "ECO" }, option.label, option.movesUci, cur.activeCourse?.side ?: Color.WHITE)
        val course = OpeningMoveExplainer.toPlayableCourse(matched, ecoTrie)
        val line = course.lines.firstOrNull() ?: return
        startOpeningLine(course, line, cur.mode)
    }

    fun toggleQuizAllBranches() {
        val cur = _openingState.value
        val enable = !cur.quizAllBranches
        val course = cur.activeCourse
        _openingState.update { it.copy(quizAllBranches = enable) }
        if (enable && course != null && course.lines.size > 1) {
            val pool = course.lines.filter { it.id != cur.activeLine?.id }.ifEmpty { course.lines }
            val picked = pool[Random.nextInt(pool.size)]
            startOpeningLine(course, picked, OpeningMode.PRACTICE, keepQuizFlag = true)
            postBanner("Quiz All Branches active — reacting to random opponent replies!")
        }
    }

    fun nextOpeningBranch() {
        val cur = _openingState.value
        val course = cur.activeCourse ?: return
        if (course.lines.isEmpty()) return
        val idx = course.lines.indexOfFirst { it.id == cur.activeLine?.id }
        val next = course.lines[(idx + 1) % course.lines.size]
        startOpeningLine(course, next, cur.mode, keepQuizFlag = cur.quizAllBranches)
    }

    fun searchEcoBook(query: String, maxResults: Int = 12): List<EcoEntry> = ecoTrie.searchByQuery(query, maxResults)
    fun openEcoEntryInAnalysis(entry: EcoEntry) {
        stopAnalysis()
        var pos = ChessPosition.startpos()
        val uciList = ArrayList<String>(entry.movesUci.size)
        val sanList = ArrayList<String>(entry.movesUci.size)
        for (u in entry.movesUci) {
            val mv = pos.parseUci(u) ?: break
            sanList.add(pos.toSan(mv))
            uciList.add(mv.toUci())
            pos = pos.makeMoveCopy(mv)
        }
        _analysisState.update {
            it.copy(
                startFen = STARTPOS_FEN,
                position = pos,
                movesUci = uciList,
                movesSan = sanList,
                lines = emptyList(),
                userArrows = emptyList()
            )
        }
        updateAnalysisOpening()
        _selectedTab.value = AppTab.ANALYZE
        startAnalysis()
    }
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

    fun startOpeningLine(
        course: OpeningCourse,
        line: OpeningLine,
        mode: OpeningMode = _openingState.value.mode,
        keepQuizFlag: Boolean = false
    ) {
        openingJob?.cancel()
        val startPos = ChessPosition.startpos()
        val nextEcoBranches = if (ecoTrie.entryCount > 0) {
            OpeningMoveExplainer.buildNextBranchOptions(line.steps.map { it.uci }, ecoTrie)
        } else emptyList()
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
                quizAllBranches = keepQuizFlag && it.quizAllBranches,
                ecoNextBranches = nextEcoBranches,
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
        val fen = st.position.toFen()
        if (st.startFen != STARTPOS_FEN) {
            _analysisState.update { it.copy(openingName = "Custom Position", openingEco = "", explorerMoves = emptyList(), onlineExplorerMoves = emptyList(), onlineTablebase = null) }
        } else {
            val entry = ecoTrie.findOpening(st.movesUci)
            val cont = ecoTrie.continuations(st.movesUci, maxResults = 8)
            _analysisState.update {
                it.copy(
                    openingName = entry?.name ?: if (st.movesUci.isEmpty()) "Starting Position" else "Out of Book",
                    openingEco = entry?.eco ?: "",
                    explorerMoves = cont,
                    onlineExplorerMoves = emptyList(),
                    onlineTablebase = null,
                    onlineCloudStatus = ""
                )
            }
        }
        // Optional hybrid online enrichment when connected (graceful offline fallback)
        onlineEnrichJob?.cancel()
        if (!connectivity.checkOnlineNow()) return
        val s = _settings.value
        val pieces = st.position.pieceCount()
        onlineEnrichJob = viewModelScope.launch {
            if (pieces <= 7) {
                val tb = OnlineChessHub.fetchLichessTablebase(fen)
                if (tb != null && _analysisState.value.position.toFen() == fen) {
                    _analysisState.update { it.copy(onlineTablebase = tb) }
                }
            }
            if (s.lichessToken.isNotBlank() && st.movesUci.size <= 24) {
                val onlineMoves = OnlineChessHub.fetchLichessExplorer(fen, masters = false, token = s.lichessToken)
                if (!onlineMoves.isNullOrEmpty() && _analysisState.value.position.toFen() == fen) {
                    _analysisState.update { it.copy(onlineExplorerMoves = onlineMoves) }
                }
            }
            if (s.cloudEvalEnabled) {
                val cloud = OnlineChessHub.fetchLichessCloudEval(fen, _analysisState.value.multiPv)
                if (cloud != null && _analysisState.value.position.toFen() == fen) {
                    _analysisState.update { it.copy(onlineCloudStatus = "Cloud d${cloud.depth}") }
                }
            }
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
                        val metas = res.metas
                        if (games.isEmpty()) {
                            _syncProgress.value = OnlineSyncProgress(running = false, error = "No public games found for $username.")
                            return@launch
                        }
                        var totalLearned = 0
                        var newMistakesLogged = 0
                        games.forEachIndexed { idx, g ->
                            val meta = metas.getOrNull(idx)
                            val gameKey = meta?.gameKey ?: OnlineChessHub.buildGameKey(g, platform.name.lowercase())
                            val playedAtMs = meta?.playedAtMs ?: System.currentTimeMillis()
                            if (withContext(Dispatchers.IO) { repository.isGameSeen("sync_$gameKey") }) {
                                return@forEachIndexed
                            }

                            _syncProgress.value = OnlineSyncProgress(
                                running = true,
                                currentGame = idx + 1,
                                totalGames = games.size,
                                statusText = "Scanning game ${idx + 1}/${games.size}: ${g.summaryTitle}",
                                learnedCount = totalLearned
                            )
                            val userIsWhite = g.white.equals(username, ignoreCase = true)
                            val userIsBlack = g.black.equals(username, ignoreCase = true)
                            val opponent = if (userIsWhite) g.black else g.white
                            val userSide = if (userIsBlack && !userIsWhite) Color.BLACK else Color.WHITE
                            val opening = ecoTrie.findOpening(g.uciMoves)
                            val timeClass = MistakeTimeFormatter.inferTimeClass(g.headers)

                            var gameLearned = 0
                            if (userIsWhite || !userIsBlack) {
                                gameLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.WHITE, dropThresholdCp = 150, researchDepth = 7)
                            }
                            if (userIsBlack || !userIsWhite) {
                                gameLearned += engine.teachFromGame(g.startFen, g.uciMoves, Color.BLACK, dropThresholdCp = 150, researchDepth = 7)
                            }
                            totalLearned += gameLearned

                            // Fast 2-pass triage logging exact user mistakes w/ local clock & time-trouble tag
                            var prevEvalCp: Int? = null
                            for ((ply, pm) in g.moves.withIndex()) {
                                val parsedServerCp = pm.evalHintText?.let { ev ->
                                    if (ev.startsWith("#")) (if (ev.startsWith("#-")) -2500 else 2500)
                                    else ev.toDoubleOrNull()?.let { (it * 100).toInt() }
                                }
                                if (pm.side == userSide && prevEvalCp != null && parsedServerCp != null) {
                                    val drop = if (pm.side == Color.WHITE) prevEvalCp - parsedServerCp else parsedServerCp - prevEvalCp
                                    if (drop >= 150) {
                                        val bestRes = engine.analyze(pm.fenBefore, emptyList(), depth = 7, multiPv = 1)
                                        val beforePos = ChessPosition.fromFen(pm.fenBefore)
                                        val bestSan = beforePos?.parseUci(bestRes.bestMoveUci)?.let { beforePos.toSan(it) } ?: bestRes.bestMoveUci
                                        val remSec = MistakeTimeFormatter.parseClockSeconds(pm.clockText)
                                        val phase = when {
                                            ply < 20 -> "Opening"
                                            ply < 56 -> "Middlegame"
                                            else -> "Endgame"
                                        }
                                        val inserted = withContext(Dispatchers.IO) {
                                            repository.insertMistake(
                                                UserMistakeRecord(
                                                    gameKey = gameKey,
                                                    platform = platform.label,
                                                    opponent = opponent,
                                                    timeClass = timeClass,
                                                    playedAtMs = playedAtMs,
                                                    remainingClockSec = remSec,
                                                    timeTroubleTag = MistakeTimeFormatter.classifyTimeTrouble(remSec),
                                                    phase = phase,
                                                    eco = opening?.eco ?: "",
                                                    openingName = opening?.name ?: "",
                                                    motif = if (remSec != null && remSec < 30) "Clock Pressure" else "Tactic",
                                                    fenBefore = pm.fenBefore,
                                                    playedUci = pm.uci,
                                                    playedSan = pm.san,
                                                    bestUci = bestRes.bestMoveUci,
                                                    bestSan = bestSan,
                                                    cpDrop = drop
                                                )
                                            )
                                        }
                                        if (inserted > 0) newMistakesLogged++
                                    }
                                }
                                if (parsedServerCp != null) prevEvalCp = parsedServerCp
                            }

                            withContext(Dispatchers.IO) {
                                repository.markGameSeen("sync_$gameKey", platform.label)
                                repository.insert(
                                    SavedGameRecord(
                                        title = g.summaryTitle,
                                        white = g.white,
                                        black = g.black,
                                        result = g.result,
                                        opening = opening?.name ?: "",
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
                        refreshMistakesAndLogs()
                        _syncProgress.value = OnlineSyncProgress(
                            running = false,
                            currentGame = games.size,
                            totalGames = games.size,
                            learnedCount = totalLearned,
                            statusText = "Done! +$totalLearned corrections & $newMistakesLogged drillable mistakes logged."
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

    // -------------------------------------------------------------------------
    // Milestone 9: Puzzles Hub (Offline + Live Daily + Rush + Mistake Drills)
    // -------------------------------------------------------------------------
    private fun refreshMistakesAndLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _userMistakes.value = repository.getAllMistakes()
                _autoLearnLogs.value = repository.getAutoLearnLogs()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                com.archon.chess.ArchonApp.reportNonFatalStartupIssue(getApplication(), "mistakes_logs", t)
            }
        }
    }

    private fun loadInitialPuzzleAndCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val liCached = repository.getLatestCachedPuzzle(PuzzleSource.LICHESS_DAILY)
                val ccCached = repository.getLatestCachedPuzzle(PuzzleSource.CHESS_COM_DAILY)
                val first = OfflinePuzzleRepository.pickForRating(_settings.value.puzzleElo, _settings.value.solvedPuzzleIds)
                withContext(Dispatchers.Main) {
                    _puzzleState.value = PuzzleUiState(
                        activePuzzle = first,
                        position = ChessPosition.fromFen(first.fen) ?: ChessPosition.startpos(),
                        lichessDaily = liCached,
                        chessComDaily = ccCached,
                        feedback = "Find the winning move (${first.themes.joinToString(", ")})."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                com.archon.chess.ArchonApp.reportNonFatalStartupIssue(getApplication(), "init_puzzle", t)
            }
        }
    }

    fun openDailyPuzzles() {
        selectPuzzleMode(PuzzleMode.DAILY)
        selectTab(AppTab.PUZZLES)
        if (_puzzleState.value.lichessDaily == null || _puzzleState.value.chessComDaily == null) {
            refreshDailyPuzzles()
        }
    }

    fun selectPuzzleMode(mode: PuzzleMode) {
        rushTimerJob?.cancel()
        val s = _settings.value
        when (mode) {
            PuzzleMode.RATED -> {
                val p = OfflinePuzzleRepository.pickForRating(s.puzzleElo, s.solvedPuzzleIds, _puzzleState.value.selectedTheme)
                loadPuzzle(p, PuzzleMode.RATED)
            }
            PuzzleMode.RUSH -> {
                _puzzleState.update { it.copy(mode = PuzzleMode.RUSH, rush = PuzzleRushState(variant = it.rush.variant), feedback = "Tap Start Rush to race the clock!") }
            }
            PuzzleMode.DAILY -> {
                val existing = _puzzleState.value.lichessDaily ?: _puzzleState.value.chessComDaily
                if (existing != null) loadPuzzle(existing, PuzzleMode.DAILY)
                else {
                    _puzzleState.update { it.copy(mode = PuzzleMode.DAILY, feedback = "Tap Refresh Daily to fetch today's Lichess & Chess.com puzzles.") }
                }
            }
            PuzzleMode.MISTAKES -> {
                val drills = _userMistakes.value.map { m ->
                    PuzzleItem(
                        id = "mistake_${m.id}",
                        title = "vs ${m.opponent} (${m.playedSan} → ${m.bestSan})",
                        fen = m.fenBefore,
                        solutionUci = listOf(m.bestUci),
                        rating = (1000 + m.cpDrop).coerceIn(800, 2200),
                        themes = listOfNotNull("Mistake", m.phase, m.motif.takeIf { it.isNotBlank() }),
                        explanation = "You played ${m.playedSan} (−${m.cpDrop} cp). Best move was ${m.bestSan}.",
                        source = PuzzleSource.MISTAKE_DRILL
                    )
                }
                if (drills.isNotEmpty()) loadPuzzle(drills.first(), PuzzleMode.MISTAKES)
                else _puzzleState.update { it.copy(mode = PuzzleMode.MISTAKES, activePuzzle = null, feedback = "No synced mistakes yet. Sync Lichess or Chess.com games in Brain!") }
            }
        }
    }

    fun setPuzzleTheme(theme: String) {
        val p = OfflinePuzzleRepository.pickForRating(_settings.value.puzzleElo, _settings.value.solvedPuzzleIds, theme)
        _puzzleState.update { it.copy(selectedTheme = theme) }
        loadPuzzle(p, PuzzleMode.RATED)
    }

    fun loadPuzzle(item: PuzzleItem, mode: PuzzleMode = _puzzleState.value.mode) {
        val pos = ChessPosition.fromFen(item.fen) ?: ChessPosition.startpos()
        activeMistakeId = if (item.id.startsWith("mistake_")) item.id.removePrefix("mistake_").toLongOrNull() else null
        _puzzleState.update {
            it.copy(
                mode = mode,
                activePuzzle = item,
                position = pos,
                stepIndex = 0,
                movesUci = emptyList(),
                hintLevel = 0,
                solved = false,
                failedAttempt = false,
                feedback = if (item.sideToMoveIsWhite) "White to move — find the best tactic." else "Black to move — find the best tactic."
            )
        }
    }

    fun nextPuzzle() {
        val st = _puzzleState.value
        val s = _settings.value
        when (st.mode) {
            PuzzleMode.RATED -> loadPuzzle(OfflinePuzzleRepository.pickForRating(s.puzzleElo, s.solvedPuzzleIds, st.selectedTheme), PuzzleMode.RATED)
            PuzzleMode.MISTAKES -> {
                val drills = _userMistakes.value
                if (drills.isNotEmpty()) {
                    val idx = drills.indexOfFirst { "mistake_${it.id}" == st.activePuzzle?.id }
                    drillUserMistake(drills[(idx + 1) % drills.size])
                }
            }
            PuzzleMode.DAILY -> {
                val alt = if (st.activePuzzle?.id == st.lichessDaily?.id) st.chessComDaily else st.lichessDaily
                if (alt != null) loadPuzzle(alt, PuzzleMode.DAILY) else refreshDailyPuzzles()
            }
            PuzzleMode.RUSH -> advanceRushPuzzle()
        }
    }

    fun advancePuzzleHint() = _puzzleState.update { it.copy(hintLevel = (it.hintLevel + 1).coerceAtMost(2)) }

    fun refreshDailyPuzzles() {
        puzzleJob?.cancel()
        puzzleJob = viewModelScope.launch {
            _puzzleState.update { it.copy(dailyLoading = true, dailyError = null) }
            val li = OnlineChessHub.fetchLichessDailyPuzzle()
            val cc = OnlineChessHub.fetchChessComDailyPuzzle()
            withContext(Dispatchers.IO) {
                if (li != null) repository.cachePuzzle(li)
                if (cc != null) repository.cachePuzzle(cc)
            }
            val finalLi = li ?: _puzzleState.value.lichessDaily
            val finalCc = cc ?: _puzzleState.value.chessComDaily
            val pick = finalLi ?: finalCc
            _puzzleState.update {
                it.copy(
                    dailyLoading = false,
                    lichessDaily = finalLi,
                    chessComDaily = finalCc,
                    dailyError = if (li == null && cc == null) "Offline or rate-limited — showing cached puzzles." else null
                )
            }
            if (pick != null && _puzzleState.value.mode == PuzzleMode.DAILY) loadPuzzle(pick, PuzzleMode.DAILY)
        }
    }

    fun fetchRandomChessComPuzzle() {
        puzzleJob?.cancel()
        puzzleJob = viewModelScope.launch {
            _puzzleState.update { it.copy(dailyLoading = true, dailyError = null) }
            val item = OnlineChessHub.fetchChessComRandomPuzzle()
            if (item != null) {
                withContext(Dispatchers.IO) { repository.cachePuzzle(item) }
                _puzzleState.update { it.copy(dailyLoading = false) }
                loadPuzzle(item, PuzzleMode.DAILY)
            } else {
                _puzzleState.update { it.copy(dailyLoading = false, dailyError = "Could not load online puzzle right now.") }
            }
        }
    }

    fun startPuzzleRush(variant: RushVariant) {
        rushTimerJob?.cancel()
        rushQueue = OfflinePuzzleRepository.rushSequence(40)
        rushIndex = 0
        val first = rushQueue.first()
        _puzzleState.update {
            it.copy(
                mode = PuzzleMode.RUSH,
                rush = PuzzleRushState(active = true, variant = variant, remainingSec = variant.durationSec),
                streak = 0
            )
        }
        loadPuzzle(first, PuzzleMode.RUSH)
        if (variant.durationSec > 0) {
            rushTimerJob = viewModelScope.launch {
                while (_puzzleState.value.rush.active && _puzzleState.value.rush.remainingSec > 0) {
                    delay(1000L)
                    val left = (_puzzleState.value.rush.remainingSec - 1).coerceAtLeast(0)
                    _puzzleState.update { it.copy(rush = it.rush.copy(remainingSec = left)) }
                    if (left == 0) finishPuzzleRush()
                }
            }
        }
    }

    private fun advanceRushPuzzle() {
        rushIndex++
        val next = rushQueue.getOrNull(rushIndex)
        if (next == null) {
            finishPuzzleRush()
        } else {
            loadPuzzle(next, PuzzleMode.RUSH)
        }
    }

    private fun finishPuzzleRush() {
        rushTimerJob?.cancel()
        val rush = _puzzleState.value.rush
        updateSettings { s ->
            if (rush.variant == RushVariant.BLITZ_3MIN && rush.score > s.puzzleRushBlitzBest) s.copy(puzzleRushBlitzBest = rush.score)
            else if (rush.variant == RushVariant.SURVIVAL_3 && rush.score > s.puzzleRushSurvivalBest) s.copy(puzzleRushSurvivalBest = rush.score)
            else s
        }
        _puzzleState.update {
            it.copy(
                rush = it.rush.copy(active = false, finished = true),
                feedback = "Rush finished! Score: ${rush.score} solved."
            )
        }
    }

    fun onPuzzleUserMove(move: ChessMove) {
        val st = _puzzleState.value
        val active = st.activePuzzle ?: return
        if (st.solved || st.rush.finished) return
        val expected = active.solutionUci.getOrNull(st.stepIndex) ?: return

        if (move.toUci() == expected) {
            val after = st.position.makeMoveCopy(move)
            sound.playMove(move, after.inCheck())
            val nextIdx = st.stepIndex + 1
            if (nextIdx >= active.solutionUci.size) {
                sound.playBrilliant()
                val newStreak = st.streak + 1
                if (st.mode == PuzzleMode.RATED) {
                    val delta = (18 + (active.rating - _settings.value.puzzleElo) / 30).coerceIn(8, 36)
                    updateSettings { s -> s.copy(puzzleElo = (s.puzzleElo + delta).coerceIn(400, 2800), solvedPuzzleIds = s.solvedPuzzleIds + active.id) }
                }
                activeMistakeId?.let { id ->
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.markMistakeSolved(id)
                        refreshMistakesAndLogs()
                    }
                }
                if (st.mode == PuzzleMode.RUSH && st.rush.active) {
                    _puzzleState.update {
                        it.copy(
                            position = after,
                            movesUci = it.movesUci + move.toUci(),
                            streak = newStreak,
                            rush = it.rush.copy(score = it.rush.score + 1, solvedIds = it.rush.solvedIds + active.id)
                        )
                    }
                    advanceRushPuzzle()
                } else {
                    _puzzleState.update {
                        it.copy(
                            position = after,
                            movesUci = it.movesUci + move.toUci(),
                            stepIndex = nextIdx,
                            solved = true,
                            failedAttempt = false,
                            streak = newStreak,
                            feedback = "Solved! ${active.explanation}"
                        )
                    }
                }
            } else {
                // Auto-play opponent's forced reply and keep puzzle going!
                val oppUci = active.solutionUci[nextIdx]
                _puzzleState.update { it.copy(position = after, movesUci = it.movesUci + move.toUci(), stepIndex = nextIdx, feedback = "Good move! Keep calculating...") }
                viewModelScope.launch {
                    delay(350L)
                    val cur = _puzzleState.value
                    val oppMv = cur.position.parseUci(oppUci) ?: return@launch
                    val afterOpp = cur.position.makeMoveCopy(oppMv)
                    sound.playMove(oppMv, afterOpp.inCheck())
                    _puzzleState.update {
                        it.copy(
                            position = afterOpp,
                            movesUci = it.movesUci + oppMv.toUci(),
                            stepIndex = nextIdx + 1,
                            hintLevel = 0,
                            feedback = "Find the winning follow-up!"
                        )
                    }
                }
            }
        } else {
            // Wrong move!
            if (st.mode == PuzzleMode.RUSH && st.rush.active) {
                val strikes = st.rush.strikes + 1
                _puzzleState.update {
                    it.copy(
                        streak = 0,
                        failedAttempt = true,
                        rush = it.rush.copy(strikes = strikes, missedIds = it.rush.missedIds + active.id),
                        feedback = "Missed! Strike $strikes/${st.rush.variant.maxStrikes}."
                    )
                }
                if (strikes >= st.rush.variant.maxStrikes) finishPuzzleRush()
                else advanceRushPuzzle()
            } else {
                if (st.mode == PuzzleMode.RATED && !st.failedAttempt) {
                    updateSettings { s -> s.copy(puzzleElo = (s.puzzleElo - 14).coerceIn(400, 2800)) }
                }
                _puzzleState.update {
                    it.copy(
                        streak = 0,
                        failedAttempt = true,
                        feedback = "Not quite — try again or tap Hint for a clue."
                    )
                }
            }
        }
    }

    fun drillUserMistake(record: UserMistakeRecord) {
        val item = PuzzleItem(
            id = "mistake_${record.id}",
            title = "vs ${record.opponent} (${record.playedSan} → ${record.bestSan})",
            fen = record.fenBefore,
            solutionUci = listOf(record.bestUci),
            rating = (1000 + record.cpDrop).coerceIn(800, 2200),
            themes = listOf("Mistake", record.phase),
            explanation = "You played ${record.playedSan} (−${record.cpDrop} cp). Best move was ${record.bestSan}.",
            source = PuzzleSource.MISTAKE_DRILL
        )
        loadPuzzle(item, PuzzleMode.MISTAKES)
        selectTab(AppTab.PUZZLES)
    }

    // -------------------------------------------------------------------------
    // Milestone 9: Play With Coach (6 Personas + Smart Blunder Pause + Ask Coach)
    // -------------------------------------------------------------------------
    fun selectCoachPersona(persona: CoachPersona) {
        _coachState.update { it.copy(selectedCoach = persona, feedbackKey = it.feedbackKey + 1) }
        updateSettings { it.copy(selectedCoachId = persona.id) }
    }

    fun setCoachOpponentElo(elo: Int) = _coachState.update { it.copy(opponentElo = elo.coerceIn(600, 2600)) }

    fun startCoachGame(sidePref: SidePreference = SidePreference.WHITE) {
        coachJob?.cancel()
        engine.stop()
        engine.newGame()
        val color = PlaySessionLogic.resolveSidePreference(sidePref, Random.nextBoolean())
        _coachState.update {
            it.copy(
                playerColor = color,
                gameActive = true,
                engineThinking = false,
                position = ChessPosition.startpos(),
                movesUci = emptyList(),
                movesSan = emptyList(),
                flipped = color == Color.BLACK,
                gameResult = null,
                resultReason = null,
                lastFeedback = null,
                feedbackKey = it.feedbackKey + 1,
                blunderPausePending = false,
                pendingRetryFen = null,
                planAdvice = null,
                blunderCount = 0,
                greatCount = 0
            )
        }
        if (color == Color.BLACK) triggerCoachEngineReply()
    }

    fun onCoachUserMove(move: ChessMove) {
        val st = _coachState.value
        if (!st.gameActive || st.engineThinking || st.blunderPausePending || st.position.sideToMove != st.playerColor) return
        val before = st.position
        val san = before.toSan(move)
        val after = before.makeMoveCopy(move)
        sound.playMove(move, after.inCheck())
        val end = checkSimpleEnd(after)
        _coachState.update {
            it.copy(
                position = after,
                movesUci = it.movesUci + move.toUci(),
                movesSan = it.movesSan + san,
                planAdvice = null,
                gameActive = end == null,
                gameResult = end?.first,
                resultReason = end?.second,
                engineThinking = end == null
            )
        }
        if (end != null) return

        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            try {
                val cfg = _settings.value
                engine.applyConfig(EngineConfig(threads = cfg.threads, hashMb = cfg.hashMb, multiPv = 2, limitStrength = false, useNnue = cfg.useNnue))
                val preRes = engine.analyze(before.toFen(), emptyList(), depth = 7, multiPv = 2)
                val postRes = engine.analyze(after.toFen(), emptyList(), depth = 6, multiPv = 1)
                val evalBefore = preRes.lines.firstOrNull()?.eval ?: EvalScore(0)
                val secondEval = preRes.lines.getOrNull(1)?.eval
                val evalAfter = (postRes.lines.firstOrNull()?.eval ?: EvalScore(0)).negated()
                val fb = CoachModeEngine.evaluateHumanMove(
                    coach = st.selectedCoach,
                    before = before,
                    played = move,
                    evalBeforeMover = evalBefore,
                    evalAfterMover = evalAfter,
                    bestMoveUci = preRes.bestMoveUci,
                    secondBestEvalMover = secondEval
                )
                _coachState.update { cur ->
                    cur.copy(
                        lastFeedback = fb,
                        feedbackKey = cur.feedbackKey + 1,
                        blunderPausePending = fb.shouldPauseForRetry,
                        pendingRetryFen = if (fb.shouldPauseForRetry) fb.preMoveFen else null,
                        blunderCount = cur.blunderCount + if (fb.shouldPauseForRetry) 1 else 0,
                        greatCount = cur.greatCount + if (fb.moveClass in listOf(MoveClass.GREAT, MoveClass.BRILLIANT)) 1 else 0,
                        engineThinking = false
                    )
                }
                if (!fb.shouldPauseForRetry) {
                    triggerCoachEngineReply()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _coachState.update { it.copy(engineThinking = false) }
                triggerCoachEngineReply()
            }
        }
    }

    fun coachRetryLastMove() {
        val st = _coachState.value
        val fen = st.pendingRetryFen ?: return
        val restored = ChessPosition.fromFen(fen) ?: return
        _coachState.update {
            it.copy(
                position = restored,
                movesUci = it.movesUci.dropLast(1),
                movesSan = it.movesSan.dropLast(1),
                blunderPausePending = false,
                pendingRetryFen = null,
                planAdvice = null,
                feedbackKey = it.feedbackKey + 1
            )
        }
    }

    fun coachPlayOnAfterBlunder() {
        _coachState.update { it.copy(blunderPausePending = false, pendingRetryFen = null) }
        triggerCoachEngineReply()
    }

    fun askCoachForPlan() {
        val st = _coachState.value
        if (!st.gameActive || st.engineThinking) return
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            _coachState.update { it.copy(engineThinking = true) }
            try {
                val cfg = _settings.value
                engine.applyConfig(EngineConfig(threads = cfg.threads, hashMb = cfg.hashMb, multiPv = 1, limitStrength = false, useNnue = cfg.useNnue))
                val fen = st.position.toFen()
                val best = engine.analyze(fen, emptyList(), depth = 8, multiPv = 1)
                val flippedFen = fen.split(' ').toMutableList().let { parts ->
                    if (parts.size >= 2) parts[1] = if (st.position.sideToMove == Color.WHITE) "b" else "w"
                    if (parts.size >= 4) parts[3] = "-"
                    parts.joinToString(" ")
                }
                val oppPos = ChessPosition.fromFen(flippedFen)
                val oppThreat = if (oppPos != null && !oppPos.inCheck(oppPos.sideToMove.opposite())) {
                    engine.analyze(flippedFen, emptyList(), depth = 6, multiPv = 1).bestMoveUci
                } else null
                val advice = CoachModeEngine.buildAskCoachAdvice(st.selectedCoach, st.position, best.bestMoveUci, oppThreat)
                _coachState.update { it.copy(planAdvice = advice, feedbackKey = it.feedbackKey + 1) }
            } catch (_: Exception) {
                // Safe no-op on cancellation
            } finally {
                _coachState.update { it.copy(engineThinking = false) }
            }
        }
    }

    private fun triggerCoachEngineReply() {
        val st = _coachState.value
        if (!st.gameActive || st.position.sideToMove == st.playerColor) return
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            _coachState.update { it.copy(engineThinking = true) }
            try {
                val cfg = _settings.value
                engine.applyConfig(EngineConfig(threads = cfg.threads, hashMb = cfg.hashMb, multiPv = 1, limitStrength = st.opponentElo < 2800, uciElo = st.opponentElo, useNnue = cfg.useNnue))
                val res = engine.analyze(STARTPOS_FEN, st.movesUci, depth = 0, movetimeMs = 500L, multiPv = 1)
                val cur = _coachState.value
                val mv = cur.position.parseUci(res.bestMoveUci) ?: cur.position.generateLegalMoves().firstOrNull() ?: return@launch
                val san = cur.position.toSan(mv)
                val after = cur.position.makeMoveCopy(mv)
                sound.playMove(mv, after.inCheck())
                val end = checkSimpleEnd(after)
                _coachState.update {
                    it.copy(
                        position = after,
                        movesUci = it.movesUci + mv.toUci(),
                        movesSan = it.movesSan + san,
                        gameActive = end == null,
                        gameResult = end?.first,
                        resultReason = end?.second
                    )
                }
            } finally {
                _coachState.update { it.copy(engineThinking = false) }
            }
        }
    }

    fun resignCoachGame() {
        coachJob?.cancel()
        _coachState.update {
            it.copy(
                gameActive = false,
                engineThinking = false,
                gameResult = if (it.playerColor == Color.WHITE) "0-1" else "1-0",
                resultReason = "Session finished"
            )
        }
    }

    fun reviewCurrentCoachGame() {
        val st = _coachState.value
        if (st.movesSan.isEmpty()) return
        val sb = StringBuilder()
        sb.appendLine("[Event \"ARCHON Coach Session (${st.selectedCoach.name})\"]")
        sb.appendLine("[White \"${if (st.playerColor == Color.WHITE) "You" else "Sparring (${st.opponentElo})"}\"]")
        sb.appendLine("[Black \"${if (st.playerColor == Color.BLACK) "You" else "Sparring (${st.opponentElo})"}\"]")
        sb.appendLine("[Result \"${st.gameResult ?: "*"}\"]")
        sb.appendLine()
        st.movesSan.forEachIndexed { idx, san ->
            if (idx % 2 == 0) sb.append("${idx / 2 + 1}. ")
            sb.append(san).append(' ')
        }
        sb.append(st.gameResult ?: "*")
        PgnFenParser.detectAndParse(sb.toString()).games.firstOrNull()?.let { g ->
            startGameReview(g, source = "Coach (${st.selectedCoach.name})")
        }
    }

    private fun checkSimpleEnd(pos: ChessPosition): Pair<String, String>? = when {
        pos.isCheckmate() -> (if (pos.sideToMove == Color.BLACK) "1-0" else "0-1") to "Checkmate!"
        pos.isStalemate() -> "1/2-1/2" to "Draw by stalemate"
        pos.isInsufficientMaterial() -> "1/2-1/2" to "Draw by insufficient material"
        else -> null
    }

    // -------------------------------------------------------------------------
    // Milestone 9: Autonomous Online Self-Learner ("ARCHON Auto-Learner")
    // -------------------------------------------------------------------------
    fun startAutoLearnNow(batchSize: Int) {
        autoLearnJob?.cancel()
        autoLearnJob = viewModelScope.launch {
            _brainBusy.value = true
            try {
                val cfg = _settings.value
                val outcome = autoLearner.runStudySession(batchSize = batchSize, threads = cfg.threads, hashMb = cfg.hashMb)
                updateSettings {
                    it.copy(
                        lastAutoLearnSummary = outcome.summary,
                        lastAutoLearnAtMs = System.currentTimeMillis()
                    )
                }
                refreshMistakesAndLogs()
                postBanner(outcome.summary)
            } finally {
                _brainBusy.value = false
            }
        }
    }

    fun stopAutoLearn() {
        autoLearner.cancel()
        autoLearnJob?.cancel()
        _brainBusy.value = false
    }

    fun setAutoLearnWifiEnabled(enabled: Boolean) {
        updateSettings { it.copy(autoLearnWifiEnabled = enabled) }
        val scheduled = AutoLearnWorker.setScheduled(getApplication(), enabled)
        postBanner(
            when {
                !scheduled -> "Background scheduler unavailable on this device."
                enabled -> "Auto-Study scheduled on Wi-Fi (every 12h)."
                else -> "Wi-Fi Auto-Study paused."
            }
        )
    }

    fun buildAutoCorpusShareIntent(): Intent? {
        val pgn = autoLearner.corpusPgnPath()
        if (!pgn.exists() || pgn.length() == 0L) {
            postBanner("Run Auto-Learner 'Study Now' first to build a corpus.")
            return null
        }
        val app = getApplication<Application>()
        val dir = File(app.cacheDir, "exports").apply { mkdirs() }
        val dst = File(dir, "archon_auto_corpus.pgn")
        pgn.copyTo(dst, overwrite = true)
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", dst)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/x-chess-pgn"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "ARCHON Auto-Learned GM Corpus (Colab NNUE)")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
        coachJob?.cancel()
        puzzleJob?.cancel()
        rushTimerJob?.cancel()
        autoLearnJob?.cancel()
        onlineEnrichJob?.cancel()
        autoLearner.cancel()
        connectivity.unregister()
        engine.close()
        sound.release()
    }
}
