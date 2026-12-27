package com.archon.chess.ui

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaySessionTest {

    @Test
    fun whiteHumanMoveUpdatesBoardAndTriggersBlackTurn() {
        val initial = PlayState(
            mode = PlayMode.BOTS,
            playerColor = Color.WHITE,
            gameActive = true,
            engineThinking = false,
            timeControl = TimeControlPreset.BLITZ_3_2,
            whiteTimeMs = 180_000L,
            blackTimeMs = 180_000L
        )
        assertTrue(PlaySessionLogic.isInteractive(initial))
        val e4 = initial.position.parseUci("e2e4")!!
        val res = PlaySessionLogic.applyHumanMove(initial, e4)

        assertTrue("White move e2e4 must be accepted", res.accepted)
        assertTrue("Engine reply must be triggered after White move", res.shouldTriggerEngine)
        assertEquals(Color.BLACK, res.state.position.sideToMove)
        assertEquals(listOf("e2e4"), res.state.movesUci)
        assertEquals(listOf("e4"), res.state.movesSan)
        assertEquals(182_000L, res.state.whiteTimeMs)
        assertFalse("Input locked until Black replies", PlaySessionLogic.isInteractive(res.state))
    }

    @Test
    fun blackHumanMoveAcceptedAfterWhiteEngineOpeningMove() {
        val initial = PlayState(
            mode = PlayMode.BOTS,
            playerColor = Color.BLACK,
            flipped = true,
            gameActive = true,
            engineThinking = true,
            timeControl = TimeControlPreset.RAPID_10_0,
            whiteTimeMs = 600_000L,
            blackTimeMs = 600_000L
        )
        // Human cannot move while White engine is thinking.
        assertFalse(PlaySessionLogic.isInteractive(initial))

        // White engine plays 1. e4.
        val engineRes = PlaySessionLogic.applyEngineMove(initial, "e2e4")
        assertTrue(engineRes.accepted)
        assertFalse("engineThinking must be unlocked immediately", engineRes.state.engineThinking)
        assertEquals(Color.BLACK, engineRes.state.position.sideToMove)
        assertTrue("Black human input must be unlocked after engine reply", PlaySessionLogic.isInteractive(engineRes.state))

        // Black human responds 1... e5.
        val e5 = engineRes.state.position.parseUci("e7e5")!!
        val humanRes = PlaySessionLogic.applyHumanMove(engineRes.state, e5)
        assertTrue("Black move e7e5 must be accepted", humanRes.accepted)
        assertTrue("Engine should reply after Black move", humanRes.shouldTriggerEngine)
        assertEquals(Color.WHITE, humanRes.state.position.sideToMove)
        assertEquals(listOf("e2e4", "e7e5"), humanRes.state.movesUci)
        assertEquals(listOf("e4", "e5"), humanRes.state.movesSan)
    }

    @Test
    fun passAndPlayAcceptsAlternatingMovesWithoutEngine() {
        var st = PlayState(
            mode = PlayMode.PASS_AND_PLAY,
            orientationMode = OrientationMode.AUTO_FLIP,
            whitePlayerName = "Alice",
            blackPlayerName = "Bob",
            gameActive = true,
            timeControl = TimeControlPreset.BLITZ_5_3,
            whiteTimeMs = 300_000L,
            blackTimeMs = 300_000L
        )

        // 1. e4 (White)
        val w1 = PlaySessionLogic.applyHumanMove(st, st.position.parseUci("e2e4")!!)
        assertTrue(w1.accepted)
        assertFalse("Pass & Play must never invoke engine", w1.shouldTriggerEngine)
        assertTrue("AUTO_FLIP must flip board for Black", w1.state.flipped)
        assertEquals(Color.BLACK, w1.state.position.sideToMove)
        assertEquals(303_000L, w1.state.whiteTimeMs)
        st = w1.state

        // 1... c5 (Black)
        val b1 = PlaySessionLogic.applyHumanMove(st, st.position.parseUci("c7c5")!!)
        assertTrue(b1.accepted)
        assertFalse("Pass & Play must never invoke engine", b1.shouldTriggerEngine)
        assertFalse("AUTO_FLIP must flip board back for White", b1.state.flipped)
        assertEquals(Color.WHITE, b1.state.position.sideToMove)
        assertEquals(303_000L, b1.state.blackTimeMs)
        st = b1.state

        // 2. Nf3 (White)
        val w2 = PlaySessionLogic.applyHumanMove(st, st.position.parseUci("g1f3")!!)
        assertTrue(w2.accepted)
        assertFalse("Pass & Play must never invoke engine", w2.shouldTriggerEngine)
        assertTrue(w2.state.flipped)
        assertEquals(listOf("e2e4", "c7c5", "g1f3"), w2.state.movesUci)
    }

    @Test
    fun invalidEngineMoveStillUnlocksInput() {
        val st = PlayState(
            mode = PlayMode.ENGINE,
            playerColor = Color.WHITE,
            gameActive = true,
            engineThinking = true,
            position = ChessPosition.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")!!
        )
        // Corrupt/illegal UCI triggers safe legal fallback and unlocks engineThinking.
        val out = PlaySessionLogic.applyEngineMove(st, "0000")
        assertFalse(out.state.engineThinking)
        assertTrue(out.accepted)
    }

    @Test
    fun capturedPiecesAndMaterialDiffWorkCorrectly() {
        val pos = ChessPosition.fromFen("rnbqkbnr/ppp1pppp/8/8/3p4/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")!!
        val cap = PlaySessionLogic.computeCaptured(pos)
        assertTrue(cap.whiteCaptured.isEmpty())
        assertTrue(cap.blackCaptured.isEmpty())
        assertEquals(0, cap.whiteMaterialDiff)

        // White captured Black's queen & knight, Black captured White's pawn.
        val pos2 = ChessPosition.fromFen("r1b1kbnr/pppppppp/8/8/8/8/PPPPPPP1/RNBQKBNR w KQkq - 0 1")!!
        val cap2 = PlaySessionLogic.computeCaptured(pos2)
        assertEquals(listOf(PieceType.QUEEN, PieceType.KNIGHT), cap2.whiteCaptured)
        assertEquals(listOf(PieceType.PAWN), cap2.blackCaptured)
        assertEquals(11, cap2.whiteMaterialDiff)
    }

    @Test
    fun clockTimeoutTriggersResultModalAndFormatIsCrisp() {
        val st = PlayState(
            mode = PlayMode.PASS_AND_PLAY,
            whitePlayerName = "Alice",
            blackPlayerName = "Bob",
            gameActive = true,
            timeControl = TimeControlPreset.BULLET_1_0,
            whiteTimeMs = 500L,
            blackTimeMs = 30_000L
        )
        val flagged = PlaySessionLogic.tickClock(st, 600L)
        assertFalse(flagged.gameActive)
        assertEquals("0-1", flagged.gameResult)
        assertTrue(flagged.showResultModal)
        assertNotNull(flagged.resultReason)
        assertEquals("0:30", PlaySessionLogic.formatClockMs(30_000L))
        assertEquals("9.4", PlaySessionLogic.formatClockMs(9_400L))
    }
}
