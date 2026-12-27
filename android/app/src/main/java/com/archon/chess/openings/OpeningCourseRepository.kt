package com.archon.chess.openings

import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color

/**
 * 24 curated interactive repertoire courses:
 * - 12 White (5 Openings, 4 Gambits, 3 Traps)
 * - 12 Black (5 Openings, 4 Gambits, 3 Traps)
 * Every single UCI move is verified legal via `archon-cli` and JUnit.
 */
object OpeningCourseRepository {

    val courses: List<OpeningCourse> = listOf(
        // ==================== WHITE — OPENINGS (5) ====================
        OpeningCourse(
            id = "italian",
            title = "Italian Game",
            eco = "C50–C54",
            side = Color.WHITE,
            category = OpeningCategory.OPENING,
            difficulty = "Beginner",
            tagline = "Active diagonal pressure on f7 and quick castling.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "italian_main",
                    title = "Giuoco Piano Main Line",
                    summary = "Classic central build-up with c3 and d4.",
                    steps = listOf(
                        OpeningStep("e2e4", "Claims central space and opens queen and bishop diagonals."),
                        OpeningStep("e7e5", "Black mirrors the center fight immediately."),
                        OpeningStep("g1f3", "Develops with tempo attacking the e5 pawn."),
                        OpeningStep("b8c6", "Natural knight defense of e5."),
                        OpeningStep("f1c4", "Targets the vulnerable f7 square next to Black's king."),
                        OpeningStep("f8c5", "Giuoco Piano: Black puts equal pressure on f2."),
                        OpeningStep("c2c3", "Prepares the thematic central strike d2-d4 with support."),
                        OpeningStep("g8f6", "Develops the kingside knight and hits e4."),
                        OpeningStep("d2d3", "Protects e4 calmly while keeping flexible attacking plans.")
                    )
                ),
                OpeningLine(
                    id = "italian_two_knights",
                    title = "Two Knights Setup",
                    summary = "Active kingside play targeting f7 right away.",
                    steps = listOf(
                        OpeningStep("e2e4", "Opens lines for rapid piece development."),
                        OpeningStep("e7e5", "Black contests the center."),
                        OpeningStep("g1f3", "Attacks e5 right away."),
                        OpeningStep("b8c6", "Defends e5 solidly."),
                        OpeningStep("f1c4", "Eyes f7 along the Italian diagonal."),
                        OpeningStep("g8f6", "Two Knights Defense attacking e4."),
                        OpeningStep("f3g5", "Double attack on f7 with knight and bishop."),
                        OpeningStep("d7d5", "Only solid reply blocking the bishop's line."),
                        OpeningStep("e4d5", "Wins a pawn and opens the center against Black's king.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "queens_gambit",
            title = "Queen's Gambit",
            eco = "D06–D37",
            side = Color.WHITE,
            category = OpeningCategory.OPENING,
            difficulty = "Club",
            tagline = "Offer a wing pawn to dominate the classical center.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "qg_declined",
                    title = "Queen's Gambit Declined",
                    summary = "Classical positional squeeze on the d5 outpost.",
                    steps = listOf(
                        OpeningStep("d2d4", "Claims d4 and opens the dark-squared bishop."),
                        OpeningStep("d7d5", "Establishes a firm foothold in the center."),
                        OpeningStep("c2c4", "Challenges d5 immediately with wing-pawn pressure."),
                        OpeningStep("e7e6", "Reinforces d5 and unlocks the dark bishop."),
                        OpeningStep("b1c3", "Increases pressure on d5 and controls e4."),
                        OpeningStep("g8f6", "Develops the knight defending d5."),
                        OpeningStep("c1g5", "Pins the knight to the queen and undermines d5.")
                    )
                ),
                OpeningLine(
                    id = "qg_accepted",
                    title = "Queen's Gambit Accepted",
                    summary = "Seize the full center if Black captures c4.",
                    steps = listOf(
                        OpeningStep("d2d4", "Takes central control."),
                        OpeningStep("d7d5", "Meets d4 symmetrically."),
                        OpeningStep("c2c4", "Offers the c4 pawn to deflect Black from d5."),
                        OpeningStep("d5c4", "Black accepts the pawn."),
                        OpeningStep("e2e4", "Takes over the full center and threatens Bxc4."),
                        OpeningStep("g8f6", "Counterattacks e4."),
                        OpeningStep("e4e5", "Drives the knight away with a big space advantage.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "london",
            title = "London System",
            eco = "D02",
            side = Color.WHITE,
            category = OpeningCategory.OPENING,
            difficulty = "Beginner",
            tagline = "Rock-solid pyramid usable against almost any reply.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "london_main",
                    title = "Classic Pyramid",
                    summary = "Develop the dark bishop before locking e3.",
                    steps = listOf(
                        OpeningStep("d2d4", "Controls e5 and c5."),
                        OpeningStep("d7d5", "Black stakes a central claim."),
                        OpeningStep("c1f4", "Signature London move outside the pawn chain."),
                        OpeningStep("g8f6", "Flexible kingside development."),
                        OpeningStep("e2e3", "Completes the sturdy d4-e3 support structure."),
                        OpeningStep("e7e6", "Prepares Bd6 or c5."),
                        OpeningStep("g1f3", "Controls the key e5 outpost."),
                        OpeningStep("c7c5", "Challenges White's center."),
                        OpeningStep("c2c3", "Completes the c3-d4-e3 London triangle.")
                    )
                ),
                OpeningLine(
                    id = "london_e5",
                    title = "Knight-to-e5 Idea",
                    summary = "Keep the h-file threat alive with Bg3.",
                    steps = listOf(
                        OpeningStep("d2d4", "Solid central start."),
                        OpeningStep("d7d5", "Symmetrical reply."),
                        OpeningStep("c1f4", "Early dark-square bishop development."),
                        OpeningStep("g8f6", "Natural knight move."),
                        OpeningStep("g1f3", "Eyes the e5 outpost."),
                        OpeningStep("e7e6", "Opens Black's f8 bishop."),
                        OpeningStep("b1d2", "Supports e4 and avoids c3 pins."),
                        OpeningStep("f8d6", "Challenges the London bishop."),
                        OpeningStep("f4g3", "If Bxg3 hxg3 opens the h-file for attack.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "ruy_lopez",
            title = "Ruy Lopez",
            eco = "C60–C99",
            side = Color.WHITE,
            category = OpeningCategory.OPENING,
            difficulty = "Master",
            tagline = "Lasting strategic pressure against the e5 pawn.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "ruy_morphy",
                    title = "Morphy Defense",
                    summary = "Timeless championship main line.",
                    steps = listOf(
                        OpeningStep("e2e4", "Opens center and bishop diagonal."),
                        OpeningStep("e7e5", "Direct fight for e4 and d4."),
                        OpeningStep("g1f3", "Hits e5 immediately."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1b5", "Pressures the knight defending e5."),
                        OpeningStep("a7a6", "Morphy Defense asks the bishop its intent."),
                        OpeningStep("b5a4", "Keeps tension alive while preparing to castle."),
                        OpeningStep("g8f6", "Counterattacks e4."),
                        OpeningStep("e1g1", "King safety first — Re1 supports e4 next.")
                    )
                ),
                OpeningLine(
                    id = "ruy_berlin",
                    title = "Berlin Defense",
                    summary = "Central break against Black's toughest wall.",
                    steps = listOf(
                        OpeningStep("e2e4", "Takes space."),
                        OpeningStep("e7e5", "Symmetry."),
                        OpeningStep("g1f3", "Develops with tempo."),
                        OpeningStep("b8c6", "Covers e5."),
                        OpeningStep("f1b5", "Spanish pressure."),
                        OpeningStep("g8f6", "Berlin Defense hitting e4."),
                        OpeningStep("e1g1", "Castling leaves e4 tactically safe."),
                        OpeningStep("f6e4", "Accepts the Berlin pawn."),
                        OpeningStep("d2d4", "Strikes the center immediately.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "vienna",
            title = "Vienna Game",
            eco = "C25–C29",
            side = Color.WHITE,
            category = OpeningCategory.OPENING,
            difficulty = "Club",
            tagline = "Flexible e4 weapon preparing rapid f4 attacks.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "vienna_gambit",
                    title = "Vienna Gambit",
                    summary = "Blast open the f-file right after Nf6.",
                    steps = listOf(
                        OpeningStep("e2e4", "Takes central space right away."),
                        OpeningStep("e7e5", "Classical mirror reply."),
                        OpeningStep("b1c3", "Protects e4 and reserves f2-f4."),
                        OpeningStep("g8f6", "Popular reply attacking e4."),
                        OpeningStep("f2f4", "Strikes e5 and opens the f-file."),
                        OpeningStep("d7d5", "Best principled counter in the center."),
                        OpeningStep("f4e5", "Chases the f6 knight with tempo."),
                        OpeningStep("f6e4", "Active jump into e4."),
                        OpeningStep("g1f3", "Develops cleanly with central tension.")
                    )
                ),
                OpeningLine(
                    id = "vienna_copycat",
                    title = "Quiet Vienna Setup",
                    summary = "Solid Italian-style build against Nc6.",
                    steps = listOf(
                        OpeningStep("e2e4", "Claims the center."),
                        OpeningStep("e7e5", "Mirrors e4."),
                        OpeningStep("b1c3", "Flexible knight development."),
                        OpeningStep("b8c6", "Black plays symmetrically."),
                        OpeningStep("f1c4", "Eyes f7 just like the Italian."),
                        OpeningStep("g8f6", "Develops and threatens Nxe4."),
                        OpeningStep("d2d3", "Locks down e4 while keeping f4 ready.")
                    )
                )
            )
        ),

        // ==================== WHITE — GAMBITS (4) ====================
        OpeningCourse(
            id = "kings_gambit",
            title = "King's Gambit",
            eco = "C30–C39",
            side = Color.WHITE,
            category = OpeningCategory.GAMBIT,
            difficulty = "Sharp",
            tagline = "Romantic f4 pawn sacrifice tearing open the king's side.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "kg_accepted",
                    title = "King's Knight Gambit",
                    summary = "Seize the f-file and central space after exf4.",
                    steps = listOf(
                        OpeningStep("e2e4", "Claims central space immediately."),
                        OpeningStep("e7e5", "Symmetrical reply."),
                        OpeningStep("f2f4", "Classic gambit deflecting Black's e5 pawn."),
                        OpeningStep("e5f4", "Black accepts the gambit pawn."),
                        OpeningStep("g1f3", "Stops Qh4+ and prepares d2-d4."),
                        OpeningStep("g7g5", "Black tries to cling to the extra pawn."),
                        OpeningStep("h2h4", "Undermines the kingside pawn chain."),
                        OpeningStep("g5g4", "Pushes aggressively to chase the knight."),
                        OpeningStep("f3e5", "Jumps centrally attacking g4 and pressuring f7.")
                    )
                ),
                OpeningLine(
                    id = "kg_falkbeer",
                    title = "Vs Falkbeer Counter",
                    summary = "Keep active development when Black strikes d5.",
                    steps = listOf(
                        OpeningStep("e2e4", "Takes space."),
                        OpeningStep("e7e5", "Central mirror."),
                        OpeningStep("f2f4", "King's Gambit offer."),
                        OpeningStep("d7d5", "Falkbeer strikes back in the center."),
                        OpeningStep("e4d5", "Accepts the central pawn."),
                        OpeningStep("e5e4", "Wedges e4 to hinder Nf3."),
                        OpeningStep("d2d3", "Immediately challenges the cramping e4 pawn."),
                        OpeningStep("g8f6", "Black develops actively.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "evans_gambit",
            title = "Evans Gambit",
            eco = "C51–C52",
            side = Color.WHITE,
            category = OpeningCategory.GAMBIT,
            difficulty = "Sharp",
            tagline = "Sacrifice b4 for crushing speed and a giant center.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "evans_main",
                    title = "Main Line c3 & d4",
                    summary = "Chase the bishop twice and flood the center.",
                    steps = listOf(
                        OpeningStep("e2e4", "Opens central lines."),
                        OpeningStep("e7e5", "Symmetric response."),
                        OpeningStep("g1f3", "Hits e5."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1c4", "Italian bishop eyeing f7."),
                        OpeningStep("f8c5", "Active bishop placement."),
                        OpeningStep("b2b4", "Evans Gambit! Lures the bishop off its diagonal."),
                        OpeningStep("c5b4", "Black takes the offered pawn."),
                        OpeningStep("c2c3", "Gains another tempo attacking the bishop."),
                        OpeningStep("b4a5", "Retreats while pinning nothing."),
                        OpeningStep("d2d4", "Blasts open the center while ahead in development.")
                    )
                ),
                OpeningLine(
                    id = "evans_castled",
                    title = "Fast Castling Attack",
                    summary = "Aim straight down the open a3-f8 and f-files.",
                    steps = listOf(
                        OpeningStep("e2e4", "Central push."),
                        OpeningStep("e7e5", "Mirror."),
                        OpeningStep("g1f3", "Develops with tempo."),
                        OpeningStep("b8c6", "Covers e5."),
                        OpeningStep("f1c4", "Italian setup."),
                        OpeningStep("f8c5", "Classical bishop."),
                        OpeningStep("b2b4", "Offers b4 for explosive tempo."),
                        OpeningStep("c5b4", "Accepts b4."),
                        OpeningStep("c2c3", "Kicks the bishop back."),
                        OpeningStep("b4c5", "Natural retreat."),
                        OpeningStep("d2d4", "Strikes the center immediately."),
                        OpeningStep("e5d4", "Opens the e-file."),
                        OpeningStep("e1g1", "Tucks the king safely before launching Qb3 or cxd4.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "danish_gambit",
            title = "Danish Gambit",
            eco = "C21",
            side = Color.WHITE,
            category = OpeningCategory.GAMBIT,
            difficulty = "Sharp",
            tagline = "Offer two pawns to unleash laser-beam bishops.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "danish_bishops",
                    title = "Twin Bishop Sacrifice",
                    summary = "Point both bishops straight at Black's kingside.",
                    steps = listOf(
                        OpeningStep("e2e4", "Central thrust."),
                        OpeningStep("e7e5", "Black mirrors."),
                        OpeningStep("d2d4", "Center Game opening the center early."),
                        OpeningStep("e5d4", "Black captures."),
                        OpeningStep("c2c3", "Offers a pawn for rapid development."),
                        OpeningStep("d4c3", "Black accepts the first gambit pawn."),
                        OpeningStep("f1c4", "Develops directly toward f7."),
                        OpeningStep("c3b2", "Black gets greedy grabbing b2."),
                        OpeningStep("c1b2", "Both bishops slice across Black's kingside!")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "smith_morra",
            title = "Smith-Morra Gambit",
            eco = "B21",
            side = Color.WHITE,
            category = OpeningCategory.GAMBIT,
            difficulty = "Club",
            tagline = "Sidestep Sicilian theory with relentless development.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "morra_main",
                    title = "Classic Accepted Setup",
                    summary = "Trade one pawn for open c/d-files and fast pieces.",
                    steps = listOf(
                        OpeningStep("e2e4", "King pawn opening."),
                        OpeningStep("c7c5", "Sicilian Defense."),
                        OpeningStep("d2d4", "Immediate central break."),
                        OpeningStep("c5d4", "Opens the board."),
                        OpeningStep("c2c3", "Smith-Morra Gambit offer."),
                        OpeningStep("d4c3", "Black accepts the pawn."),
                        OpeningStep("b1c3", "Free piece development with an open c-file."),
                        OpeningStep("b8c6", "Natural knight move."),
                        OpeningStep("g1f3", "Controls d4 and e5."),
                        OpeningStep("d7d6", "Prepares Nf6 or Bg4."),
                        OpeningStep("f1c4", "Aims right at f7 with overwhelming activity.")
                    )
                )
            )
        ),

        // ==================== WHITE — TRAPS (3) ====================
        OpeningCourse(
            id = "fried_liver",
            title = "Fried Liver Attack",
            eco = "C57",
            side = Color.WHITE,
            category = OpeningCategory.TRAP,
            difficulty = "Club",
            tagline = "Lure Black's king into the middle with Nxf7!.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "fried_liver_main",
                    title = "Nxf7! King Hunt",
                    summary = "Drag the king to e6 after the careless Nxd5?.",
                    steps = listOf(
                        OpeningStep("e2e4", "Takes central space."),
                        OpeningStep("e7e5", "Symmetric defense."),
                        OpeningStep("g1f3", "Attacks e5."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1c4", "Italian bishop targets f7."),
                        OpeningStep("g8f6", "Two Knights Defense."),
                        OpeningStep("f3g5", "Double attack on the weak f7 pawn."),
                        OpeningStep("d7d5", "Blocks the bishop diagonal."),
                        OpeningStep("e4d5", "Captures d5 and hits the c6 knight."),
                        OpeningStep("f6d5", "Fatal mistake — walks straight into the sacrifice!"),
                        OpeningStep("g5f7", "Fried Liver! Forks the queen on d8 and rook on h8."),
                        OpeningStep("e8f7", "Forced capture to avoid losing major material."),
                        OpeningStep("d1f3", "Checks the king and pins the d5 knight."),
                        OpeningStep("f7e6", "Only square keeping the knight defended."),
                        OpeningStep("b1c3", "Adds a third attacker onto the helpless pinned knight.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "legals_mate",
            title = "Legal's Mate Trap",
            eco = "C41",
            side = Color.WHITE,
            category = OpeningCategory.TRAP,
            difficulty = "Beginner",
            tagline = "Sacrifice your queen for a stunning minor-piece mate.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "legals_classic",
                    title = "Queen Sacrifice Mate",
                    summary = "Nxe5! unleashes Bxf7+ and Nd5#.",
                    steps = listOf(
                        OpeningStep("e2e4", "Claims the center."),
                        OpeningStep("e7e5", "Mirrors e4."),
                        OpeningStep("g1f3", "Attacks e5."),
                        OpeningStep("d7d6", "Philidor Defense defending e5."),
                        OpeningStep("f1c4", "Develops toward f7."),
                        OpeningStep("c8g4", "Pins the knight to the queen on d1."),
                        OpeningStep("b1c3", "Develops calmly and sets the famous trap."),
                        OpeningStep("g7g6", "Careless quiet move allowing the tactic."),
                        OpeningStep("f3e5", "Ignores the pin and offers the queen!"),
                        OpeningStep("g4d1", "Black falls for it and captures the queen."),
                        OpeningStep("c4f7", "Check! Forces the king up to e7."),
                        OpeningStep("e8e7", "Only legal escape square."),
                        OpeningStep("c3d5", "Checkmate! Knights and bishop weave a classic mating net.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "caro_smothered",
            title = "Caro-Kann Smothered",
            eco = "B15",
            side = Color.WHITE,
            category = OpeningCategory.TRAP,
            difficulty = "Beginner",
            tagline = "Punish natural Ngf6 with the instant Nd6# mate.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "caro_nd6_mate",
                    title = "Move-6 Nd6# Mate",
                    summary = "Pin the e7 pawn with Qe2 and smother the king.",
                    steps = listOf(
                        OpeningStep("e2e4", "Claims central space."),
                        OpeningStep("c7c6", "Caro-Kann Defense."),
                        OpeningStep("d2d4", "Full central control."),
                        OpeningStep("d7d5", "Attacks e4."),
                        OpeningStep("b1c3", "Defends e4 with development."),
                        OpeningStep("d5e4", "Takes e4."),
                        OpeningStep("c3e4", "Centralizes the knight."),
                        OpeningStep("b8d7", "Prepares Ngf6 without getting doubled pawns."),
                        OpeningStep("d1e2", "Quietly lines the queen straight up the e-file at Ke8!"),
                        OpeningStep("g8f6", "Auto-pilot blunder stepping into smothered mate."),
                        OpeningStep("e4d6", "Checkmate! The e7 pawn is pinned to the king by Qe2.")
                    )
                )
            )
        ),

        // ==================== BLACK — OPENINGS (5) ====================
        OpeningCourse(
            id = "sicilian",
            title = "Sicilian Defense",
            eco = "B20–B99",
            side = Color.BLACK,
            category = OpeningCategory.OPENING,
            difficulty = "Club",
            tagline = "Black's sharpest counterattacking reply to 1. e4.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "sicilian_dragon",
                    title = "Open Sicilian Dragon",
                    summary = "Fianchetto the dark bishop for a sharp diagonal.",
                    steps = listOf(
                        OpeningStep("e2e4", "White stakes the center."),
                        OpeningStep("c7c5", "Asymmetric fight for d4 using a wing pawn."),
                        OpeningStep("g1f3", "Prepares d2-d4."),
                        OpeningStep("d7d6", "Controls e5 and keeps flexibility."),
                        OpeningStep("d2d4", "White opens the center."),
                        OpeningStep("c5d4", "Creates a semi-open c-file for Black."),
                        OpeningStep("f3d4", "Centralizes the knight."),
                        OpeningStep("g8f6", "Attacks e4 immediately."),
                        OpeningStep("b1c3", "Defends e4."),
                        OpeningStep("g7g6", "Prepares the fierce Dragon bishop on g7.")
                    )
                ),
                OpeningLine(
                    id = "sicilian_najdorf",
                    title = "Najdorf a6 Setup",
                    summary = "Stop Bb5/Nb5 and prepare b5 expansion.",
                    steps = listOf(
                        OpeningStep("e2e4", "White opens e4."),
                        OpeningStep("c7c5", "Fights for d4 asymmetrically."),
                        OpeningStep("g1f3", "Develops toward d4."),
                        OpeningStep("d7d6", "Prevents e5 jumps."),
                        OpeningStep("d2d4", "Opens the board."),
                        OpeningStep("c5d4", "Clears the center pawn."),
                        OpeningStep("f3d4", "Recaptures actively."),
                        OpeningStep("g8f6", "Hits e4 right away."),
                        OpeningStep("b1c3", "Natural defense."),
                        OpeningStep("a7a6", "Najdorf: guards b5 and readies queenside expansion.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "caro_kann",
            title = "Caro-Kann Defense",
            eco = "B10–B19",
            side = Color.BLACK,
            category = OpeningCategory.OPENING,
            difficulty = "Beginner",
            tagline = "Solid structure with an active light-squared bishop.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "caro_classical",
                    title = "Classical Main Line",
                    summary = "Challenge e4 without locking in the c8 bishop.",
                    steps = listOf(
                        OpeningStep("e2e4", "White claims the center."),
                        OpeningStep("c7c6", "Prepares d5 while keeping c8-h3 free."),
                        OpeningStep("d2d4", "White grabs the center."),
                        OpeningStep("d7d5", "Strikes e4 directly."),
                        OpeningStep("b1c3", "Defends e4."),
                        OpeningStep("d5e4", "Clarifies tension."),
                        OpeningStep("c3e4", "Centralizes the knight."),
                        OpeningStep("c8f5", "Brings the bishop outside with tempo.")
                    )
                ),
                OpeningLine(
                    id = "caro_advance",
                    title = "Advance Variation",
                    summary = "Develop Bf5 before closing cleanly with e6.",
                    steps = listOf(
                        OpeningStep("e2e4", "King pawn start."),
                        OpeningStep("c7c6", "Caro-Kann setup."),
                        OpeningStep("d2d4", "Builds center."),
                        OpeningStep("d7d5", "Challenges White."),
                        OpeningStep("e4e5", "White gains space."),
                        OpeningStep("c8f5", "Active bishop before playing e6."),
                        OpeningStep("g1f3", "Solid development."),
                        OpeningStep("e7e6", "Locks the structure and eyes c5 next.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "french",
            title = "French Defense",
            eco = "C00–C19",
            side = Color.BLACK,
            category = OpeningCategory.OPENING,
            difficulty = "Club",
            tagline = "Resilient chain built to strike White's d4 base with c5.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "french_advance",
                    title = "Advance c5 Break",
                    summary = "Hammer the base of White's pawn chain.",
                    steps = listOf(
                        OpeningStep("e2e4", "White starts actively."),
                        OpeningStep("e7e6", "Supports d5 with a pawn."),
                        OpeningStep("d2d4", "Takes space."),
                        OpeningStep("d7d5", "Immediate counter-claim."),
                        OpeningStep("e4e5", "Locks the center."),
                        OpeningStep("c7c5", "Attacks d4 immediately."),
                        OpeningStep("c2c3", "Defends d4."),
                        OpeningStep("b8c6", "Piles even more pressure on d4.")
                    )
                ),
                OpeningLine(
                    id = "french_exchange",
                    title = "Exchange Symmetry",
                    summary = "Equalize effortlessly with active piece play.",
                    steps = listOf(
                        OpeningStep("e2e4", "King pawn."),
                        OpeningStep("e7e6", "French Defense."),
                        OpeningStep("d2d4", "Center grab."),
                        OpeningStep("d7d5", "Contests e4."),
                        OpeningStep("e4d5", "Releases tension early."),
                        OpeningStep("e6d5", "Frees the light bishop."),
                        OpeningStep("g1f3", "Develops kingside."),
                        OpeningStep("g8f6", "Easy equal development.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "kings_indian",
            title = "King's Indian Defense",
            eco = "E60–E99",
            side = Color.BLACK,
            category = OpeningCategory.OPENING,
            difficulty = "Master",
            tagline = "Invite White forward, then launch a fierce kingside storm.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "kid_classical",
                    title = "Classical Setup",
                    summary = "Fianchetto g7, castle fast, then strike e5.",
                    steps = listOf(
                        OpeningStep("d2d4", "White leads with d4."),
                        OpeningStep("g8f6", "Develops flexibly."),
                        OpeningStep("c2c4", "Takes extra space."),
                        OpeningStep("g7g6", "Prepares the g7 bishop."),
                        OpeningStep("b1c3", "Threatens e4."),
                        OpeningStep("f8g7", "Completes the fianchetto."),
                        OpeningStep("e2e4", "White builds a huge center."),
                        OpeningStep("d7d6", "Prepares e5."),
                        OpeningStep("g1f3", "Normal development."),
                        OpeningStep("e8g8", "King safe before the counterattack begins.")
                    )
                ),
                OpeningLine(
                    id = "kid_e5_strike",
                    title = "e5 Counter-Strike",
                    summary = "Challenge the center right after castling.",
                    steps = listOf(
                        OpeningStep("d2d4", "Queen pawn."),
                        OpeningStep("g8f6", "Hypermodern start."),
                        OpeningStep("c2c4", "Space grab."),
                        OpeningStep("g7g6", "Fianchetto preparation."),
                        OpeningStep("b1c3", "Central control."),
                        OpeningStep("f8g7", "Eyes d4 along the long diagonal."),
                        OpeningStep("e2e4", "Big center."),
                        OpeningStep("d7d6", "Patient waiting move."),
                        OpeningStep("f1e2", "Classical move order."),
                        OpeningStep("e8g8", "Castles early."),
                        OpeningStep("g1f3", "Natural move."),
                        OpeningStep("e7e5", "Strikes the center right on cue.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "scandinavian",
            title = "Scandinavian Defense",
            eco = "B01",
            side = Color.BLACK,
            category = OpeningCategory.OPENING,
            difficulty = "Beginner",
            tagline = "Instant move-one clash forcing White off autopilot.",
            accentHex = 0xFFE6B85C,
            lines = listOf(
                OpeningLine(
                    id = "scandi_qa5",
                    title = "Qa5 Main Line",
                    summary = "Tuck the queen safely into a sturdy setup.",
                    steps = listOf(
                        OpeningStep("e2e4", "White starts with e4."),
                        OpeningStep("d7d5", "Immediate central confrontation."),
                        OpeningStep("e4d5", "White accepts."),
                        OpeningStep("d8d5", "Recaptures on move two."),
                        OpeningStep("b1c3", "Attacks the queen with tempo."),
                        OpeningStep("d5a5", "Classic safe diagonal retreat."),
                        OpeningStep("d2d4", "Claims center."),
                        OpeningStep("g8f6", "Rapid development preparing Bf5 or c6.")
                    )
                ),
                OpeningLine(
                    id = "scandi_modern",
                    title = "Modern 2...Nf6",
                    summary = "Skip queen moves and develop ahead of tempo.",
                    steps = listOf(
                        OpeningStep("e2e4", "White opens e4."),
                        OpeningStep("d7d5", "Scandinavian strike."),
                        OpeningStep("e4d5", "Captures d5."),
                        OpeningStep("g8f6", "Avoids early queen chases."),
                        OpeningStep("d2d4", "Sensible development."),
                        OpeningStep("f6d5", "Regains the pawn cleanly."),
                        OpeningStep("g1f3", "Develops knight."),
                        OpeningStep("g7g6", "Flexible fianchetto plan.")
                    )
                )
            )
        ),

        // ==================== BLACK — GAMBITS (4) ====================
        OpeningCourse(
            id = "budapest_gambit",
            title = "Budapest Gambit",
            eco = "A51–A52",
            side = Color.BLACK,
            category = OpeningCategory.GAMBIT,
            difficulty = "Club",
            tagline = "Shock 1.d4 players with e5! and active knight play.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "budapest_kieninger",
                    title = "Kieninger Smothered Trap",
                    summary = "Punish natural Nbd2 with the stunning ...Nd3# mate.",
                    steps = listOf(
                        OpeningStep("d2d4", "White opens with the queen pawn."),
                        OpeningStep("g8f6", "Indian Defense move order."),
                        OpeningStep("c2c4", "Standard space claim."),
                        OpeningStep("e7e5", "Budapest Gambit striking d4."),
                        OpeningStep("d4e5", "White accepts."),
                        OpeningStep("f6g4", "Eyes e5 right away."),
                        OpeningStep("g1f3", "Develops and guards e5."),
                        OpeningStep("b8c6", "Adds a second attacker to e5."),
                        OpeningStep("c1f4", "Develops and reinforces e5."),
                        OpeningStep("f8b4", "Check — lures a piece to d2."),
                        OpeningStep("b1d2", "Blocks the check."),
                        OpeningStep("d8e7", "Increases pressure on e5."),
                        OpeningStep("a2a3", "Asks the bishop to leave — walking into the trap."),
                        OpeningStep("g4e5", "Recovers the pawn leaving a hidden pin."),
                        OpeningStep("a3b4", "Grabs the bishop forgetting the e-file pin!"),
                        OpeningStep("e5d3", "Checkmate! The e2 pawn is pinned by Qe7.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "benko_gambit",
            title = "Benko Gambit",
            eco = "A57–A59",
            side = Color.BLACK,
            category = OpeningCategory.GAMBIT,
            difficulty = "Master",
            tagline = "Sacrifice b5 for permanent queenside a/b-file pressure.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "benko_accepted",
                    title = "Benko Accepted Main Line",
                    summary = "Own the light squares and semi-open a/b-files all game.",
                    steps = listOf(
                        OpeningStep("d2d4", "Queen pawn start."),
                        OpeningStep("g8f6", "Flexible Indian start."),
                        OpeningStep("c2c4", "Space claim."),
                        OpeningStep("c7c5", "Benoni challenge to d4."),
                        OpeningStep("d4d5", "Gains space."),
                        OpeningStep("b7b5", "Benko Gambit — trades a wing pawn for lasting pressure."),
                        OpeningStep("c4b5", "White takes b5."),
                        OpeningStep("a7a6", "Undermines White's queenside immediately."),
                        OpeningStep("b5a6", "Accepts the second pawn."),
                        OpeningStep("g7g6", "Prepares the sweeping g7 bishop."),
                        OpeningStep("b1c3", "Develops naturally."),
                        OpeningStep("c8a6", "Stops castling cleanly along the a6-f1 diagonal.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "albin_countergambit",
            title = "Albin Countergambit",
            eco = "D08–D09",
            side = Color.BLACK,
            category = OpeningCategory.GAMBIT,
            difficulty = "Sharp",
            tagline = "Counter the Queen's Gambit with d4 wedge tactics.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "albin_lasker",
                    title = "Lasker Knight-Promo Trap",
                    summary = "Famous underpromotion ...fxg1=N+ winning the queen.",
                    steps = listOf(
                        OpeningStep("d2d4", "Queen pawn."),
                        OpeningStep("d7d5", "Central mirror."),
                        OpeningStep("c2c4", "Queen's Gambit."),
                        OpeningStep("e7e5", "Albin Countergambit striking back immediately."),
                        OpeningStep("d4e5", "White takes."),
                        OpeningStep("d5d4", "Drives a cramping wedge into White's position."),
                        OpeningStep("e2e3", "Tries to challenge d4."),
                        OpeningStep("f8b4", "Check — active developing shot."),
                        OpeningStep("c1d2", "Blocks the check."),
                        OpeningStep("d4e3", "Threatens exf2+ disrupting White's king."),
                        OpeningStep("d2b4", "White greedily grabs the bishop."),
                        OpeningStep("e3f2", "Check! Forces the king to move."),
                        OpeningStep("e1e2", "If Kxf2 Qxd1 wins the queen."),
                        OpeningStep("f2g1n", "Underpromotion to a knight with check — devastating!")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "englund_gambit",
            title = "Englund Gambit",
            eco = "A40",
            side = Color.BLACK,
            category = OpeningCategory.GAMBIT,
            difficulty = "Club",
            tagline = "Tricky 1...e5! counterattack punishing autopilot d4.",
            accentHex = 0xFFE5935F,
            lines = listOf(
                OpeningLine(
                    id = "englund_trap",
                    title = "Classic Back-Rank Trap",
                    summary = "Pick up b2 and threaten mate along the back rank.",
                    steps = listOf(
                        OpeningStep("d2d4", "White opens d4."),
                        OpeningStep("e7e5", "Englund Gambit surprise!"),
                        OpeningStep("d4e5", "White takes e5."),
                        OpeningStep("b8c6", "Attacks e5 with tempo."),
                        OpeningStep("g1f3", "Protects e5."),
                        OpeningStep("d8e7", "Second attacker on e5."),
                        OpeningStep("c1f4", "Defends e5 a third time."),
                        OpeningStep("e7b4", "Triple fork hitting Ke1, Bf4, and b2!"),
                        OpeningStep("f4d2", "Saves the bishop while attacking the queen."),
                        OpeningStep("b4b2", "Grabs b2 and threatens the a1 rook."),
                        OpeningStep("d2c3", "Looks clever trapping the queen — wait!"),
                        OpeningStep("f8b4", "Pins the c3 bishop right back to the king."),
                        OpeningStep("d1d2", "Adds a defender to c3."),
                        OpeningStep("b4c3", "Captures the defender."),
                        OpeningStep("d2c3", "Natural recapture leaving c1 unprotected."),
                        OpeningStep("b2c1", "Checkmate on the back rank!")
                    )
                )
            )
        ),

        // ==================== BLACK — TRAPS (3) ====================
        OpeningCourse(
            id = "fishing_pole",
            title = "Fishing Pole Trap",
            eco = "C65",
            side = Color.BLACK,
            category = OpeningCategory.TRAP,
            difficulty = "Club",
            tagline = "Dangle your knight on g4 to crack open the h-file.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "fishing_pole_main",
                    title = "H-File Checkmate Bait",
                    summary = "After hxg4 hxg4, the queen arrives on h4 with mate.",
                    steps = listOf(
                        OpeningStep("e2e4", "King pawn."),
                        OpeningStep("e7e5", "Symmetric defense."),
                        OpeningStep("g1f3", "Attacks e5."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1b5", "Ruy Lopez."),
                        OpeningStep("g8f6", "Berlin Defense."),
                        OpeningStep("e1g1", "Castling sets the stage for the bait."),
                        OpeningStep("f6g4", "Dangles the fishing pole knight near White's king."),
                        OpeningStep("h2h3", "Kicks the knight."),
                        OpeningStep("h7h5", "Leaves the knight hanging — take if you dare!"),
                        OpeningStep("h3g4", "White bites the bait."),
                        OpeningStep("h5g4", "Opens the deadly h-file and attacks the knight."),
                        OpeningStep("f3e1", "Retreats passively."),
                        OpeningStep("d8h4", "Unstoppable mate threat on h1 and h2.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "blackburne_shilling",
            title = "Blackburne Shilling",
            eco = "C50",
            side = Color.BLACK,
            category = OpeningCategory.TRAP,
            difficulty = "Beginner",
            tagline = "Cheeky ...Nd4 bait ending in a fast smothered mate.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "blackburne_main",
                    title = "Nf3# Smothered Mate",
                    summary = "When White grabs e5, ...Qg5! unleashes havoc.",
                    steps = listOf(
                        OpeningStep("e2e4", "Takes space."),
                        OpeningStep("e7e5", "Mirrors e4."),
                        OpeningStep("g1f3", "Attacks e5."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1c4", "Italian bishop."),
                        OpeningStep("c6d4", "Leaves e5 intentionally hanging as bait."),
                        OpeningStep("f3e5", "White grabs the bait."),
                        OpeningStep("d8g5", "Double attack hitting Ne5 and g2."),
                        OpeningStep("e5f7", "Forks queen and rook — but loses on the spot!"),
                        OpeningStep("g5g2", "Hits the rook on h1 and threatens mate."),
                        OpeningStep("h1f1", "Forced move to save the rook."),
                        OpeningStep("g2e4", "Checks the king."),
                        OpeningStep("c4e2", "Blocks the check (Qe2 loses to Nxc2+ or Nxe2)."),
                        OpeningStep("d4f3", "Checkmate! The bishop is pinned by Qe4.")
                    )
                )
            )
        ),
        OpeningCourse(
            id = "noahs_ark",
            title = "Noah's Ark Trap",
            eco = "C71",
            side = Color.BLACK,
            category = OpeningCategory.TRAP,
            difficulty = "Club",
            tagline = "Cage White's Ruy Lopez bishop with ...c5 and ...c4.",
            accentHex = 0xFF38C985,
            lines = listOf(
                OpeningLine(
                    id = "noahs_ark_main",
                    title = "Trap the Light Bishop",
                    summary = "Use pawn pushes to slam the door on b3.",
                    steps = listOf(
                        OpeningStep("e2e4", "Central opening."),
                        OpeningStep("e7e5", "Mirror."),
                        OpeningStep("g1f3", "Hits e5."),
                        OpeningStep("b8c6", "Defends e5."),
                        OpeningStep("f1b5", "Ruy Lopez."),
                        OpeningStep("a7a6", "Morphy Defense."),
                        OpeningStep("b5a4", "Retreats keeping pressure."),
                        OpeningStep("d7d6", "Steinitz Defense setting up the trap."),
                        OpeningStep("d2d4", "White opens the center."),
                        OpeningStep("b7b5", "Pushes the bishop back."),
                        OpeningStep("a4b3", "Natural retreat."),
                        OpeningStep("c6d4", "Trades the defender of the light squares."),
                        OpeningStep("f3d4", "Recaptures."),
                        OpeningStep("e5d4", "Opens the center with tempo."),
                        OpeningStep("d1d4", "White grabs the pawn, missing the trap!"),
                        OpeningStep("c7c5", "Attacks the queen and starts the cage."),
                        OpeningStep("d4d5", "Threatens Qf7# and Qa8."),
                        OpeningStep("c8e6", "Covers f7 while counterattacking the queen."),
                        OpeningStep("d5c6", "Checks the king."),
                        OpeningStep("e6d7", "Blocks while attacking the queen again."),
                        OpeningStep("c6d5", "Defends f7 mate threat once more."),
                        OpeningStep("c5c4", "The ark closes — the b3 bishop is completely trapped!")
                    )
                )
            )
        )
    )

    val totalLineCount: Int
        get() = courses.sumOf { it.lines.size }

    fun masteredCourseCount(masteredLineIds: Set<String>): Int =
        courses.count { course -> course.lines.all { it.id in masteredLineIds } }

    fun filterCourses(side: Color, category: OpeningCategory?): List<OpeningCourse> =
        courses.filter { it.side == side && (category == null || it.category == category) }

    fun keyPreviewPosition(course: OpeningCourse): Pair<ChessPosition, String?> {
        val line = course.lines.firstOrNull() ?: return ChessPosition.startpos() to null
        var pos = ChessPosition.startpos()
        var lastUci: String? = null
        for (step in line.steps) {
            val mv = pos.parseUci(step.uci) ?: break
            pos = pos.makeMoveCopy(mv)
            lastUci = step.uci
        }
        return pos to lastUci
    }
}
