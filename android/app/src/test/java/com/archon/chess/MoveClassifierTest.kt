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
        val pos = ChessPosition.fromFen("3k4/8/8/8/8/8/4R3/4K3 w - - 0 1")!!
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
        // Excellent (EP loss ~0.025 <= 0.03)
        assertEquals(
            MoveClass.EXCELLENT,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(30), EvalScore(25), EvalScore(2), false, 0.0)).moveClass
        )
        // Good (EP loss ~0.04 < 0.05)
        assertEquals(
            MoveClass.GOOD,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(30), EvalScore(25), EvalScore(-15), false, 0.0)).moveClass
        )
        // Inaccuracy (winPctLoss ~7% in [5%, 10%))
        assertEquals(
            MoveClass.INACCURACY,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(50), EvalScore(40), EvalScore(-26), false, 0.0)).moveClass
        )
        // Mistake (winPctLoss ~14% in [10%, 18%))
        assertEquals(
            MoveClass.MISTAKE,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(100), EvalScore(90), EvalScore(-60), false, 0.0)).moveClass
        )
        // Blunder (winPctLoss >= 18%)
        assertEquals(
            MoveClass.BLUNDER,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(200), EvalScore(180), EvalScore(-200), false, 0.0)).moveClass
        )
        // Mate Blunder (allows forced mate)
        assertEquals(
            MoveClass.BLUNDER,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(0), EvalScore(-10), EvalScore(-30000, true, -2), false, 0.0)).moveClass
        )
        // Miss (opponent previously blundered >= 0.14 EP and mover failed to punish >= 10% winPct loss)
        assertEquals(
            MoveClass.MISS,
            MoveClassifier.classify(ClassificationInput(pos, d4, "e2e4", EvalScore(220), EvalScore(10), EvalScore(40), false, 0.22)).moveClass
        )
    }

    @Test
    fun checkmatesAreNeverClassifiedAsErrorsForWhiteOrBlack() {
        // White Scholar's Mate: 4. Qxf7#
        val scholarPos = ChessPosition.fromFen("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4")!!
        val qxf7 = scholarPos.parseUci("h5f7")!!
        // Even if noisy engine passed EvalScore(0) after mate, MoveClassifier MUST celebrate checkmate!
        val resScholar = MoveClassifier.classify(
            ClassificationInput(scholarPos, qxf7, "d2d3", EvalScore(30000, true, 1), EvalScore(50), EvalScore(0), false, 0.25)
        )
        assertTrue(resScholar.moveClass in listOf(MoveClass.BEST, MoveClass.GREAT, MoveClass.BRILLIANT))
        assertEquals(0.0, resScholar.epLoss, 1e-9)

        // White back-rank mate: Rd8#
        val brPos = ChessPosition.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")!!
        val rd8 = brPos.parseUci("d1d8")!!
        val resRd8 = MoveClassifier.classify(
            ClassificationInput(brPos, rd8, "d1d8", EvalScore(30000, true, 1), EvalScore(100), EvalScore(0), false, 0.0)
        )
        assertTrue(resRd8.moveClass in listOf(MoveClass.BEST, MoveClass.GREAT, MoveClass.BRILLIANT))

        // Black Fool's Mate: 2... Qh4#
        val foolsPos = ChessPosition.fromFen("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2")!!
        val qh4 = foolsPos.parseUci("d8h4")!!
        val resQh4 = MoveClassifier.classify(
            ClassificationInput(foolsPos, qh4, "d8h4", EvalScore(30000, true, 1), EvalScore(80), EvalScore(0), false, 0.30)
        )
        assertTrue(resQh4.moveClass in listOf(MoveClass.BEST, MoveClass.GREAT, MoveClass.BRILLIANT))

        // EvalScore & ExpectedPoints handle delivered checkmate (mateInMoves == 0)
        val whiteMate = EvalScore(EvalScore.MATE_CP, true, 0)
        val blackMate = EvalScore(-EvalScore.MATE_CP, true, 0)
        assertEquals(1.0, ExpectedPoints.fromScore(whiteMate), 1e-9)
        assertEquals(0.0, ExpectedPoints.fromScore(blackMate), 1e-9)
        assertEquals("#", whiteMate.displayText(true))
        assertEquals("#", blackMate.displayText(true))
        assertFalse(ExpectedPoints.isMateBlunder(EvalScore(EvalScore.MATE_CP, true, 1), whiteMate))
    }

    @Test
    fun playingEngineBestMoveAndHighAdvantageDropAreNeverBlunders() {
        val pos = ChessPosition.startpos()
        val e4 = pos.parseUci("e2e4")!!
        // Engine depth noise claims playedEval dropped, yet playedUci == bestMoveUci -> MUST stay BEST!
        val bestNoise = MoveClassifier.classify(
            ClassificationInput(pos, e4, "e2e4", EvalScore(300), EvalScore(280), EvalScore(-50), false, 0.20)
        )
        assertEquals(MoveClass.BEST, bestNoise.moveClass)

        // Winning +10.0 -> +8.5 is tiny win-probability shift (~1.8%) -> NEVER Blunder/Mistake/Inaccuracy!
        val d4 = pos.parseUci("d2d4")!!
        val winningShift = MoveClassifier.classify(
            ClassificationInput(pos, d4, "e2e4", EvalScore(1000), EvalScore(950), EvalScore(850), false, 0.0)
        )
        assertTrue(winningShift.moveClass in listOf(MoveClass.BEST, MoveClass.EXCELLENT))
    }
}
