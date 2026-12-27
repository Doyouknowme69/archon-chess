package com.archon.chess.engine

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Immutable
data class EngineLine(
    val multipv: Int,
    val depth: Int,
    val seldepth: Int,
    val eval: EvalScore,
    val wdl: Wdl,
    val nodes: Long,
    val nps: Long,
    val pvUci: List<String>
) {
    val firstMoveUci: String? get() = pvUci.firstOrNull()
}

@Immutable
data class EngineSearchResult(
    val bestMoveUci: String,
    val lines: List<EngineLine>
)

data class EngineConfig(
    val threads: Int = 2,
    val hashMb: Int = 32,
    val multiPv: Int = 3,
    val showWdl: Boolean = true,
    val limitStrength: Boolean = false,
    val uciElo: Int = 1500,
    val useExp: Boolean = true,
    val useNnue: Boolean = true
)

/**
 * Abstract engine contract so JVM JUnit tests can supply deterministic search snapshots
 * while Android production runs exclusively against `libarchon.so`.
 */
interface AnalysisEngine {
    suspend fun analyze(
        startFen: String,
        movesUci: List<String>,
        depth: Int,
        movetimeMs: Long = 0L,
        multiPv: Int = 3,
        onLiveLine: ((EngineLine) -> Unit)? = null
    ): EngineSearchResult

    fun stop()
}

/**
 * Coroutine + StateFlow lifecycle wrapper around [NativeEngine] (`libarchon.so`).
 * Safe defaults tuned for 6 GB RAM Android devices (2 threads, 32 MB Hash).
 */
class ArchonEngine : AnalysisEngine, AutoCloseable {
    private val native = NativeEngine()
    private val searchMutex = Mutex()
    private var handle: Long = if (NativeEngine.isLibraryLoaded) native.nativeCreate() else 0L

    private val _liveLines = MutableStateFlow<List<EngineLine>>(emptyList())
    val liveLines: StateFlow<List<EngineLine>> = _liveLines.asStateFlow()

    private val _nnueInfo = MutableStateFlow("Engine not initialized")
    val nnueInfo: StateFlow<String> = _nnueInfo.asStateFlow()

    private val _expCount = MutableStateFlow(0L)
    val expCount: StateFlow<Long> = _expCount.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    val isAvailable: Boolean get() = handle != 0L

    init {
        if (handle != 0L) {
            applyConfig(EngineConfig())
            refreshStatus()
        }
    }

    fun applyConfig(config: EngineConfig) {
        if (handle == 0L) return
        native.nativeSetOptionInt(handle, "Threads", config.threads.coerceIn(1, 4))
        native.nativeSetOptionInt(handle, "Hash", config.hashMb.coerceIn(16, 256))
        native.nativeSetOptionInt(handle, "MultiPV", config.multiPv.coerceIn(1, 5))
        native.nativeSetOptionBool(handle, "UCI_ShowWDL", config.showWdl)
        native.nativeSetOptionBool(handle, "UCI_LimitStrength", config.limitStrength)
        native.nativeSetOptionInt(handle, "UCI_Elo", config.uciElo.coerceIn(400, 2800))
        native.nativeSetOptionBool(handle, "UseExp", config.useExp)
        native.nativeSetUseNnue(handle, config.useNnue)
        refreshStatus()
    }

    fun newGame() {
        if (handle == 0L) return
        native.nativeNewGame(handle)
        _liveLines.value = emptyList()
    }

    fun loadNnueBytes(bytes: ByteArray, label: String): Boolean {
        if (handle == 0L) return false
        val ok = native.nativeLoadNnueBytes(handle, bytes, label)
        refreshStatus()
        return ok
    }

    fun loadNnueFile(path: String): Boolean {
        if (handle == 0L) return false
        val ok = native.nativeLoadNnueFile(handle, path)
        refreshStatus()
        return ok
    }

    fun isNnueLoaded(): Boolean = handle != 0L && native.nativeIsNnueLoaded(handle)

    fun loadExpFile(path: String): Boolean {
        if (handle == 0L) return false
        val ok = native.nativeLoadExp(handle, path)
        _expCount.value = native.nativeExpCount(handle)
        return ok
    }

    fun saveExpFile(path: String): Boolean {
        if (handle == 0L) return false
        val ok = native.nativeSaveExp(handle, path)
        _expCount.value = native.nativeExpCount(handle)
        return ok
    }

    fun setSyzygyPath(path: String): Boolean {
        if (handle == 0L) return false
        return native.nativeSetSyzygyPath(handle, path)
    }

    suspend fun teachFromGame(
        startFen: String,
        movesUci: List<String>,
        sideToLearn: Color,
        dropThresholdCp: Int = 120,
        researchDepth: Int = 8
    ): Int = withContext(Dispatchers.Default) {
        if (handle == 0L) return@withContext 0
        searchMutex.withLock {
            val learned = native.nativeTeachGame(
                handle,
                startFen,
                movesUci.joinToString(" "),
                sideToLearn.code,
                dropThresholdCp,
                researchDepth
            )
            _expCount.value = native.nativeExpCount(handle)
            learned
        }
    }

    suspend fun benchmarkNps(depth: Int = 7): Long = withContext(Dispatchers.Default) {
        if (handle == 0L) return@withContext 0L
        searchMutex.withLock {
            native.nativeBenchmarkNps(handle, depth)
        }
    }

    override suspend fun analyze(
        startFen: String,
        movesUci: List<String>,
        depth: Int,
        movetimeMs: Long,
        multiPv: Int,
        onLiveLine: ((EngineLine) -> Unit)?
    ): EngineSearchResult = withContext(Dispatchers.Default) {
        if (handle == 0L) {
            return@withContext EngineSearchResult("0000", emptyList())
        }
        searchMutex.withLock {
            _isSearching.value = true
            val latestByPv = LinkedHashMap<Int, EngineLine>()
            var lastEmitMs = 0L
            val emitIntervalMs = 80L // ~12 Hz cap so 250k+ NPS search never floods Compose
            val listener = object : NativeEngine.SearchInfoListener {
                override fun onSearchInfo(
                    multipv: Int,
                    depth: Int,
                    seldepth: Int,
                    scoreCp: Int,
                    isMate: Boolean,
                    mateInMoves: Int,
                    wdlW: Int,
                    wdlD: Int,
                    wdlL: Int,
                    nodes: Long,
                    nps: Long,
                    pvUci: String
                ) {
                    val line = EngineLine(
                        multipv = multipv,
                        depth = depth,
                        seldepth = seldepth,
                        eval = EvalScore(scoreCp, isMate, mateInMoves),
                        wdl = Wdl(wdlW, wdlD, wdlL),
                        nodes = nodes,
                        nps = nps,
                        pvUci = pvUci.split(' ').filter { it.isNotBlank() }
                    )
                    val now = android.os.SystemClock.elapsedRealtime()
                    val shouldEmit = synchronized(latestByPv) {
                        latestByPv[multipv] = line
                        if (lastEmitMs == 0L || (now - lastEmitMs) >= emitIntervalMs) {
                            lastEmitMs = now
                            _liveLines.value = latestByPv.values.sortedBy { it.multipv }
                            true
                        } else {
                            false
                        }
                    }
                    if (shouldEmit) {
                        onLiveLine?.invoke(line)
                    }
                }
            }
            try {
                val bestMove = native.nativeSearch(
                    handle,
                    startFen,
                    movesUci.joinToString(" "),
                    depth,
                    movetimeMs,
                    multiPv.coerceIn(1, 5),
                    listener
                )
                val sorted = synchronized(latestByPv) {
                    latestByPv.values.sortedBy { it.multipv }
                }
                _liveLines.value = sorted
                EngineSearchResult(bestMove, sorted)
            } finally {
                _isSearching.value = false
            }
        }
    }

    override fun stop() {
        if (handle != 0L) {
            native.nativeStop(handle)
        }
    }

    fun refreshStatus() {
        if (handle == 0L) return
        _nnueInfo.value = native.nativeNnueInfo(handle)
        _expCount.value = native.nativeExpCount(handle)
    }

    override fun close() {
        if (handle != 0L) {
            native.nativeStop(handle)
            native.nativeDestroy(handle)
            handle = 0L
        }
    }
}
