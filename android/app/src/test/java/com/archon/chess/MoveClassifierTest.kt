package com.archon.chess.analysis

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.EvalScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveClassifierTest {

    @Test
    fun classifiesBookMove() {
        val pos = ChessPosition.startpos()
        val move = pos.parseUci("e2e4")!!
        val res = MoveClassifier.classify(
            ClassificationInput(
                positionBefore = pos,
                playedMove = move,
                bestMoveUci = "e2e4",
                bestEval = EvalScore(30),
                secondEval = EvalScore(25),
                playedEval = EvalScore(30),
                isBookMove = true,
                priorOpponentEpLoss = 0.0
            )
        )
        assertEquals(MoveClass.BOOK, res.moveClass)
    }

    @Test
    fun classifiesBrilliantKnightSacrifice() {
        // White knight on g5 captures f7 guarded by Ke8 (bishop on e2 does NOT defend f7 -> SEE = -220).
        val pos = ChessPosition.fromFen("r1bqk2r/pppp1ppp/2n2n2/2b1p1N1/4P3/8/PPPPBPPP/RNBQK2R w KQkq - 4 4")!!
        val sacMove = pos.parseUci("g5f7")!!
        assertTrue(MoveClassifier.isGenuineNonPawnSacrifice(pos, sacMove))

        val res = MoveClassifier.classify(
            ClassificationInput(
                positionBefore = pos,
                playedMove = sacMove,
                bestMoveUci = "g5f7",
                bestEval = EvalScore(240),     // EP ~0.708 (< 0.85)
                secondEval = EvalScore(40),    // EP ~0.537 (gap ~0.171 >= 0.08)
                playedEval = EvalScore(235),   // EP loss ~0.004 (<= 0.02)
                isBookMove = false,
                priorOpponentEpLoss = 0.0
            )
        )
        assertEquals(MoveClass.BRILLIANT, res.moveClass)
        assertTrue(res.isSacrifice)
    }

    @Test
    fun classifiesBrilliantExchangeSacrifice() {
        // Rook captures guarded bishop (SEE = 330 - 500 = -170 <= -150).
        val pos = ChessPosition.fromFen("4k3/3p4/4b3/8/8/8/4R3/4K3 w - - 0 1")!!
        val rxB = pos.parseUci("e2e6")!!
        assertTrue(MoveClassifier.isGenuineNonPawnSacrifice(pos, rxB))
        val res = MoveClassifier.classify(
            ClassificationInput(
                positionBefore = pos,
                playedMove = rxB,
                bestMoveUci = "e2e6",
                bestEval = EvalScore(200),
                secondEval = EvalScore(0),
                playedEval = EvalScore(200),
                isBookMove = false,
                priorOpponentEpLoss = 0.0
            )
        )
        assertEquals(MoveClass.BRILLIANT, res.moveClass)
    }

    @Test
    fun rejectsBrilliantWhenAlreadyWinningOrNotUnique() {
        val pos = ChessPosition.fromFen("r1bqk2r/pppp1ppp/2n2n2/2b1p1N1/4P3/8/PPPPBPPP/RNBQK2R w KQkq - 4 4")!!
        val sacMove = pos.parseUci("g5f7")!!

        // Too winning already (EP(+700) ~0.929 >= 0.85) -> should NOT be Brilliant.
        val tooWinning = MoveClassifier.classify(
            ClassificationInput(pos, sacMove, "g5f7", EvalScore(700), EvalScore(200), EvalScore(700), false, 0.0)
        )
        assertFalse(tooWinning.moveClass == MoveClass.BRILLIANT)
        assertEquals(MoveClass.BEST, tooWinning.moveClass)

        // Not unique (gap < 0.08) -> should NOT be Brilliant.
        val notUnique = MoveClassifier.classify(
            ClassificationInput(pos, sacMove, "g5f7", EvalScore(150), EvalScore(120), EvalScore(150), false, 0.0)
        )
        assertEquals(MoveClass.BEST, notUnique.moveClass)
    }

    @Test
    fun classifiesGreatOnlyMoveSave() {
        val pos = ChessPosition.fromFen("4k3/8/8/8/8/8/4R3/4K3 w - - 0 1")!!
        val move = pos.parseUci("e2e8")!! // safe non-sacrifice (Wait: e8 is attacked by k -> pick e2e5!)
        val quiet = pos.parseUci("e2e5")!!
        val res = MoveClassifier.classify(
            ClassificationInput(
                positionBefore = pos,
                playedMove = quiet,
                bestMoveUci = "e2e5",
                bestEval = EvalScore(300),
                secondEval = EvalScore(-50), // huge gap >> 0.12
                playedEval = EvalScore(300),
                isBookMove = false,
                priorOpponentEpLoss = 0.0
            )
        )
        assertEquals(MoveClass.GREAT, res.moveClass)
        assertEquals("e2e8", move.toUci())
    }

    @Test
    fun classifiesBestExcellentGoodInaccuracyMistakeBlunderAndMiss() {
        val pos = ChessPosition.startpos()
        val e4 = pos.parseUci("e2e4")!!
        val d4 = pos.parseUci("d2d4")!!

        // Best (top move)
        assertEquals(
            MoveClass.BEST,
            MoveClassifier.classify(ClassificationInput(pos, e4, "e2e4", EvalScore(30), EvalScore(25), EvalScore(30), false, 0.0)).moveClass
        )
        // Excellent (EP loss ~0.03)
        assertEquals(
            MoveClass.EXCELLENT,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(30), EvalScore(25), EvalScore(-5), false, 0.0)).moveClass
        )
        // Good (EP loss ~0.06)
        assertEquals(
            MoveClass.GOOD,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(30), EvalScore(25), EvalScore(-38), false, 0.0)).moveClass
        )
        // Inaccuracy (EP loss ~0.11)
        assertEquals(
            MoveClass.INACCURACY,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(50), EvalScore(40), EvalScore(-72), false, 0.0)).moveClass
        )
        // Mistake (EP loss ~0.19)
        assertEquals(
            MoveClass.MISTAKE,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(100), EvalScore(90), EvalScore(-110), false, 0.0)).moveClass
        )
        // Blunder (EP loss > 0.24)
        assertEquals(
            MoveClass.BLUNDER,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(200), EvalScore(180), EvalScore(-200), false, 0.0)).moveClass
        )
        // Mate Blunder (allows forced mate)
        assertEquals(
            MoveClass.BLUNDER,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(0), EvalScore(-10), EvalScore(-30000, true, -2), false, 0.0)).moveClass
        )
        // Miss (opponent previously blundered >= 0.14 EP and mover failed to punish >= 0.10 EP loss)
        assertEquals(
            MoveClass.MISS,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(220), EvalScore(10), EvalScore(40), false, 0.22)).moveClass
        )
    }
}
