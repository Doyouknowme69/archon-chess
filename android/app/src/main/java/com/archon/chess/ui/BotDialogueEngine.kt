package com.archon.chess.ui

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.PieceType

/**
 * 20 rich reaction triggers for context-aware, non-repeating bot dialogue.
 */
enum class DialogueTrigger {
    GAME_START,
    OPENING_NAMED,
    CAPTURE_PAWN,
    CAPTURE_MINOR,
    CAPTURE_MAJOR,
    CAPTURE_QUEEN,
    PLAYER_BLUNDER,
    PLAYER_BRILLIANT,
    BOT_BLUNDER,
    CHECK_GIVEN,
    CHECK_RECEIVED,
    CASTLE,
    PROMOTION,
    LOW_CLOCK,
    WINNING_BIG,
    LOSING_BIG,
    ENDGAME,
    CHECKMATE_WIN,
    CHECKMATE_LOSS,
    DRAW
}

/**
 * Context-aware bot dialogue engine with a **6-line non-repeating ring buffer**
 * per match so bots like Andrea Botez, Levy, Hikaru, and Magnus never repeat
 * the same canned capture phrase back-to-back.
 */
class BotDialogueEngine(private val ringCapacity: Int = 6) {
    private val recentLines = ArrayDeque<String>(ringCapacity)
    private var lastTrigger: DialogueTrigger? = null
    private var selectionCounter = 0

    fun reset() {
        recentLines.clear()
        lastTrigger = null
        selectionCounter = 0
    }

    fun recentHistory(): List<String> = recentLines.toList()

    fun say(
        botId: String,
        trigger: DialogueTrigger,
        openingName: String? = null
    ): String {
        val pool = linesFor(botId, trigger, openingName)
        if (pool.isEmpty()) return "Your move."

        // Prefer lines not present in the 6-line ring buffer.
        val fresh = pool.filter { it !in recentLines }
        val candidates = if (fresh.isNotEmpty()) fresh else pool
        val picked = candidates[(selectionCounter + if (trigger == lastTrigger) 1 else 0) % candidates.size]
        selectionCounter++
        lastTrigger = trigger

        if (recentLines.size >= ringCapacity) {
            recentLines.removeFirst()
        }
        recentLines.addLast(picked)
        return picked
    }

    fun classifyMoveTrigger(
        before: ChessPosition,
        move: ChessMove,
        isBotMove: Boolean,
        isCheck: Boolean,
        evalSwingForBotCp: Int = 0,
        botClockMs: Long = Long.MAX_VALUE,
        openingName: String? = null,
        plyCount: Int = 0
    ): DialogueTrigger {
        val after = before.makeMoveCopy(move)
        if (after.isCheckmate()) {
            return if (isBotMove) DialogueTrigger.CHECKMATE_WIN else DialogueTrigger.CHECKMATE_LOSS
        }
        if (after.isStalemate() || after.isInsufficientMaterial()) return DialogueTrigger.DRAW
        if (move.promotion != null) return DialogueTrigger.PROMOTION
        if (isBotMove && botClockMs in 1..20_000L) return DialogueTrigger.LOW_CLOCK
        if (move.isCastle) return DialogueTrigger.CASTLE
        if (!isBotMove && evalSwingForBotCp >= 220) return DialogueTrigger.PLAYER_BLUNDER
        if (!isBotMove && evalSwingForBotCp <= -200) return DialogueTrigger.PLAYER_BRILLIANT
        if (isBotMove && evalSwingForBotCp <= -220) return DialogueTrigger.BOT_BLUNDER

        if (move.isCapture) {
            val captured = before.pieceAt(move.to)?.type ?: if (move.isEnPassant) PieceType.PAWN else null
            return when (captured) {
                PieceType.QUEEN -> DialogueTrigger.CAPTURE_QUEEN
                PieceType.ROOK -> DialogueTrigger.CAPTURE_MAJOR
                PieceType.BISHOP, PieceType.KNIGHT -> DialogueTrigger.CAPTURE_MINOR
                else -> DialogueTrigger.CAPTURE_PAWN
            }
        }
        if (isCheck) return if (isBotMove) DialogueTrigger.CHECK_GIVEN else DialogueTrigger.CHECK_RECEIVED
        if (plyCount <= 6 && !openingName.isNullOrBlank()) return DialogueTrigger.OPENING_NAMED
        if (after.nonPawnMaterial(Color.WHITE) + after.nonPawnMaterial(Color.BLACK) <= 2200) {
            return DialogueTrigger.ENDGAME
        }
        if (evalSwingForBotCp >= 450) return DialogueTrigger.WINNING_BIG
        if (evalSwingForBotCp <= -450) return DialogueTrigger.LOSING_BIG
        return DialogueTrigger.GAME_START
    }

    private fun linesFor(botId: String, trigger: DialogueTrigger, openingName: String?): List<String> {
        val op = openingName?.takeIf { it.isNotBlank() } ?: "that line"
        val persona = PERSONA_LINES[botId] ?: emptyMap()
        persona[trigger]?.let { custom ->
            return if (trigger == DialogueTrigger.OPENING_NAMED) custom.map { it.replace("{op}", op) } else custom
        }
        val fallback = DEFAULT_LINES[trigger] ?: listOf("Interesting choice. Let's play on.")
        return if (trigger == DialogueTrigger.OPENING_NAMED) fallback.map { it.replace("{op}", op) } else fallback
    }

    companion object {
        private val DEFAULT_LINES: Map<DialogueTrigger, List<String>> = mapOf(
            DialogueTrigger.GAME_START to listOf(
                "Ready on the board — play your best!",
                "Fresh board, clean start. Show me your plan.",
                "Let's have a sharp, memorable game!"
            ),
            DialogueTrigger.OPENING_NAMED to listOf(
                "Ah, {op}! Always a fascinating battleground.",
                "{op}? I know a few fun ideas here.",
                "Heading straight into {op}. Let's test your prep!"
            ),
            DialogueTrigger.CAPTURE_PAWN to listOf(
                "Snagging that pawn before it runs away.",
                "One quiet pawn off the board.",
                "Every pawn counts in the long run.",
                "I'll happily pocket that extra pawn."
            ),
            DialogueTrigger.CAPTURE_MINOR to listOf(
                "Cleanly trading off a minor piece.",
                "That knight/bishop looked a little loose.",
                "Scooping that piece up — watch your coordination.",
                "Thank you, I'll take the extra minor piece."
            ),
            DialogueTrigger.CAPTURE_MAJOR to listOf(
                "Big rook grab! That changes the math.",
                "Hard to turn down a free heavy piece.",
                "Oof, winning the rook swings this wide open.",
                "Off comes the rook — watch the back rank!"
            ),
            DialogueTrigger.CAPTURE_QUEEN to listOf(
                "Queen down! That hurts any attack.",
                "Grabbing the queen — massive turning point!",
                "Never leave the queen on a loose square!",
                "Off with her majesty — tough road ahead."
            ),
            DialogueTrigger.PLAYER_BLUNDER to listOf(
                "Whoa — double-check that square next time!",
                "That opened up a serious tactic for me.",
                "Ouch! I think something important just slipped.",
                "Hang on, that gives me a huge window."
            ),
            DialogueTrigger.PLAYER_BRILLIANT to listOf(
                "Wow, what a shot! Respect.",
                "Okay, I did NOT see that coming — well played.",
                "Brilliant find! You lit up the whole board."
            ),
            DialogueTrigger.BOT_BLUNDER to listOf(
                "Wait... did I really just drop that?",
                "Oops! My intuition got ahead of my calculation.",
                "Yikes, good catch — you caught me sleeping."
            ),
            DialogueTrigger.CHECK_GIVEN to listOf(
                "Check! Keep your king safe.",
                "Check — forcing move coming through.",
                "Watch the diagonal! Check."
            ),
            DialogueTrigger.CHECK_RECEIVED to listOf(
                "Nice check! Let me tuck my king safely.",
                "Respecting the check — stepping aside.",
                "Ooh, sharp check. Time to regroup."
            ),
            DialogueTrigger.CASTLE to listOf(
                "King tucked away, rook joining the party.",
                "Safe king first — good textbook habit.",
                "Castled and ready for the middlegame."
            ),
            DialogueTrigger.PROMOTION to listOf(
                "Fresh queen on the board! Game changer.",
                "Pawn made the full journey across!",
                "Promotion achieved — unstoppable momentum."
            ),
            DialogueTrigger.LOW_CLOCK to listOf(
                "Clock is ticking fast — pure instinct now!",
                "Time trouble! Trust the intuition!",
                "Down to seconds — no hesitating!"
            ),
            DialogueTrigger.WINNING_BIG to listOf(
                "Momentum is firmly on my side now.",
                "Feeling very comfortable converting this.",
                "Pieces are flying in harmony right now."
            ),
            DialogueTrigger.LOSING_BIG to listOf(
                "I'm fighting uphill here — time for tricks!",
                "Tough spot! Never resign before checking tactics.",
                "You're squeezing me hard — impressive."
            ),
            DialogueTrigger.ENDGAME to listOf(
                "Endgame time — king activity is everything!",
                "Fewer pieces, sharper precision.",
                "Welcome to the endgame. Every tempo matters."
            ),
            DialogueTrigger.CHECKMATE_WIN to listOf(
                "Checkmate! Great fight — rematch?",
                "GG! Hit Game Review to inspect the turning point."
            ),
            DialogueTrigger.CHECKMATE_LOSS to listOf(
                "Checkmate! Outplayed me cleanly — well done!",
                "What a finish! Respect — rematch sometime?"
            ),
            DialogueTrigger.DRAW to listOf(
                "Fair draw! Both sides defended well.",
                "Honors even — tight game from start to finish."
            )
        )

        private val PERSONA_LINES: Map<String, Map<DialogueTrigger, List<String>>> = mapOf(
            "andrea" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "No fear, pure chaos — let's push pawns!",
                    "Hope you like wild middlegames, let's go!",
                    "Attack first, count material later!"
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "Yoink! Free pawn energy!",
                    "One pawn closer to promoting a chaos queen.",
                    "Pawn down — lines are opening up!",
                    "Taking that pawn, keeping the tempo hot."
                ),
                DialogueTrigger.CAPTURE_MINOR to listOf(
                    "Sniped that piece right off the board!",
                    "Ooh, wasn't that bishop a bit too bold?",
                    "Clean scoop — now watch my attack roll.",
                    "Wait, that knight was hanging? Mine now!"
                ),
                DialogueTrigger.CAPTURE_MAJOR to listOf(
                    "BOOM! Heavy artillery coming off!",
                    "Rook acquired — straight into overdrive!",
                    "That rook just vanished! Sorry not sorry.",
                    "Massive grab — open files for days!"
                ),
                DialogueTrigger.CAPTURE_QUEEN to listOf(
                    "Oh NO, not the queen! Classic Botez moment!",
                    "Wait I got the queen?! Let's gooo!",
                    "Botez gambit claimed another victim!",
                    "Queen off the board — pure adrenaline!"
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check! Nowhere safe to hide!",
                    "Run king, run! Check!",
                    "Incoming check — keep those defenses tight!"
                ),
                DialogueTrigger.CHECKMATE_WIN to listOf(
                    "YES! Chaos chess wins again!",
                    "Checkmate! That was electric — rematch?"
                ),
                DialogueTrigger.CHECKMATE_LOSS to listOf(
                    "GGs! You survived the storm cleanly.",
                    "Okay okay, respect — you mated me fair!"
                )
            ),
            "levy" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Welcome back! Don't hang a piece on move six.",
                    "Vienna or Caro-Kann vibes today — let's play!",
                    "Eyes on the center, hands on the clock."
                ),
                DialogueTrigger.OPENING_NAMED to listOf(
                    "{op}! Classic Gotham repertoire territory.",
                    "Oh, we're playing {op}? Love to see it.",
                    "{op} on the board — now play moves with purpose!"
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "Free pawn? Thank you kindly.",
                    "Danger levels check — yup, that pawn was free.",
                    "Slowly collecting crumbs across the board.",
                    "Little pawn grab, solid position."
                ),
                DialogueTrigger.CAPTURE_MINOR to listOf(
                    "Stop hanging pieces! Scooping that one up.",
                    "Clean tactic — minor piece secured.",
                    "Count your defenders! That one was short.",
                    "Boom, taking the knight/bishop cleanly."
                ),
                DialogueTrigger.CAPTURE_MAJOR to listOf(
                    "AND I TAKE... THE ROOOOK!",
                    "Rook left unguarded? Say no more!",
                    "Major pickup right there — big swing.",
                    "That rook had a rough day."
                ),
                DialogueTrigger.CAPTURE_QUEEN to listOf(
                    "OH! A Botez Gambit live on the board!",
                    "Taking the queen — hit Game Review after this!",
                    "Your queen just clocked out early.",
                    "Huge blunder! Off comes the queen."
                ),
                DialogueTrigger.PLAYER_BLUNDER to listOf(
                    "Wait a minute... look at the center again!",
                    "Oh no, danger levels just flipped against you.",
                    "Check your loose pieces — that one slipped."
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check! Always check captures and attacks.",
                    "Look at that king dancing — check!",
                    "Forcing check right down your throat!"
                ),
                DialogueTrigger.CHECKMATE_WIN to listOf(
                    "GG! Check Game Review to see the turning point.",
                    "Clean mate! Drop into Openings to sharpen that line."
                )
            ),
            "hikaru" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Okay, let's keep it fast and super tricky.",
                    "Just playing moves, feeling good today.",
                    "Let's see if you know your blitz tricks."
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "Yup, taking the pawn, chat.",
                    "Simple pawn grab, nothing crazy.",
                    "I'll take it, keeps the position super safe.",
                    "Clean pawn, totally fine for me."
                ),
                DialogueTrigger.CAPTURE_MINOR to listOf(
                    "Okay yeah, taking that piece immediately.",
                    "Oops, you dropped a piece right there.",
                    "Easy pickup — position is totally winning.",
                    "No reason not to grab that."
                ),
                DialogueTrigger.CAPTURE_MAJOR to listOf(
                    "Taking the rook, yeah, that's game.",
                    "Pretty straightforward rook capture here.",
                    "Wait, that rook was hanging? Thanks.",
                    "Rook down, clean conversion incoming."
                ),
                DialogueTrigger.CAPTURE_QUEEN to listOf(
                    "Okay well, taking the queen. Literally easy.",
                    "Oh you hung the queen! Wild.",
                    "Queen gone — wrap it up.",
                    "Not much to calculate after grabbing a queen."
                ),
                DialogueTrigger.PLAYER_BLUNDER to listOf(
                    "Hmm, that might just lose on the spot.",
                    "Wait a second, did you see the reply?",
                    "Oh, that's a massive slip."
                ),
                DialogueTrigger.LOW_CLOCK to listOf(
                    "Premoving mode activated! Fast hands!",
                    "Time scramble? That's my playground.",
                    "Tick-tock — pure reflex chess!"
                ),
                DialogueTrigger.CHECKMATE_WIN to listOf(
                    "GG, I literally don't lose these.",
                    "Checkmate — sharp game though!"
                )
            ),
            "magnus" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Simple chess. Let's see who stays patient.",
                    "No need for fireworks — small edges win games.",
                    "Ready. Play cleanly."
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "That pawn was a real concession.",
                    "One pawn, slightly better structure. Enough.",
                    "A tiny advantage is all I need.",
                    "Thank you — now let's simplify."
                ),
                DialogueTrigger.CAPTURE_MINOR to listOf(
                    "You cannot give away active pieces lightly.",
                    "Quietly winning material.",
                    "Coordination matters; that piece fell off.",
                    "Clean capture. The conversion begins."
                ),
                DialogueTrigger.CAPTURE_MAJOR to listOf(
                    "A full rook decides any technical endgame.",
                    "Clinical pickup.",
                    "Decisive gain on the open file."
                ),
                DialogueTrigger.CAPTURE_QUEEN to listOf(
                    "Rarely gets simpler than winning the queen.",
                    "Off goes the queen. Technical finish from here."
                ),
                DialogueTrigger.ENDGAME to listOf(
                    "Finally, the real game begins.",
                    "Endgame precision — watch the king step forward.",
                    "This is where games are truly decided."
                ),
                DialogueTrigger.PLAYER_BRILLIANT to listOf(
                    "Sharp move. Now I actually have to calculate.",
                    "Impressive resource — well spotted."
                ),
                DialogueTrigger.CHECKMATE_WIN to listOf(
                    "A quiet squeeze all the way to checkmate.",
                    "Good game. You fought stubbornly."
                )
            ),
            "tal" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Let us wander into a deep, dark forest.",
                    "Pieces want freedom, not quiet cages!",
                    "Forget safety — let's paint magic on 64 squares."
                ),
                DialogueTrigger.CAPTURE_MINOR to listOf(
                    "A modest spark before the storm erupts.",
                    "Material is temporary; initiative is eternal.",
                    "One piece leaves, three diagonals awaken."
                ),
                DialogueTrigger.CAPTURE_MAJOR to listOf(
                    "Rooks fall when kings stand exposed!",
                    "The thunderclap just shook the board.",
                    "Heavy timber swept from the forest path."
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check! The king hunt begins!",
                    "Feel the draft around that throne — check!",
                    "Check! Beauty demands courage."
                ),
                DialogueTrigger.PLAYER_BRILLIANT to listOf(
                    "Bravo! A sacrificial soul after my own heart!",
                    "Magnificent! Riga would applaud that move."
                )
            ),
            "rico" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Gambit Gremlin reporting for duty — no boring pawns!",
                    "If it hangs a pawn for chaos, I'm playing it!",
                    "Alien, Stafford, Danish... pick your poison!"
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "Wait, I'M supposed to give pawns away!",
                    "Taking a pawn back for the attack fund.",
                    "Snacks before the sacrifice!"
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check! Hope you memorized the refutation!",
                    "Surprise check! Welcome to the gambit zone!"
                )
            ),
            "judit" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Strike early, coordinate everything, hunt the king.",
                    "Respect your opponent — never fear them."
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check! Keep pushing the initiative.",
                    "Zero hesitation — king safety first!"
                )
            ),
            "kasparov" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Energy, concrete lines, total dynamic control.",
                    "Every single move must ask a hard question."
                ),
                DialogueTrigger.WINNING_BIG to listOf(
                    "The center is completely paralyzed.",
                    "Total domination of time, space and initiative."
                )
            ),
            "fischer" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Play the best move on the board. Truth wins.",
                    "No tricks — pure, uncompromising chess."
                )
            ),
            "vishy" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Fast calculation and harmony — let's enjoy this.",
                    "Sharp classical lines always reward clarity."
                )
            ),
            "nadia" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Breathe. Simplify. Find the harmony of the pieces.",
                    "Patience wins more games than panic."
                ),
                DialogueTrigger.ENDGAME to listOf(
                    "Quiet squares speak loudest in the endgame.",
                    "King, pawns, harmony — pure meditation."
                )
            ),
            "archon" to mapOf(
                DialogueTrigger.GAME_START to listOf(
                    "Full ARM NEON neural search engaged.",
                    "No elo cap. Show me your deepest preparation."
                ),
                DialogueTrigger.CAPTURE_PAWN to listOf(
                    "Incremental pawn edge recorded.",
                    "Structure weakened; conversion score rising.",
                    "Material imbalance updated."
                ),
                DialogueTrigger.CHECK_GIVEN to listOf(
                    "Check. Defensive replies narrowing.",
                    "King exposed — forcing tree active."
                )
            )
        )
    }
}
