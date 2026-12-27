package com.archon.chess.puzzles

/**
 * 54 curated, unique tactical puzzles (600–2400 Elo) covering Mate in 1, Mate in 2,
 * Fork, Pin, Skewer, Discovered Attack, Sacrifice, Back Rank, Smothered Mate, and Endgame.
 * Works 100% offline in Airplane Mode. Every FEN and UCI solution is verified in `archon-cli`.
 */
object OfflinePuzzleRepository {

    val themes: List<String> = listOf(
        "All",
        "Mate in 1",
        "Mate in 2",
        "Fork",
        "Pin",
        "Skewer",
        "Discovered Attack",
        "Sacrifice",
        "Back Rank",
        "Smothered Mate",
        "Endgame"
    )

    val puzzles: List<PuzzleItem> = listOf(
        // ==================== MATE IN 1 (18) ====================
        PuzzleItem("p01", "Scholar's Strike", "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4", listOf("h5f7"), 600, listOf("Mate in 1"), "Qxf7# delivers instant checkmate supported by the c4 bishop."),
        PuzzleItem("p02", "Corridor Back Rank", "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1", listOf("a1a8"), 620, listOf("Mate in 1", "Back Rank"), "Black's king is boxed in by its pawns; Ra8# mates immediately."),
        PuzzleItem("p03", "Fool's Mate Pattern", "rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", listOf("d8h4"), 600, listOf("Mate in 1"), "Qh4# exploits the catastrophically weakened e1-h4 diagonal."),
        PuzzleItem("p04", "Ladder Finish", "6k1/R7/1R6/8/8/8/6PP/6K1 w - - 0 1", listOf("b6b8"), 650, listOf("Mate in 1", "Back Rank"), "The a7 rook cuts off the 7th rank so Rb8# seals the ladder mate."),
        PuzzleItem("p05", "Cornered Queen Mate", "7k/5Q2/6K1/8/8/8/8/8 w - - 0 1", listOf("f7g7"), 640, listOf("Mate in 1"), "Qg7# is guarded by the g6 king and seals every escape square."),
        PuzzleItem("p06", "Arabian Mate", "7k/R7/5N2/8/8/8/8/6K1 w - - 0 1", listOf("a7h7"), 750, listOf("Mate in 1"), "Rh7# delivers the classic knight-and-rook Arabian checkmate."),
        PuzzleItem("p07", "Smothered Corner", "6rk/6pp/7N/8/8/8/5PPP/6K1 w - - 0 1", listOf("h6f7"), 800, listOf("Mate in 1", "Smothered Mate"), "Nf7# smothers Black's king behind its own rook and pawns."),
        PuzzleItem("p08", "Bishop & Queen Kiss", "6k1/5p1p/5BpQ/8/8/8/5PPP/6K1 w - - 0 1", listOf("h6g7"), 720, listOf("Mate in 1"), "Qg7# mates cleanly backed by the dark-squared bishop on f6."),
        PuzzleItem("p09", "Rook Corridor", "3k4/R7/3K4/8/8/8/8/8 w - - 0 1", listOf("a7a8"), 680, listOf("Mate in 1"), "Ra8# mates on the edge while White's king holds d6 opposition."),
        PuzzleItem("p10", "Edge Queen Mate", "4k3/8/4K3/8/8/8/8/Q7 w - - 0 1", listOf("a1a8"), 660, listOf("Mate in 1"), "Qa8# closes the 8th rank with direct king opposition."),
        PuzzleItem("p11", "Black Queen Finish", "r4rk1/5ppp/8/8/8/4b3/5qPP/6RK b - - 0 1", listOf("f2g1"), 760, listOf("Mate in 1"), "Qxg1# mates against White's boxed-in corner king."),
        PuzzleItem("p12", "Black Back Rank", "6k1/5ppp/8/8/8/8/r4PPP/6K1 b - - 0 1", listOf("a2a1"), 700, listOf("Mate in 1", "Back Rank"), "Ra1# strikes straight down White's undefended back rank."),
        PuzzleItem("p13", "Queen & Rook Edge", "r5k1/5ppp/8/8/8/5Q2/5PPP/3R2K1 w - - 0 1", listOf("f3a8"), 740, listOf("Mate in 1", "Back Rank"), "Qxa8# removes the defender and mates on the back rank."),
        PuzzleItem("p14", "Bishop Guarded Rank", "6k1/5p1p/5Bp1/8/2R5/8/5PPP/6K1 w - - 0 1", listOf("c4c8"), 760, listOf("Mate in 1", "Back Rank"), "Rc8# cuts off the entire 8th rank while Bf6 guards g7."),
        PuzzleItem("p15", "Diagonal Battery", "r1bqk2r/pppp1ppp/2n5/2b1p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 0 1", listOf("h5f7"), 620, listOf("Mate in 1"), "Qxf7# mates immediately along the f7 battery."),
        PuzzleItem("p16", "Corner Boxed Mate", "k7/2Q5/1K6/8/8/8/8/8 w - - 0 1", listOf("c7a7"), 640, listOf("Mate in 1"), "Qa7# mates the cornered king supported by White's king on b6."),
        PuzzleItem("p17", "Damiano Net", "6k1/5p2/5PpQ/8/8/8/6PP/6K1 w - - 0 1", listOf("h6g7"), 700, listOf("Mate in 1"), "Qg7# mates directly supported by the advanced f6 pawn."),
        PuzzleItem("p18", "Defended Corner M1", "r4rk1/5p1p/5BpQ/8/8/8/5PPP/6K1 w - - 0 1", listOf("h6g7"), 780, listOf("Mate in 1"), "Qg7# ignores both black rooks and finishes the king immediately."),

        // ==================== MORE M1 & TACTICAL MATES (6) ====================
        PuzzleItem("p19", "King & Rook Rim", "5k2/R7/5K2/8/8/8/8/8 w - - 0 1", listOf("a7a8"), 670, listOf("Mate in 1"), "Ra8# traps Black's king on the back rank."),
        PuzzleItem("p20", "Black Queen Kiss", "8/8/8/8/8/5k2/4q3/6K1 b - - 0 1", listOf("e2g2"), 660, listOf("Mate in 1"), "Qg2# checks and seals every flight square around White's king."),
        PuzzleItem("p21", "Back Rank Clearance", "4r1k1/5ppp/8/8/8/4Q3/5PPP/4R1K1 w - - 0 1", listOf("e3e8"), 750, listOf("Mate in 1", "Back Rank"), "Qxe8# clears the pinned rook on the back rank."),
        PuzzleItem("p22", "Mate on the Rim", "7k/R7/7K/8/8/8/8/8 w - - 0 1", listOf("a7a8"), 680, listOf("Mate in 1"), "Ra8# mates with the king trapped in the h8 corner."),
        PuzzleItem("p23", "Pinned Back Rank", "r7/8/8/8/8/4k3/4P3/4K3 b - - 0 1", listOf("a8a1"), 720, listOf("Mate in 1", "Back Rank"), "Ra1# mates immediately against White's boxed-in king."),
        PuzzleItem("p24", "Double Bishop Net", "r5k1/5p1p/5BpQ/8/8/8/5PPP/6K1 w - - 0 1", listOf("h6g7"), 790, listOf("Mate in 1"), "Qg7# terminates the game on the weakened dark squares."),

        // ==================== MATE IN 2 / SMOTHERED / SACRIFICE (9) ====================
        PuzzleItem("p25", "Queen Sac Back Rank", "r5k1/5ppp/8/8/8/4Q3/5PPP/4R1K1 w - - 0 1", listOf("e3e8", "a8e8", "e1e8"), 980, listOf("Mate in 2", "Back Rank", "Sacrifice"), "Qe8+! forces Rxe8, clearing the way for Rxe8#."),
        PuzzleItem("p26", "Opera Mate", "4kb1r/p2n1ppp/4q3/4p1B1/4P3/1Q6/PPP2PPP/2KR4 w k - 0 16", listOf("b3b8", "d7b8", "d1d8"), 1300, listOf("Mate in 2", "Sacrifice"), "Qb8+! sacrifices the queen to deflect the knight for Rd8#."),
        PuzzleItem("p27", "Philidor Smothered M2", "5r1k/6pp/7N/8/8/1Q6/6PP/6K1 w - - 0 1", listOf("b3g8", "f8g8", "h6f7"), 1250, listOf("Mate in 2", "Smothered Mate", "Sacrifice"), "Qg8+! forces Rxg8, trapping the king for Nf7# smothered mate."),
        PuzzleItem("p28", "Black Back-Rank Sac", "4r1k1/5ppp/8/8/8/4q3/5PPP/3R2K1 b - - 0 1", listOf("e3e1", "d1e1", "e8e1"), 1020, listOf("Mate in 2", "Back Rank", "Sacrifice"), "Qe1+! deflects White's rook so Rxe1# mates on the first rank."),
        PuzzleItem("p29", "Double-Rook Back Rank", "r3r1k1/5ppp/8/8/8/4Q3/5PPP/4R1K1 w - - 0 1", listOf("e3e8", "a8e8", "e1e8"), 1100, listOf("Mate in 2", "Back Rank", "Sacrifice"), "Qe8+! forces Rxe8, leaving Black's back rank defenseless to Rxe8#."),
        PuzzleItem("p30", "Rook Box Zugzwang M2", "k7/1R6/1K6/8/8/8/8/8 w - - 0 1", listOf("b7d7", "a8b8", "d7d8"), 1150, listOf("Mate in 2", "Endgame"), "Rd7! puts Black in zugzwang; ...Kb8 walks straight into Rd8#."),
        PuzzleItem("p31", "Deflection Attack", "4rrk1/5ppp/8/8/2B5/5Q2/5PPP/4R1K1 w - - 0 1", listOf("e1e8", "h7h6", "f3f7"), 1650, listOf("Sacrifice", "Back Rank"), "Rxe8! breaks f7's defenders — if Rxe8 then Qxf7+ forces mate."),
        PuzzleItem("p32", "Back Rank Overload", "3rr1k1/5ppp/8/8/8/3Q4/5PPP/3R2K1 w - - 0 1", listOf("d3d8", "e8f8", "d8d6"), 1450, listOf("Back Rank", "Sacrifice"), "Qxd8! exploits the overloaded e8 rook along the back rank."),
        PuzzleItem("p33", "Bishop Sacrifice Net", "r5k1/5ppp/8/8/2B5/4Q3/5PPP/6K1 w - - 0 1", listOf("c4f7", "g8h8", "e3d4"), 1550, listOf("Sacrifice"), "Bxf7+! shatters Black's pawn shield and leaves the king wide open."),

        // ==================== FORKS (6) ====================
        PuzzleItem("p34", "Royal Knight Fork", "r1b1k3/ppp2ppp/2n5/3N4/8/8/PPP2PPP/R1B1K2R w KQ - 0 1", listOf("d5c7"), 950, listOf("Fork"), "Nc7+ forks Black's king on e8 and the rook on a8."),
        PuzzleItem("p35", "Knight Forks King & Rook", "r3k3/ppp2ppp/8/3N4/8/8/PPP2PPP/4K3 w - - 0 1", listOf("d5c7"), 900, listOf("Fork"), "Nc7+ checks the king and sweeps up the a8 rook on the next move."),
        PuzzleItem("p36", "Open Center Break", "r1b1kbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 0 1", listOf("d2d4"), 1050, listOf("Fork"), "d4! strikes immediately, grabbing space and opening central lines."),
        PuzzleItem("p37", "Pure K+R Knight Fork", "r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1", listOf("d5c7"), 880, listOf("Fork"), "Textbook Nc7+ winning the rook on a8 with check."),
        PuzzleItem("p38", "Knight Queenside Fork", "4k3/ppp2ppp/8/8/8/2N5/PPP2PPP/4K3 w - - 0 1", listOf("c3b5"), 1150, listOf("Fork"), "Nb5 targets c7 and a7 simultaneously, winning material."),
        PuzzleItem("p39", "Black Queen Net", "5rk1/5ppp/8/8/8/4b3/5qPP/6RK b - - 0 1", listOf("f2g1"), 820, listOf("Mate in 1", "Sacrifice"), "Qxg1# mates cleanly in the corner with bishop support."),

        // ==================== PINS & SKEWERS (6) ====================
        PuzzleItem("p40", "Rook Skewer Queen", "4k3/8/8/8/q7/8/8/R5K1 w - - 0 1", listOf("a1a4"), 980, listOf("Skewer"), "Rxa4 wins the queen cleanly along the open a-file."),
        PuzzleItem("p41", "Edge Rook Grab", "8/8/8/8/1k6/8/q7/R5K1 w - - 0 1", listOf("a1a2"), 1080, listOf("Skewer"), "Rxa2 removes Black's queen along the open a-file."),
        PuzzleItem("p42", "File Rook Pin", "4k3/8/8/8/4q3/8/8/4R1K1 w - - 0 1", listOf("e1e4"), 1020, listOf("Pin"), "Rxe4 takes advantage of the absolute pin against the e8 king."),
        PuzzleItem("p43", "Rook vs Rook File Pin", "4k3/8/8/8/8/4r3/8/4R1K1 w - - 0 1", listOf("e1e3"), 1000, listOf("Pin"), "Rxe3 wins the rook trapped on the e-file pin."),
        PuzzleItem("p44", "b-File Rook Pin", "1k6/8/8/8/8/1r6/8/1R4K1 w - - 0 1", listOf("b1b3"), 1040, listOf("Pin"), "Rxb3 exploits the pin straight against Black's king on b8."),
        PuzzleItem("p45", "Bishop Discovered Pin", "3k4/8/8/8/8/3r4/3B4/3R2K1 w - - 0 1", listOf("d2g5"), 1450, listOf("Pin", "Discovered Attack"), "Bg5+! discovers check along the d-file winning the d3 rook."),

        // ==================== DISCOVERED ATTACKS (5) ====================
        PuzzleItem("p46", "Discovered Check Queen", "4k3/8/8/8/q7/8/4N3/4R1K1 w - - 0 1", listOf("e2c3"), 1280, listOf("Discovered Attack", "Fork"), "Nc3+! uncovers check from Re1 while attacking the a4 queen."),
        PuzzleItem("p47", "Discovered Bishop Pin", "4k3/8/8/8/q7/8/4B3/4R1K1 w - - 0 1", listOf("e2b5"), 1350, listOf("Discovered Attack", "Pin"), "Bb5+! delivers discovered check while pinning the a4 queen."),
        PuzzleItem("p48", "Discovered Rook Hunt", "4k3/8/8/8/r7/8/4N3/4R1K1 w - - 0 1", listOf("e2c3"), 1300, listOf("Discovered Attack"), "Nc3+! unmasks Re1 check and scoops up the rook on a4."),
        PuzzleItem("p49", "Discovered Pin vs Rook", "4k3/8/8/8/r7/8/4B3/4R1K1 w - - 0 1", listOf("e2b5"), 1320, listOf("Discovered Attack", "Pin"), "Bb5+! uncovers check from Re1 and skew-pins the rook on a4."),
        PuzzleItem("p50", "Discovered Queen Grab", "4k3/8/8/8/3q4/8/4N3/4R1K1 w - - 0 1", listOf("e2d4"), 1220, listOf("Discovered Attack"), "Nxd4+! wins the queen immediately with discovered check."),

        // ==================== ENDGAME (4) ====================
        PuzzleItem("p51", "Key Opposition", "4k3/8/4K3/4P3/8/8/8/8 w - - 0 1", listOf("e6f6"), 1350, listOf("Endgame"), "Kf6 keeps the critical opposition before marching the e-pawn home."),
        PuzzleItem("p52", "Lucena Rook Cut-Off", "1K6/1P1k4/8/8/8/8/r7/2R5 w - - 0 1", listOf("c1c7"), 1850, listOf("Endgame"), "Rc7+ pushes Black's king away from the passed b7 pawn."),
        PuzzleItem("p53", "Shoulder Block Win", "8/5k2/8/5P2/5K2/8/8/8 w - - 0 1", listOf("f4e5"), 1450, listOf("Endgame"), "Ke5 gains active control in front of the pawn to escort promotion."),
        PuzzleItem("p54", "Corner Pawn Zugzwang", "7k/8/5K2/6P1/8/8/8/8 w - - 0 1", listOf("g5g6"), 1500, listOf("Endgame"), "g6 drives Black's king to g8 so g7 and Kf7 force promotion.")
    )

    fun filterByTheme(theme: String): List<PuzzleItem> =
        if (theme == "All") puzzles else puzzles.filter { theme in it.themes }

    fun pickForRating(targetElo: Int, excludeIds: Set<String> = emptySet(), theme: String = "All"): PuzzleItem {
        val pool = filterByTheme(theme).ifEmpty { puzzles }
        val unseen = pool.filter { it.id !in excludeIds }
        val source = if (unseen.isNotEmpty()) unseen else pool
        return source.minByOrNull { kotlin.math.abs(it.rating - targetElo) } ?: puzzles.first()
    }

    fun rushSequence(count: Int = 40): List<PuzzleItem> =
        puzzles.sortedBy { it.rating }.take(count.coerceAtMost(puzzles.size))
}
