package com.archon.chess.analysis

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccuracyAndMotifTest {

    @Test
    fun expectedPointsAndMateOrderingAreMonotonic() {
        assertEquals(0.5, ExpectedPoints.fromCentipawns(0), 1e-9)
        assertTrue(ExpectedPoints.fromCentipawns(300) > ExpectedPoints.fromCentipawns(100))
        assertTrue(ExpectedPoints.fromScore(EvalScore(30000, true, 1)) > ExpectedPoints.fromScore(EvalScore(30000, true, 3)))
        assertTrue(ExpectedPoints.fromScore(EvalScore(30000, true, 10)) > ExpectedPoints.fromCentipawns(2400))
        assertTrue(ExpectedPoints.fromScore(EvalScore(-30000, true, -1)) < ExpectedPoints.fromScore(EvalScore(-30000, true, -5)))
    }

    @Test
    fun accuracyCurveAndEloCalibrationMatchSpec() {
        assertEquals(100.0, AccuracyCalculator.moveAccuracy(0.0), 0.05)
        val smallLoss = AccuracyCalculator.moveAccuracy(0.05)
        val bigLoss = AccuracyCalculator.moveAccuracy(0.30)
        assertTrue("small=$smallLoss should be ~75-85", smallLoss in 72.0..88.0)
        assertTrue("big=$bigLoss should be < 30", bigLoss < 30.0)
        assertEquals(0.0, AccuracyCalculator.moveAccuracy(1.0), 0.01)

        val highElo = AccuracyCalculator.estimateElo(95.0)
        val midElo = AccuracyCalculator.estimateElo(75.0)
        val lowElo = AccuracyCalculator.estimateElo(50.0)
        assertTrue(highElo > midElo && midElo > lowElo)

        val phases = AccuracyCalculator.phaseGrades(
            listOf(
                Triple(GamePhase.OPENING, 0.52, 96.0),
                Triple(GamePhase.MIDDLEGAME, 0.65, 81.0),
                Triple(GamePhase.ENDGAME, 0.80, 91.0)
            )
        )
        assertEquals(3, phases.size)
        assertEquals("S", phases[0].letter)
    }

    @Test
    fun detectsForkPinSkewerDiscoveredCheckAndBackRankMate() {
        // Fork (K+R)
        val forkPos = ChessPosition.fromFen("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1")!!
        val forkMove = forkPos.parseUci("d5c7")!!
        val forkInsight = TacticalMotifDetector.detect(forkPos, forkMove, "d5c7", MoveClass.GREAT, listOf("d5c7"))
        assertTrue(TacticalMotif.FORK in forkInsight.motifs)

        // Back-rank mate
        val brPos = ChessPosition.fromFen("6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1")!!
        val brMove = brPos.parseUci("d1d8")!!
        val brInsight = TacticalMotifDetector.detect(brPos, brMove, "d1d8", MoveClass.BEST, listOf("d1d8"))
        assertTrue(TacticalMotif.BACK_RANK_MATE in brInsight.motifs)

        // Discovered check (Re1 checks Ke8 while Nc3 attacks Qa4; knight attacks only 1 piece so NOT a fork)
        val dcPos = ChessPosition.fromFen("4k3/8/8/8/q7/8/4N3/4R1K1 w - - 0 1")!!
        val dcMove = dcPos.parseUci("e2c3")!!
        val dcInsight = TacticalMotifDetector.detect(dcPos, dcMove, "e2c3", MoveClass.GREAT, listOf("e2c3"))
        assertTrue(TacticalMotif.DISCOVERED_CHECK in dcInsight.motifs)
        assertFalse(TacticalMotif.FORK in dcInsight.motifs)

        // Pin (Rb1 -> b5 pinning Nb5 to Kb8)
        val pinPos = ChessPosition.fromFen("1k6/8/8/1n6/8/8/8/1R4K1 w - - 0 1")!!
        val pinMove = pinPos.parseUci("b1b5")!! // captures directly; test non-capture pin from b1 to b4
        val pinPos2 = ChessPosition.fromFen("1k6/8/8/1n6/8/8/8/R5K1 w - - 0 1")!!
        val pinMove2 = pinPos2.parseUci("a1b1")!!
        val pinInsight = TacticalMotifDetector.detect(pinPos2, pinMove2, "a1b1", MoveClass.GREAT, listOf("a1b1"))
        assertTrue(TacticalMotif.PIN in pinInsight.motifs)
        assertEquals("b1b5", pinMove.toUci())

        // Skewer (Ra1->e1 skewer? Put Black Q on e5, K on e8 -> Ra1-e1)
        val skPos = ChessPosition.fromFen("4k3/8/8/4q3/8/8/8/R5K1 w - - 0 1")!!
        val skMove = skPos.parseUci("a1e1")!!
        val skInsight = TacticalMotifDetector.detect(skPos, skMove, "a1e1", MoveClass.GREAT, listOf("a1e1"))
        // Note: Black Q is in front of Black K -> PIN (since K is behind Q!). Reverse for SKEWER:
        val skPos2 = ChessPosition.fromFen("4q3/8/8/4k3/8/8/8/R5K1 w - - 0 1")!!
        val skMove2 = skPos2.parseUci("a1e1")!!
        val skInsight2 = TacticalMotifDetector.detect(skPos2, skMove2, "a1e1", MoveClass.GREAT, listOf("a1e1"))
        assertTrue(TacticalMotif.PIN in skInsight.motifs)
        assertTrue(TacticalMotif.SKEWER in skInsight2.motifs)
    }

    @Test
    fun ecoTrieMatchesLongestOpeningAndContinuations() {
        val sampleJson = """
            [{"e":"C50","n":"Italian Game","u":"e2e4 e7e5 g1f3 b8c6 f1c4"},
             {"e":"C53","n":"Italian Game: Classical Variation","u":"e2e4 e7e5 g1f3 b8c6 f1c4 f8c5"},
             {"e":"C20","n":"King's Pawn Game","u":"e2e4 e7e5"}]
        """.trimIndent()
        val trie = EcoOpeningTrie.fromCompactJson(sampleJson)
        assertEquals(3, trie.entryCount)

        val line = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "f8c5")
        val found = trie.findOpening(line)
        assertNotNull(found)
        assertEquals("C53", found?.eco)
        assertEquals(6, trie.bookDepth(line))
        assertEquals(1, trie.continuations(listOf("e2e4", "e7e5")).size)
    }
}
