package com.archon.chess.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.archon.chess.R
import com.archon.chess.engine.ChessMove

class SoundController(context: Context) {
    private val pool: SoundPool?
    private val moveId: Int
    private val captureId: Int
    private val checkId: Int
    private val castleId: Int
    private val promoteId: Int
    private val brilliantId: Int

    @Volatile
    var enabled: Boolean = true

    init {
        var createdPool: SoundPool? = null
        var m = 0
        var cap = 0
        var chk = 0
        var cst = 0
        var pro = 0
        var bri = 0
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            val appCtx = context.applicationContext
            m = sp.load(appCtx, R.raw.move, 1)
            cap = sp.load(appCtx, R.raw.capture, 1)
            chk = sp.load(appCtx, R.raw.check, 1)
            cst = sp.load(appCtx, R.raw.castle, 1)
            pro = sp.load(appCtx, R.raw.promote, 1)
            bri = sp.load(appCtx, R.raw.brilliant, 1)
            createdPool = sp
        } catch (_: Throwable) {
            createdPool = null
        }
        pool = createdPool
        moveId = m
        captureId = cap
        checkId = chk
        castleId = cst
        promoteId = pro
        brilliantId = bri
    }

    fun playMove(move: ChessMove, givesCheck: Boolean) {
        if (!enabled) return
        val sp = pool ?: return
        val id = when {
            givesCheck -> checkId
            move.promotion != null -> promoteId
            move.isCastle -> castleId
            move.isCapture -> captureId
            else -> moveId
        }
        if (id == 0) return
        try {
            sp.play(id, 0.85f, 0.85f, 1, 0, 1.0f)
        } catch (_: Throwable) {
        }
    }

    fun playBrilliant() {
        if (!enabled || brilliantId == 0) return
        try {
            pool?.play(brilliantId, 0.9f, 0.9f, 2, 0, 1.0f)
        } catch (_: Throwable) {
        }
    }

    fun release() {
        try {
            pool?.release()
        } catch (_: Throwable) {
        }
    }
}
