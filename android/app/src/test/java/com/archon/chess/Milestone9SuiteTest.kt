package com.archon.chess

import com.archon.chess.analysis.MoveClass
import com.archon.chess.coach.COACH_PERSONAS
import com.archon.chess.coach.CoachModeEngine
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.EvalScore
import com.archon.chess.mistakes.MistakeFilter
import com.archon.chess.mistakes.MistakeTimeFormatter
import com.archon.chess.mistakes.TimeTroubleTag
import com.archon.chess.mistakes.UserMistakeRecord
import com.archon.chess.puzzles.OfflinePuzzleRepository
import com.archon.chess.ui.BotDialogueEngine
import com.archon.chess.ui.DialogueTrigger
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Milestone9SuiteTest {

    @Test
    fun allOfflinePuzzlesAreValidAndMultiMoveLegal() {
        val puzzles = OfflinePuzzleRepository.puzzles
        assertTrue("Expected >= 50 offline puzzles, found ${puzzles.size}", puzzles.size >= 50)

        for (p in puzzles) {
            assertTrue("${p.id} must have >= 1 solution move", p.solutionUci.isNotEmpty())
            assertTrue("${p.id} explanation blank", p.explanation.isNotBlank())
            var pos = ChessPosition.fromFen(p.fen)
            assertNotNull("Invalid FEN in ${p.id}: ${p.fen}", pos)
            for (uci in p.solutionUci) {
                val mv = pos!!.parseUci(uci)
                assertNotNull("Illegal move $uci in puzzle ${p.id}", mv)
                pos = pos.makeMoveCopy(mv!!)
            }
        }
    }

    @Test
    fun botDialogueEngineAvoidsRepetitionAcrossConsecutiveCaptures() {
        val dlg = BotDialogueEngine(ringCapacity = 6)
        for (botId in listOf("andrea", "levy", "hikaru", "magnus")) {
            dlg.reset()
            val c1 = dlg.say(botId, DialogueTrigger.CAPTURE_MINOR)
            val c2 = dlg.say(botId, DialogueTrigger.CAPTURE_MINOR)
            val c3 = dlg.say(botId, DialogueTrigger.CAPTURE_MINOR)
            assertNotEquals("$botId repeated capture 1->2", c1, c2)
            assertNotEquals("$botId repeated capture 2->3", c2, c3)
            assertNotEquals("$botId repeated capture 1->3", c1, c3)
        }
    }

    @Test
    fun coachModeEngineGradesMovesAndTriggersBlunderPause() {
        assertEquals(6, COACH_PERSONAS.size)
        val levy = COACH_PERSONAS.first { it.id == "levy" }
        val start = ChessPosition.startpos()
        val e4 = start.parseUci("e2e4")!!
        val goodFb = CoachModeEngine.evaluateHumanMove(
            coach = levy,
            before = start,
            played = e4,
            evalBeforeMover = EvalScore(30),
            evalAfterMover = EvalScore(28),
            bestMoveUci = "e2e4"
        )
        assertEquals(MoveClass.BEST, goodFb.moveClass)
        assertFalse(goodFb.shouldPauseForRetry)

        val blunderPos = ChessPosition.fromFen("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3")!!
        val badMove = blunderPos.parseUci("f3e5")!!
        val blunderFb = CoachModeEngine.evaluateHumanMove(
            coach = levy,
            before = blunderPos,
            played = badMove,
            evalBeforeMover = EvalScore(20),
            evalAfterMover = EvalScore(-380),
            bestMoveUci = "f1b5"
        )
        assertEquals(MoveClass.BLUNDER, blunderFb.moveClass)
        assertTrue(blunderFb.shouldPauseForRetry)
        assertTrue(blunderFb.message.isNotBlank())

        val advice = CoachModeEngine.buildAskCoachAdvice(levy, blunderPos, "f1b5", "d7d6")
        assertNotNull(advice.planFromSq)
        assertNotNull(advice.planToSq)
        assertTrue(advice.explanation.contains("Bb5"))
    }

    @Test
    fun mistakeFormatterConvertsLocalTimezoneAndTagsTimeTrouble() {
        // 2026-12-27T13:54:00Z -> 27 Dec • 7:24 PM IST in Asia/Kolkata
        val epochMs = 1798379640_000L
        val formatted = MistakeTimeFormatter.formatLocalDateTime(epochMs, ZoneId.of("Asia/Kolkata"))
        assertTrue("Expected IST local date/time, got: $formatted", formatted.contains("27 Dec") && formatted.contains("7:24") && formatted.contains("PM"))

        assertEquals(25, MistakeTimeFormatter.parseClockSeconds("0:00:25"))
        assertEquals(7, MistakeTimeFormatter.parseClockSeconds("0:07.4"))
        assertEquals(TimeTroubleTag.NORMAL, MistakeTimeFormatter.classifyTimeTrouble(45))
        assertEquals(TimeTroubleTag.TIME_TROUBLE, MistakeTimeFormatter.classifyTimeTrouble(22))
        assertEquals(TimeTroubleTag.PANIC, MistakeTimeFormatter.classifyTimeTrouble(7))

        val sample = listOf(
            UserMistakeRecord(1, "k1", "Lichess", "Alice", "Blitz", epochMs, 18, TimeTroubleTag.TIME_TROUBLE, "Middlegame", "C50", "Italian", "Fork", "4k3/8/8/8/8/8/8/4K3 w - - 0 1", "e1e2", "Ke2", "e1d1", "Kd1", 260),
            UserMistakeRecord(2, "k2", "Chess.com", "Bob", "Rapid", epochMs, 120, TimeTroubleTag.NORMAL, "Opening", "B10", "Caro-Kann", "Pin", "4k3/8/8/8/8/8/8/4K3 w - - 0 1", "e1e2", "Ke2", "e1d1", "Kd1", 190)
        )
        assertEquals(1, MistakeTimeFormatter.filterMistakes(sample, MistakeFilter.TIME_TROUBLE).size)
        assertEquals(1, MistakeTimeFormatter.filterMistakes(sample, MistakeFilter.CHESS_COM).size)
        assertEquals(1, MistakeTimeFormatter.filterMistakes(sample, MistakeFilter.LICHESS).size)
        val insights = MistakeTimeFormatter.summarizeInsights(sample)
        assertEquals(2, insights.totalCount)
        assertEquals(1, insights.timeTroubleCount)
        assertTrue(insights.headline.contains("under 30s"))
    }
}
