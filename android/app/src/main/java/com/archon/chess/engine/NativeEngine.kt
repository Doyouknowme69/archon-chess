package com.archon.chess.engine

/**
 * Direct JNI bridge to `libarchon.so` (`engine/src/jni_bridge.cpp`).
 * Every external function name, parameter list, and callback signature MUST stay
 * 100% verbatim-matched with `engine/src/jni_bridge.cpp`.
 */
class NativeEngine {

    interface SearchInfoListener {
        /**
         * Invoked from native search thread with JNI descriptor:
         * `(IIIIZIIIIJJLjava/lang/String;)V`
         */
        fun onSearchInfo(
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
        )
    }

    external fun nativeCreate(): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeNewGame(handle: Long)
    external fun nativeSetOptionInt(handle: Long, name: String, value: Int)
    external fun nativeSetOptionBool(handle: Long, name: String, value: Boolean)
    external fun nativeSetSyzygyPath(handle: Long, path: String): Boolean
    external fun nativeLoadExp(handle: Long, path: String): Boolean
    external fun nativeSaveExp(handle: Long, path: String): Boolean
    external fun nativeExpCount(handle: Long): Long
    external fun nativeTeachGame(
        handle: Long,
        startFen: String,
        movesUci: String,
        sideToLearn: Int,
        dropThresholdCp: Int,
        researchDepth: Int
    ): Int

    external fun nativeSearch(
        handle: Long,
        fen: String,
        movesUci: String,
        depth: Int,
        movetimeMs: Long,
        multipv: Int,
        listener: SearchInfoListener?
    ): String

    external fun nativeStop(handle: Long)
    external fun nativeBenchmarkNps(handle: Long, depth: Int): Long
    external fun nativeLoadNnueFile(handle: Long, path: String): Boolean
    external fun nativeLoadNnueBytes(handle: Long, bytes: ByteArray, label: String): Boolean
    external fun nativeSetUseNnue(handle: Long, enabled: Boolean)
    external fun nativeIsNnueLoaded(handle: Long): Boolean
    external fun nativeNnueInfo(handle: Long): String

    companion object {
        @Volatile
        var isLibraryLoaded: Boolean = false
            private set

        @Volatile
        var loadError: String? = null
            private set

        init {
            isLibraryLoaded = try {
                System.loadLibrary("archon")
                loadError = null
                true
            } catch (t: Throwable) {
                loadError = "${t.javaClass.simpleName}: ${t.message ?: "Failed to load libarchon.so"}"
                false
            }
        }
    }
}
