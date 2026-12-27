package com.archon.chess

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.ui.BOT_PRESETS
import com.archon.chess.ui.BotCategory
import com.archon.chess.ui.PlaySessionLogic
import com.archon.chess.ui.PlayState
import com.archon.chess.ui.SidePreference
import com.archon.chess.ui.TimeControlPreset
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningCoursesAndBotsTest {

    @Test
    fun allTwentyFourOpeningCoursesHaveLegalLinesAndCategories() {
        val courses = OpeningCourseRepository.courses
        assertEquals(24, courses.size)
        assertEquals(12, courses.count { it.side == Color.WHITE })
        assertEquals(12, courses.count { it.side == Color.BLACK })

        for (side in listOf(Color.WHITE, Color.BLACK)) {
            assertEquals(5, OpeningCourseRepository.filterCourses(side, OpeningCategory.OPENING).size)
            assertEquals(4, OpeningCourseRepository.filterCourses(side, OpeningCategory.GAMBIT).size)
            assertEquals(3, OpeningCourseRepository.filterCourses(side, OpeningCategory.TRAP).size)
            assertEquals(12, OpeningCourseRepository.filterCourses(side, null).size)
        }

        for (course in courses) {
            assertTrue("${course.id} must have >= 1 line", course.lines.isNotEmpty())
            assertTrue("${course.id} tagline blank", course.tagline.isNotBlank())
            assertTrue("${course.id} difficulty blank", course.difficulty.isNotBlank())
            for (line in course.lines) {
                var pos = ChessPosition.startpos()
                assertTrue("${line.id} must have >= 6 steps", line.steps.size >= 6)
                for (step in line.steps) {
                    assertTrue("Empty note in ${line.id}", step.note.isNotBlank())
                    val mv = pos.parseUci(step.uci)
                    assertNotNull("Illegal move ${step.uci} in ${course.id}/${line.id}", mv)
                    pos = pos.makeMoveCopy(mv!!)
                }
            }
            val (previewPos, previewLast) = OpeningCourseRepository.keyPreviewPosition(course)
            assertNotNull(previewLast)
            assertTrue(previewPos.pieceCount() <= 32)
        }
    }

    @Test
    fun botRosterHasSixOriginalsSixLegendsAndCleanDialogue() {
        assertEquals(12, BOT_PRESETS.size)
        assertEquals(6, BOT_PRESETS.count { it.category == BotCategory.ORIGINALS })
        assertEquals(6, BOT_PRESETS.count { it.category == BotCategory.LEGENDS })

        val legendIds = BOT_PRESETS.filter { it.category == BotCategory.LEGENDS }.map { it.id }.toSet()
        assertEquals(setOf("levy", "alexandra", "andrea", "hikaru", "magnus", "tal"), legendIds)

        for (bot in BOT_PRESETS) {
            val allLines = listOf(
                bot.quote, bot.openingLine, bot.captureLine,
                bot.lostPieceLine, bot.checkLine, bot.winLine, bot.loseLine, bot.drawLine
            )
            for (line in allLines) {
                assertTrue("Blank dialogue on ${bot.id}", line.isNotBlank())
                assertFalse("Stray placeholder in ${bot.id}: $line", line.contains("TODO") || line.contains(".../") || line.contains("{{"))
            }
        }
    }

    @Test
    fun botMatchSetupAssignsSideTimeControlAndFlipCleanly() {
        val levy = BOT_PRESETS.first { it.id == "levy" }
        val base = PlayState()

        val asWhite = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.WHITE, TimeControlPreset.BLITZ_3_2)
        assertEquals(Color.WHITE, asWhite.playerColor)
        assertFalse(asWhite.flipped)
        assertEquals(180_000L, asWhite.whiteTimeMs)
        assertEquals(180_000L, asWhite.blackTimeMs)
        assertEquals(levy.openingLine, asWhite.botSpeech)
        assertTrue(asWhite.gameActive)

        val asBlack = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.BLACK, TimeControlPreset.BLITZ_5_0)
        assertEquals(Color.BLACK, asBlack.playerColor)
        assertTrue(asBlack.flipped)
        assertEquals(300_000L, asBlack.whiteTimeMs)

        val asRandBlack = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.RANDOM, TimeControlPreset.UNLIMITED, randomWhite = false)
        assertEquals(Color.BLACK, asRandBlack.playerColor)
        assertEquals(0L, asRandBlack.whiteTimeMs)
        val asRandWhite = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.RANDOM, TimeControlPreset.UNLIMITED, randomWhite = true)
        assertEquals(Color.WHITE, asRandWhite.playerColor)
    }

    @Test
    fun proguardRulesKeepNativeEngineAndSearchInfoListener() {
        val candidates = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro"))
        val pg = candidates.firstOrNull { it.exists() }
        assertNotNull("proguard-rules.pro must exist", pg)
        val txt = pg!!.readText()
        assertTrue(txt.contains("com.archon.chess.engine.NativeEngine"))
        assertTrue(txt.contains("native <methods>;"))
        assertTrue(txt.contains("NativeEngine\$SearchInfoListener"))
        assertTrue(txt.contains("onSearchInfo(int, int, int, int, boolean, int, int, int, int, long, long, java.lang.String)"))
        assertTrue(txt.contains("com.archon.chess.engine.EngineLine"))
        assertTrue(txt.contains("com.archon.chess.engine.EvalScore"))
    }
}
