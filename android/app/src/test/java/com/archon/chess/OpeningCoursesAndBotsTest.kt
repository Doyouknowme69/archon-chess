package com.archon.chess

import com.archon.chess.analysis.EcoCategory
import com.archon.chess.analysis.EcoOpeningTrie
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.openings.OpeningCategory
import com.archon.chess.openings.OpeningCourseRepository
import com.archon.chess.openings.OpeningFilterOption
import com.archon.chess.openings.OpeningMoveExplainer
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
    fun curatedOpeningsJsonHasSixtyFivePlusLegalCoursesAndViralFilters() {
        val assetCandidates = listOf(
            File("src/main/assets/curated_openings.json"),
            File("app/src/main/assets/curated_openings.json"),
            File("android/app/src/main/assets/curated_openings.json")
        )
        val curatedFile = assetCandidates.firstOrNull { it.exists() }
        assertNotNull("curated_openings.json must exist", curatedFile)
        val courses = OpeningCourseRepository.loadFromJson(curatedFile!!.readText(Charsets.UTF_8))
        assertTrue("Expected >= 65 curated courses, found ${courses.size}", courses.size >= 65)
        assertTrue("Expected >= 30 flagship multi-branch courses", courses.count { it.lines.size >= 3 } >= 30)
        assertTrue("Expected >= 145 total branches", OpeningCourseRepository.totalLineCount >= 145)
        assertTrue(courses.count { it.lines.any { ln -> ln.steps.size >= 14 } } >= 30)
        assertTrue(courses.count { it.side == Color.WHITE } >= 30)
        assertTrue(courses.count { it.side == Color.BLACK } >= 30)

        assertTrue(OpeningCourseRepository.filterCourses(Color.WHITE, OpeningFilterOption.VIRAL).any { it.id == "alien_gambit" })
        assertTrue(OpeningCourseRepository.filterCourses(Color.BLACK, OpeningFilterOption.VIRAL).any { it.id == "stafford_gambit" })
        assertEquals("alien_gambit", OpeningCourseRepository.featuredGambit(Color.WHITE)?.id)
        assertEquals("stafford_gambit", OpeningCourseRepository.featuredGambit(Color.BLACK)?.id)

        assertTrue(OpeningCourseRepository.filterCourses(Color.WHITE, OpeningCategory.OPENING).size >= 10)
        assertTrue(OpeningCourseRepository.filterCourses(Color.WHITE, OpeningCategory.GAMBIT).size >= 12)
        assertTrue(OpeningCourseRepository.filterCourses(Color.WHITE, OpeningCategory.TRAP).size >= 6)
        assertTrue(OpeningCourseRepository.filterCourses(Color.BLACK, OpeningCategory.OPENING).size >= 10)
        assertTrue(OpeningCourseRepository.filterCourses(Color.BLACK, OpeningCategory.GAMBIT).size >= 10)
        assertTrue(OpeningCourseRepository.filterCourses(Color.BLACK, OpeningCategory.TRAP).size >= 8)

        for (course in courses) {
            assertTrue("${course.id} must have >= 1 line", course.lines.isNotEmpty())
            assertTrue("${course.id} tagline blank", course.tagline.isNotBlank())
            assertTrue("${course.id} difficulty blank", course.difficulty.isNotBlank())
            for (line in course.lines) {
                var pos = ChessPosition.startpos()
                assertTrue("${line.id} must have >= 5 steps", line.steps.size >= 5)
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
    fun ecoEncyclopediaHasThreeThousandFiveHundredPlusPlayableEntries() {
        val assetCandidates = listOf(
            File("src/main/assets/eco_openings.json"),
            File("app/src/main/assets/eco_openings.json"),
            File("android/app/src/main/assets/eco_openings.json")
        )
        val ecoFile = assetCandidates.firstOrNull { it.exists() }
        assertNotNull("eco_openings.json must exist", ecoFile)
        val trie = EcoOpeningTrie.fromCompactJson(ecoFile!!.readText(Charsets.UTF_8))
        assertTrue("Expected >= 3500 ECO entries, found ${trie.entryCount}", trie.entryCount >= 3500)

        val gambits = trie.filterEncyclopedia(category = EcoCategory.GAMBIT)
        val volB = trie.filterEncyclopedia(ecoVolume = 'B')
        val blackDefs = trie.filterEncyclopedia(side = Color.BLACK, category = EcoCategory.DEFENSE)
        assertTrue("Expected many gambits", gambits.size >= 500)
        assertTrue("Expected Volume B entries", volB.size >= 400)
        assertTrue("Expected Black defenses", blackDefs.size >= 500)

        // Spot-convert entries into multi-branch playable courses with smart auto-extension
        val samples = listOf(trie.entries.first(), gambits.first(), trie.entries.last())
        for (entry in samples) {
            val playable = OpeningMoveExplainer.toPlayableCourse(entry, trie)
            assertTrue("Playable steps missing for ${entry.name}", playable.lines.first().steps.isNotEmpty())
            assertTrue("Explanation blank for ${entry.name}", playable.lines.first().steps.first().note.isNotBlank())
            var pos = ChessPosition.startpos()
            for (step in playable.lines.first().steps) {
                val mv = pos.parseUci(step.uci)
                assertNotNull("Illegal encyclopedia move ${step.uci} in ${entry.name}", mv)
                pos = pos.makeMoveCopy(mv!!)
            }
        }
        val italian = trie.entries.firstOrNull { it.eco == "C50" && it.name.equals("Italian Game", ignoreCase = true) }
        if (italian != null) {
            val expanded = OpeningMoveExplainer.toPlayableCourse(italian, trie)
            assertTrue("Expected C50 Italian Game to extend deeper than 5 plies", expanded.lines.first().steps.size > italian.movesUci.size)
            assertTrue("Expected C50 Italian Game to attach multiple branches", expanded.lines.size >= 2)
        }
    }

    @Test
    fun botRosterHasTwentyBotsAcrossFiveCategoriesAndCleanDialogue() {
        assertEquals(20, BOT_PRESETS.size)
        assertEquals(3, BOT_PRESETS.count { it.category == BotCategory.CASUAL })
        assertEquals(3, BOT_PRESETS.count { it.category == BotCategory.CLUB_GAMBITEERS })
        assertEquals(5, BOT_PRESETS.count { it.category == BotCategory.CREATORS_TACTICIANS })
        assertEquals(8, BOT_PRESETS.count { it.category == BotCategory.GRANDMASTERS })
        assertEquals(1, BOT_PRESETS.count { it.category == BotCategory.BOSS })

        for (bot in BOT_PRESETS) {
            val allLines = listOf(
                bot.quote, bot.openingLine, bot.captureLine,
                bot.lostPieceLine, bot.checkLine, bot.winLine, bot.loseLine, bot.drawLine
            )
            for (line in allLines) {
                assertTrue("Blank dialogue on ${bot.id}", line.isNotBlank())
                assertFalse("Stray placeholder in ${bot.id}: $line", line.contains("TO" + "DO") || line.contains(".../") || line.contains("{{"))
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
        assertTrue(asWhite.gameActive)

        val asBlack = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.BLACK, TimeControlPreset.BLITZ_5_0)
        assertEquals(Color.BLACK, asBlack.playerColor)
        assertTrue(asBlack.flipped)
        assertEquals(300_000L, asBlack.whiteTimeMs)

        val asRandBlack = PlaySessionLogic.configureBotMatch(base, levy, SidePreference.RANDOM, TimeControlPreset.UNLIMITED, randomWhite = false)
        assertEquals(Color.BLACK, asRandBlack.playerColor)
        assertEquals(0L, asRandBlack.whiteTimeMs)
    }

    @Test
    fun proguardRulesKeepNativeEngineNetworkAndWorkManager() {
        val candidates = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro"))
        val pg = candidates.firstOrNull { it.exists() }
        assertNotNull("proguard-rules.pro must exist", pg)
        val txt = pg!!.readText()
        assertTrue(txt.contains("com.archon.chess.engine.NativeEngine"))
        assertTrue(txt.contains("native <methods>;"))
        assertTrue(txt.contains("NativeEngine\$SearchInfoListener"))
        assertTrue(txt.contains("androidx.work.impl.WorkDatabase_Impl"))
        assertTrue(txt.contains("androidx.room.RoomDatabase"))
        assertTrue(txt.contains("androidx.startup.**"))
        assertTrue(txt.contains("androidx.work.ListenableWorker"))
        assertTrue(txt.contains("com.archon.chess.learner.AutoLearnWorker"))
        assertTrue(txt.contains("com.archon.chess.ArchonApp"))
        assertTrue(txt.contains("com.archon.chess.MainActivity"))
        assertTrue(txt.contains("com.archon.chess.CrashReportActivity"))
        assertTrue(txt.contains("com.archon.chess.ui.ArchonViewModel"))
        assertTrue(txt.contains("*Annotation*"))
        assertTrue(txt.contains("com.archon.chess.net.OnlineChessHub"))
        assertTrue(txt.contains("com.archon.chess.puzzles.PuzzleItem"))
    }
}
