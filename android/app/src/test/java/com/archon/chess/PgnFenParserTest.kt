package com.archon.chess.pgn

import com.archon.chess.engine.STARTPOS_FEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PgnFenParserTest {

    @Test
    fun parsesMessyChessComPgnWithClocksCommentsAndNestedVariations() {
        val raw = """
            Check out my game!
            [Event "Live Chess"]
            [Site "Chess.com"]
            [Date "2026.12.27"]
            [White "ArchonFan"]
            [Black "TacticalBot"]
            [WhiteElo "1620"]
            [BlackElo "1590"]
            [Result "1-0"]

            1. e4 {[%clk 0:09:59.9] [%eval 0.28] Strong center!} 1... e5 {[%clk 0:09:58.2]}
            (1... c5 2. Nf3 (2. d4 cxd4) 2... d6)
            2. Nf3 $1 Nc6 3. Bc4 Bc5?! {Italian game} 4. O-O Nf6 5. d3 d6 1-0
        """.trimIndent()

        val outcome = PgnFenParser.detectAndParse(raw)
        assertEquals(InputKind.SINGLE_PGN, outcome.kind)
        assertEquals("PGN Detected", outcome.badgeText)
        assertEquals(1, outcome.games.size)

        val game = outcome.games[0]
        assertEquals("ArchonFan", game.white)
        assertEquals("TacticalBot", game.black)
        assertEquals(1620, game.whiteElo)
        assertEquals("1-0", game.result)
        assertEquals(10, game.moves.size)
        assertEquals("e2e4", game.moves[0].uci)
        assertEquals("0:09:59.9", game.moves[0].clockText)
        assertEquals("0.28", game.moves[0].evalHintText)
        assertEquals("Strong center!", game.moves[0].comment)
        assertEquals("!", game.moves[2].nag) // $1 -> !
        assertEquals("?!", game.moves[5].nag)
        assertEquals("e1g1", game.moves[6].uci)
    }

    @Test
    fun parsesMultiGamePgnPaste() {
        val multi = """
            [Event "Game 1"]
            [White "Alice"]
            [Black "Bob"]
            [Result "0-1"]

            1. f3 e5 2. g4 Qh4# 0-1

            [Event "Game 2"]
            [White "Carol"]
            [Black "Dave"]
            [Result "1-0"]

            1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# 1-0
        """.trimIndent()

        val outcome = PgnFenParser.detectAndParse(multi)
        assertEquals(InputKind.MULTI_PGN, outcome.kind)
        assertEquals("2 Games Found", outcome.badgeText)
        assertEquals(2, outcome.games.size)
        assertEquals("Alice", outcome.games[0].white)
        assertEquals("Qh4#", outcome.games[0].moves.last().san)
        assertEquals("Qxf7#", outcome.games[1].moves.last().san)
    }

    @Test
    fun parsesBareMoveListAndUnicodeCastling() {
        val bare = "1. e4 e5 2. Nf3 Nc6 3. Bb5 a6 4. Ba4 Nf6 5. 0–0 Be7"
        val outcome = PgnFenParser.detectAndParse(bare)
        assertEquals(InputKind.BARE_MOVELIST, outcome.kind)
        assertEquals(10, outcome.games[0].moves.size)
        assertEquals("e1g1", outcome.games[0].moves[8].uci)
    }

    @Test
    fun detectsValidFenAndRejectsInvalidInput() {
        val fenOutcome = PgnFenParser.detectAndParse(STARTPOS_FEN)
        assertEquals(InputKind.FEN, fenOutcome.kind)
        assertEquals(STARTPOS_FEN, fenOutcome.fen)

        val prefixed = PgnFenParser.detectAndParse("FEN: r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
        assertEquals(InputKind.FEN, prefixed.kind)
        assertNotNull(prefixed.fen)

        val bad = PgnFenParser.detectAndParse("hello world not chess")
        assertEquals(InputKind.INVALID, bad.kind)
        assertNull(bad.fen)
        assertTrue(bad.games.isEmpty())
    }
}
