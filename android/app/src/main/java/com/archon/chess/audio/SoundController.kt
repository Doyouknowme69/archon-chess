package com.archon.chess.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.archon.chess.R
import com.archon.chess.engine.ChessMove

class SoundController(context: Context) {
    private val pool: SoundPool
    private val moveId: Int
    private val captureId: Int
    private val checkId: Int
    private val castleId: Int
    private val promoteId: Int
    private val brilliantId: Int

    @Volatile
    var enabled: Boolean = true

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        val appCtx = context.applicationContext
        moveId = pool.load(appCtx, R.raw.move, 1)
        captureId = pool.load(appCtx, R.raw.capture, 1)
        checkId = pool.load(appCtx, R.raw.check, 1)
        castleId = pool.load(appCtx, R.raw.castle, 1)
        promoteId = pool.load(appCtx, R.raw.promote, 1)
        brilliantId = pool.load(appCtx, R.raw.brilliant, 1)
    }

    fun playMove(move: ChessMove, givesCheck: Boolean) {
        if (!enabled) return
        val id = when {
            givesCheck -> checkId
            move.promotion != null -> promoteId
            move.isCastle -> castleId
            move.isCapture -> captureId
            else -> moveId
        }
        pool.play(id, 0.85f, 0.85f, 1, 0, 1.0f)
    }

    fun playBrilliant() {
        if (!enabled) return
        pool.play(brilliantId, 0.9f, 0.9f, 2, 0, 1.0f)
    }

    fun release() {
        pool.release()
    }
}
