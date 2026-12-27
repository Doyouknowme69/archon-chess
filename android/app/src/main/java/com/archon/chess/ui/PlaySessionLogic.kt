package com.archon.chess.ui

import androidx.compose.runtime.Immutable
import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.STARTPOS_FEN
import kotlin.math.max

enum class PlayMode(val label: String) {
    COACH("Coach"),
    BOTS("Bots"),
    ENGINE("Engine"),
    PASS_AND_PLAY("2P")
}

enum class BotCategory(val label: String) {
    CASUAL("Casual"),
    CLUB_GAMBITEERS("Club & Gambits"),
    CREATORS_TACTICIANS("Creators"),
    GRANDMASTERS("Legends"),
    BOSS("Boss")
}

enum class OrientationMode(val label: String) {
    FACE_TO_FACE("Face-to-Face"),
    AUTO_FLIP("Auto-Flip"),
    FIXED("Fixed")
}

enum class SidePreference(val label: String) {
    WHITE("White"),
    RANDOM("Random"),
    BLACK("Black")
}

enum class TimeControlPreset(val label: String, val group: String, val initialSeconds: Int, val incSeconds: Int) {
    UNLIMITED("Unlimited", "Casual", 0, 0),
    BULLET_1_0("1+0", "Bullet", 60, 0),
    BULLET_2_1("2+1", "Bullet", 120, 1),
    BLITZ_3_0("3+0", "Blitz", 180, 0),
    BLITZ_3_2("3+2", "Blitz", 180, 2),
    BLITZ_5_0("5+0", "Blitz", 300, 0),
    BLITZ_5_3("5+3", "Blitz", 300, 3),
    RAPID_10_0("10+0", "Rapid", 600, 0),
    RAPID_10_5("10+5", "Rapid", 600, 5),
    RAPID_15_10("15+10", "Rapid", 900, 10);

    val initialMs: Long get() = initialSeconds * 1000L
    val incMs: Long get() = incSeconds * 1000L
}

val BOT_SHEET_TIME_CONTROLS = listOf(
    TimeControlPreset.UNLIMITED,
    TimeControlPreset.BULLET_1_0,
    TimeControlPreset.BLITZ_3_0,
    TimeControlPreset.BLITZ_3_2,
    TimeControlPreset.BLITZ_5_0,
    TimeControlPreset.RAPID_10_0,
    TimeControlPreset.RAPID_15_10
)

@Immutable
data class BotPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val playstyleTag: String,
    val category: BotCategory,
    val quote: String,
    val elo: Int,
    val accentHex: Long,
    val limitStrength: Boolean = true,
    val openingLine: String,
    val captureLine: String,
    val lostPieceLine: String,
    val checkLine: String,
    val winLine: String,
    val loseLine: String,
    val drawLine: String
)

/**
 * 20 distinct bots in 5 Chess.com-style categories.
 * Every bot has a unique custom Android Vector Drawable portrait (`bot_avatar_<id>.xml`).
 */
val BOT_PRESETS = listOf(
    // --- CASUAL (300–900) ---
    BotPreset(
        id = "barnaby", name = "Barnaby", subtitle = "Cozy Beginner", playstyleTag = "Friendly",
        category = BotCategory.CASUAL,
        quote = "Tea is warm, pawns are moving — let's enjoy chess!",
        elo = 300, accentHex = 0xFF6EE7B7,
        openingLine = "Ooh, let me push a pawn and see what happens.",
        captureLine = "Oh! I can take that? Exciting!",
        lostPieceLine = "Whoopsie, I forgot about that piece.",
        checkLine = "Check! Goodness, did I do that right?",
        winLine = "What a lovely surprise! Shall we play again?",
        loseLine = "Bravo! You played wonderfully.",
        drawLine = "A friendly tie — tea all around!"
    ),
    BotPreset(
        id = "milo", name = "Milo", subtitle = "Casual", playstyleTag = "Curious",
        category = BotCategory.CASUAL,
        quote = "Still learning forks — let's have a fun game!",
        elo = 550, accentHex = 0xFF38C985,
        openingLine = "Ooh, nice opening! I am still warming up.",
        captureLine = "Wait, was that free? I will take it!",
        lostPieceLine = "Whoa, I missed that completely.",
        checkLine = "Check! Your king looks busy.",
        winLine = "Wait, I won? Great game, friend!",
        loseLine = "Nice win! You taught me something.",
        drawLine = "A draw! We both fought hard."
    ),
    BotPreset(
        id = "zoe", name = "Zoe", subtitle = "Casual", playstyleTag = "Energetic",
        category = BotCategory.CASUAL,
        quote = "Knights are my favorite — watch them hop!",
        elo = 850, accentHex = 0xFF38BDF8,
        openingLine = "Quick development time! Here come the knights.",
        captureLine = "Snagged it cleanly!",
        lostPieceLine = "Okay, fair trade — wait no, that was free!",
        checkLine = "Surprise check!",
        winLine = "Yay! Good game — up for round two?",
        loseLine = "Nicely done! I need to protect my pieces better.",
        drawLine = "Draw! Super fun match."
    ),

    // --- CLUB & GAMBITEERS (1100–1550) ---
    BotPreset(
        id = "maya", name = "Maya", subtitle = "Club", playstyleTag = "Solid",
        category = BotCategory.CLUB_GAMBITEERS,
        quote = "Develop pieces, castle early, control the center.",
        elo = 1150, accentHex = 0xFF56B89A,
        openingLine = "Clean development wins club games.",
        captureLine = "Always watch your undefended squares.",
        lostPieceLine = "Good eye — I overlooked that tactic.",
        checkLine = "Check! Time to test your king safety.",
        winLine = "Good match! Want to check Game Review?",
        loseLine = "Sharp play! You earned that point.",
        drawLine = "Balanced game — fair handshake."
    ),
    BotPreset(
        id = "rico", name = "Rico", subtitle = "Gambit Gremlin", playstyleTag = "Alien / Stafford",
        category = BotCategory.CLUB_GAMBITEERS,
        quote = "Why keep a pawn when you can launch a king hunt?",
        elo = 1400, accentHex = 0xFFF97316,
        openingLine = "Hope you studied the Alien and Stafford gambits!",
        captureLine = "Snacks for the attack fund!",
        lostPieceLine = "Material is fake — watch my bishops!",
        checkLine = "Check! Chaos mode unlocked.",
        winLine = "Gambit supremacy! Rematch?",
        loseLine = "You refuted the spice! Huge respect.",
        drawLine = "Too chaotic to lose, too wild to win!"
    ),
    BotPreset(
        id = "vikram", name = "Vikram", subtitle = "Tactician", playstyleTag = "Sharp",
        category = BotCategory.CLUB_GAMBITEERS,
        quote = "If there is a fork, I will find it.",
        elo = 1550, accentHex = 0xFF7CA7E8,
        openingLine = "Keep your pieces protected — fireworks ahead.",
        captureLine = "Tactical shot landed. Count the tempo!",
        lostPieceLine = "Clever counter-shot. Respect.",
        checkLine = "Check! One slip and mate follows.",
        winLine = "Calculated to the end! Rematch?",
        loseLine = "Brutal tactics! Well deserved.",
        drawLine = "Both sides dodged the traps."
    ),

    // --- CREATORS & TACTICIANS (1750–2350) ---
    BotPreset(
        id = "andrea", name = "Andrea Botez", subtitle = "Creator", playstyleTag = "Chaotic",
        category = BotCategory.CREATORS_TACTICIANS,
        quote = "No fear, pure chaos, attack the king!",
        elo = 1800, accentHex = 0xFFFB7185,
        openingLine = "Let's make this super messy right away!",
        captureLine = "Sniped that right off the board!",
        lostPieceLine = "Wait my piece! Okay, counterattack time.",
        checkLine = "Check! Run king, run!",
        winLine = "Let's go! High energy chess wins!",
        loseLine = "GGs! You survived the chaos.",
        drawLine = "Wild game — somehow we drew!"
    ),
    BotPreset(
        id = "nadia", name = "Nadia", subtitle = "Endgame Monk", playstyleTag = "Calm Technique",
        category = BotCategory.CREATORS_TACTICIANS,
        quote = "Trade the queens, activate the king, breathe.",
        elo = 1950, accentHex = 0xFF818CF8,
        openingLine = "Patience. Harmony outlasts impulse.",
        captureLine = "A calm, purposeful simplification.",
        lostPieceLine = "Accepted with equanimity. Rebuilding.",
        checkLine = "Check. Stay poised.",
        winLine = "Serene precision carries the endgame.",
        loseLine = "Your clarity shone today. Well played.",
        drawLine = "Perfect equilibrium."
    ),
    BotPreset(
        id = "alexandra", name = "Alexandra Botez", subtitle = "Creator", playstyleTag = "Aggressive",
        category = BotCategory.CREATORS_TACTICIANS,
        quote = "Queen's Gambit energy — attack first, ask later.",
        elo = 2050, accentHex = 0xFFF472B6,
        openingLine = "Queen's Gambit style! Let's fight for the center.",
        captureLine = "Don't leave the queen on a loose diagonal!",
        lostPieceLine = "Okay, okay — that was a real tactic.",
        checkLine = "Check! Pressure is building fast.",
        winLine = "Great match! Want a quick rematch?",
        loseLine = "Well played — I need to keep my queen safe!",
        drawLine = "Fun draw! That was wild."
    ),
    BotPreset(
        id = "elena", name = "Elena", subtitle = "Master", playstyleTag = "Positional",
        category = BotCategory.CREATORS_TACTICIANS,
        quote = "Quiet moves build unstoppable pressure.",
        elo = 2150, accentHex = 0xFFA78BFA,
        openingLine = "Show me your plan for the weak squares.",
        captureLine = "Small concessions turn into winning edges.",
        lostPieceLine = "Well found. The position remains tense.",
        checkLine = "Check. Your king needs shelter.",
        winLine = "Technique decides the endgame. Well played.",
        loseLine = "Masterful game — well earned.",
        drawLine = "A clean theoretical draw."
    ),
    BotPreset(
        id = "levy", name = "Levy Gotham", subtitle = "Creator", playstyleTag = "Vienna / Caro",
        category = BotCategory.CREATORS_TACTICIANS,
        quote = "Stop hanging pieces on move six! Let's go.",
        elo = 2350, accentHex = 0xFFE6B85C,
        openingLine = "Vienna or Caro-Kann mood today — bring it!",
        captureLine = "Danger levels! Thanks for the freebie.",
        lostPieceLine = "Wait a second, did I just blunder? Hold on.",
        checkLine = "Check! Always check checks, captures, attacks!",
        winLine = "GG! Hit Game Review to see the moments.",
        loseLine = "No way! You actually got me cleanly.",
        drawLine = "Draw! Solid defense on both sides."
    ),

    // --- GRANDMASTERS & LEGENDS (2500–2850) ---
    BotPreset(
        id = "kael", name = "Kael", subtitle = "Grandmaster", playstyleTag = "Clinical",
        category = BotCategory.GRANDMASTERS,
        quote = "Every single tempo carries a price.",
        elo = 2500, accentHex = 0xFFE26161,
        openingLine = "Precision only. Let us test your prep.",
        captureLine = "That concession is decisive.",
        lostPieceLine = "Unexpected resource. Impressive.",
        checkLine = "Check. Your defense is cracking.",
        winLine = "Clean conversion. Ready for another?",
        loseLine = "Exceptional play. You outplayed me.",
        drawLine = "Strong defense. Draw agreed."
    ),
    BotPreset(
        id = "tal", name = "Mikhail Tal", subtitle = "Magician", playstyleTag = "Sacrifices",
        category = BotCategory.GRANDMASTERS,
        quote = "Take your opponent into a deep dark forest.",
        elo = 2650, accentHex = 0xFFE26161,
        openingLine = "Pieces crave diagonals, not wooden cages!",
        captureLine = "A small gift — wait until the king hunt begins.",
        lostPieceLine = "Material is only a rumor. Attack continues!",
        checkLine = "Check! The magic awakens.",
        winLine = "Beauty triumphs over fear. Thank you for playing!",
        loseLine = "You found the narrow path out of the forest.",
        drawLine = "A dazzling truce worthy of Riga."
    ),
    BotPreset(
        id = "judit", name = "Judit Polgar", subtitle = "Legend", playstyleTag = "Initiative",
        category = BotCategory.GRANDMASTERS,
        quote = "Play boldly — attack with every single piece.",
        elo = 2730, accentHex = 0xFF10B981,
        openingLine = "Fight for the initiative from move one.",
        captureLine = "Decisive piece coordination.",
        lostPieceLine = "Sharp counterplay — recalculating!",
        checkLine = "Check! Keep pushing the attack.",
        winLine = "Relentless energy carried the day.",
        loseLine = "Magnificent fighting chess. Bravo!",
        drawLine = "Hard-fought draw on both flanks."
    ),
    BotPreset(
        id = "hikaru", name = "Hikaru", subtitle = "Speed Shark", playstyleTag = "Blitz Tricks",
        category = BotCategory.GRANDMASTERS,
        quote = "Play fast, stay tricky, never blink.",
        elo = 2750, accentHex = 0xFF38C985,
        openingLine = "Okay, let's keep it tricky and see what happens.",
        captureLine = "Yup, taking that. Easy conversion.",
        lostPieceLine = "Oh, interesting move — I actually missed that.",
        checkLine = "Check! Wait, everything is defended.",
        winLine = "Good game, I literally don't lose these.",
        loseLine = "Wow, really strong game. Respect.",
        drawLine = "Fair enough, solid repetition."
    ),
    BotPreset(
        id = "vishy", name = "Vishy Anand", subtitle = "Legend", playstyleTag = "Rapid Vision",
        category = BotCategory.GRANDMASTERS,
        quote = "Classical clarity meets lightning intuition.",
        elo = 2760, accentHex = 0xFFE6B85C,
        openingLine = "Let's test your classical understanding.",
        captureLine = "Clean tactical pickup.",
        lostPieceLine = "Very resourceful — well spotted!",
        checkLine = "Check! Mind the diagonals.",
        winLine = "Crisp calculation from opening to finish.",
        loseLine = "Wonderful game — thoroughly earned!",
        drawLine = "A refined theoretical draw."
    ),
    BotPreset(
        id = "fischer", name = "Bobby Fischer", subtitle = "Legend", playstyleTag = "Pure Truth",
        category = BotCategory.GRANDMASTERS,
        quote = "I believe in good moves — nothing else matters.",
        elo = 2780, accentHex = 0xFF94A3B8,
        openingLine = "Best by test. Show me your preparation.",
        captureLine = "Concrete and exact.",
        lostPieceLine = "Sharp move. Let's look closer.",
        checkLine = "Check. Your position is collapsing.",
        winLine = "Absolute clarity decides the board.",
        loseLine = "Impressive game. You found the truth.",
        drawLine = "Dead equal. Well defended."
    ),
    BotPreset(
        id = "kasparov", name = "Garry Kasparov", subtitle = "Legend", playstyleTag = "Dynamic Power",
        category = BotCategory.GRANDMASTERS,
        quote = "Force, energy, and deep preparation win wars.",
        elo = 2820, accentHex = 0xFFEF4444, limitStrength = false,
        openingLine = "Prepare for maximum central tension.",
        captureLine = "Total domination of the position.",
        lostPieceLine = "Serious counter-blow — respect!",
        checkLine = "Check! Feel the pressure mounting.",
        winLine = "Pure dynamic power prevailed.",
        loseLine = "Extraordinary precision! Hats off.",
        drawLine = "An intense battle worthy of a match."
    ),
    BotPreset(
        id = "magnus", name = "Magnus Carlsen", subtitle = "World #1", playstyleTag = "Endgame Squeeze",
        category = BotCategory.GRANDMASTERS,
        quote = "Equal positions are just waiting to be squeezed.",
        elo = 2850, accentHex = 0xFFE6B85C, limitStrength = false,
        openingLine = "Simple chess. Let us reach an endgame.",
        captureLine = "You cannot give me a pawn like that.",
        lostPieceLine = "Sharp move. Now I must calculate.",
        checkLine = "Check. The squeeze is nearly complete.",
        winLine = "A tiny edge is all it takes.",
        loseLine = "Brilliant game. You played like a champion.",
        drawLine = "Impressive accuracy to hold the draw."
    ),

    // --- BOSS ---
    BotPreset(
        id = "archon", name = "ARCHON Unchained", subtitle = "Boss Engine", playstyleTag = "Full NNUE",
        category = BotCategory.BOSS,
        quote = "Full ARM NEON neural search without limits.",
        elo = 2900, accentHex = 0xFFE6B85C, limitStrength = false,
        openingLine = "Neural evaluation active. Play your best.",
        captureLine = "Material advantage secured.",
        lostPieceLine = "Bold sacrifice. Evaluating deeply.",
        checkLine = "Check. Defensive window narrowing.",
        winLine = "Game over. Run Review to spot the turn.",
        loseLine = "Impressive upset! Save this to memory.",
        drawLine = "Equilibrium held to the end."
    )
)

@Immutable
data class EngineOpeningOption(
    val id: String,
    val label: String,
    val startFen: String = STARTPOS_FEN,
    val movesUci: List<String> = emptyList()
)

val ENGINE_OPENINGS = listOf(
    EngineOpeningOption("std", "Standard"),
    EngineOpeningOption("sicilian", "Sicilian", movesUci = listOf("e2e4", "c7c5")),
    EngineOpeningOption("italian", "Italian", movesUci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")),
    EngineOpeningOption("qgd", "QGD", movesUci = listOf("d2d4", "d7d5", "c2c4", "e7e6")),
    EngineOpeningOption("french", "French", movesUci = listOf("e2e4", "e7e6")),
    EngineOpeningOption("caro", "Caro-Kann", movesUci = listOf("e2e4", "c7c6")),
    EngineOpeningOption("ruy", "Ruy Lopez", movesUci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1b5"))
)

data class PlayState(
    val mode: PlayMode = PlayMode.BOTS,
    val botCategory: BotCategory = BotCategory.CREATORS_TACTICIANS,
    val startFen: String = STARTPOS_FEN,
    val initialMovesUci: List<String> = emptyList(),
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val playerColor: Color = Color.WHITE,
    val sidePreference: SidePreference = SidePreference.WHITE,
    val activeBot: BotPreset = BOT_PRESETS.first { it.id == "maya" },
    val customElo: Int = 1800,
    val selectedOpeningId: String = "std",
    val customFenInput: String = "",
    val showLiveEvalBar: Boolean = false,
    val liveEvalWhite: EvalScore = EvalScore(0),
    val timeControl: TimeControlPreset = TimeControlPreset.RAPID_10_0,
    val orientationMode: OrientationMode = OrientationMode.FACE_TO_FACE,
    val whitePlayerName: String = "White",
    val blackPlayerName: String = "Black",
    val whiteTimeMs: Long = 600_000L,
    val blackTimeMs: Long = 600_000L,
    val paused: Boolean = false,
    val gameActive: Boolean = false,
    val engineThinking: Boolean = false,
    val statusText: String = "Choose a match to begin",
    val gameResult: String? = null,
    val resultReason: String? = null,
    val showResultModal: Boolean = false,
    val showDrawOfferDialog: Boolean = false,
    val drawOfferedBy: Color? = null,
    val hintMoveUci: String? = null,
    val coachMessage: String? = null,
    val botSpeech: String? = null,
    val botSpeechId: Int = 0,
    val lastSavedMemoryCount: Int? = null,
    val flipped: Boolean = false
)

@Immutable
data class CapturedSummary(
    val whiteCaptured: List<PieceType>,
    val blackCaptured: List<PieceType>,
    val whiteMaterialDiff: Int
)

data class PlayMoveOutcome(
    val state: PlayState,
    val accepted: Boolean,
    val shouldTriggerEngine: Boolean,
    val move: ChessMove? = null,
    val san: String? = null,
    val givesCheck: Boolean = false
)

/**
 * Pure, deterministic state machine for Coach, Bots, Engine, and Pass & Play.
 */
object PlaySessionLogic {

    fun resolveSidePreference(pref: SidePreference, randomWhite: Boolean): Color = when (pref) {
        SidePreference.WHITE -> Color.WHITE
        SidePreference.BLACK -> Color.BLACK
        SidePreference.RANDOM -> if (randomWhite) Color.WHITE else Color.BLACK
    }

    fun configureBotMatch(
        state: PlayState,
        bot: BotPreset,
        sidePref: SidePreference,
        timeControl: TimeControlPreset,
        randomWhite: Boolean = true
    ): PlayState {
        val playerColor = resolveSidePreference(sidePref, randomWhite)
        val engineStarts = playerColor == Color.BLACK
        return state.copy(
            mode = PlayMode.BOTS,
            activeBot = bot,
            sidePreference = sidePref,
            playerColor = playerColor,
            timeControl = timeControl,
            whiteTimeMs = timeControl.initialMs,
            blackTimeMs = timeControl.initialMs,
            position = ChessPosition.startpos(),
            startFen = STARTPOS_FEN,
            initialMovesUci = emptyList(),
            movesUci = emptyList(),
            movesSan = emptyList(),
            flipped = playerColor == Color.BLACK,
            paused = false,
            gameActive = true,
            engineThinking = false,
            gameResult = null,
            resultReason = null,
            showResultModal = false,
            showDrawOfferDialog = false,
            hintMoveUci = null,
            coachMessage = null,
            botSpeech = bot.openingLine,
            botSpeechId = state.botSpeechId + 1,
            lastSavedMemoryCount = null,
            statusText = if (engineStarts) "${bot.name} is thinking" else "Your move"
        )
    }

    fun isInteractive(state: PlayState): Boolean {
        if (!state.gameActive || state.paused || state.gameResult != null) return false
        return if (state.mode == PlayMode.PASS_AND_PLAY) {
            true
        } else {
            !state.engineThinking && state.position.sideToMove == state.playerColor
        }
    }

    fun applyHumanMove(state: PlayState, move: ChessMove): PlayMoveOutcome {
        if (!isInteractive(state)) {
            return PlayMoveOutcome(state, accepted = false, shouldTriggerEngine = false)
        }
        val legal = state.position.generateLegalMoves()
        val canonical = legal.firstOrNull {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: return PlayMoveOutcome(state, accepted = false, shouldTriggerEngine = false)

        val before = state.position
        val mover = before.sideToMove
        val san = before.toSan(canonical)
        val after = before.makeMoveCopy(canonical)
        val check = after.inCheck()

        val inc = state.timeControl.incMs
        val newWhiteMs = if (state.timeControl != TimeControlPreset.UNLIMITED && mover == Color.WHITE) {
            state.whiteTimeMs + inc
        } else state.whiteTimeMs
        val newBlackMs = if (state.timeControl != TimeControlPreset.UNLIMITED && mover == Color.BLACK) {
            state.blackTimeMs + inc
        } else state.blackTimeMs

        val nextFlipped = if (state.mode == PlayMode.PASS_AND_PLAY && state.orientationMode == OrientationMode.AUTO_FLIP) {
            after.sideToMove == Color.BLACK
        } else state.flipped

        val end = checkGameEnd(state, after)
        val nextSpeech = if (state.mode == PlayMode.BOTS) {
            val bot = state.activeBot
            when {
                end?.first == "1-0" && state.playerColor == Color.WHITE -> bot.loseLine
                end?.first == "0-1" && state.playerColor == Color.BLACK -> bot.loseLine
                end?.first == "1/2-1/2" -> bot.drawLine
                canonical.isCapture -> bot.lostPieceLine
                else -> state.botSpeech
            }
        } else state.botSpeech

        val speechChanged = nextSpeech != state.botSpeech
        val nextStatus = when {
            end != null -> end.second
            state.mode == PlayMode.PASS_AND_PLAY -> "${if (after.sideToMove == Color.WHITE) state.whitePlayerName else state.blackPlayerName} to move"
            else -> "${if (state.mode == PlayMode.BOTS) state.activeBot.name else "ARCHON"} is thinking"
        }

        val updated = state.copy(
            position = after,
            movesUci = state.movesUci + canonical.toUci(),
            movesSan = state.movesSan + san,
            whiteTimeMs = newWhiteMs,
            blackTimeMs = newBlackMs,
            hintMoveUci = null,
            flipped = nextFlipped,
            gameActive = end == null,
            engineThinking = false,
            gameResult = end?.first,
            resultReason = end?.second,
            showResultModal = end != null,
            statusText = nextStatus,
            botSpeech = nextSpeech,
            botSpeechId = if (speechChanged) state.botSpeechId + 1 else state.botSpeechId
        )

        val triggerEngine = (state.mode != PlayMode.PASS_AND_PLAY) && (end == null)
        return PlayMoveOutcome(updated, true, triggerEngine, canonical, san, check)
    }

    fun applyEngineMove(state: PlayState, uci: String): PlayMoveOutcome {
        if (state.mode == PlayMode.PASS_AND_PLAY || !state.gameActive || state.gameResult != null) {
            return PlayMoveOutcome(state.copy(engineThinking = false), accepted = false, shouldTriggerEngine = false)
        }
        val before = state.position
        val engineMove = before.parseUci(uci) ?: before.generateLegalMoves().firstOrNull()
            ?: return PlayMoveOutcome(state.copy(engineThinking = false), accepted = false, shouldTriggerEngine = false)

        val mover = before.sideToMove
        val san = before.toSan(engineMove)
        val after = before.makeMoveCopy(engineMove)
        val check = after.inCheck()

        val inc = state.timeControl.incMs
        val newWhiteMs = if (state.timeControl != TimeControlPreset.UNLIMITED && mover == Color.WHITE) {
            state.whiteTimeMs + inc
        } else state.whiteTimeMs
        val newBlackMs = if (state.timeControl != TimeControlPreset.UNLIMITED && mover == Color.BLACK) {
            state.blackTimeMs + inc
        } else state.blackTimeMs

        val end = checkGameEnd(state, after)
        val nextSpeech = if (state.mode == PlayMode.BOTS) {
            val bot = state.activeBot
            when {
                end?.first == "1-0" && state.playerColor == Color.BLACK -> bot.winLine
                end?.first == "0-1" && state.playerColor == Color.WHITE -> bot.winLine
                end?.first == "1/2-1/2" -> bot.drawLine
                check -> bot.checkLine
                engineMove.isCapture -> bot.captureLine
                state.movesUci.size <= 3 -> bot.openingLine
                else -> state.botSpeech
            }
        } else state.botSpeech

        val speechChanged = nextSpeech != state.botSpeech
        val updated = state.copy(
            position = after,
            movesUci = state.movesUci + engineMove.toUci(),
            movesSan = state.movesSan + san,
            whiteTimeMs = newWhiteMs,
            blackTimeMs = newBlackMs,
            engineThinking = false,
            gameActive = end == null,
            gameResult = end?.first,
            resultReason = end?.second,
            showResultModal = end != null,
            statusText = end?.second ?: "Your move",
            botSpeech = nextSpeech,
            botSpeechId = if (speechChanged) state.botSpeechId + 1 else state.botSpeechId
        )

        return PlayMoveOutcome(updated, true, false, engineMove, san, check)
    }

    fun tickClock(state: PlayState, deltaMs: Long): PlayState {
        if (!state.gameActive || state.paused || state.timeControl == TimeControlPreset.UNLIMITED || state.gameResult != null) {
            return state
        }
        val d = max(0L, deltaMs)
        return if (state.position.sideToMove == Color.WHITE) {
            val left = (state.whiteTimeMs - d).coerceAtLeast(0L)
            if (left == 0L) {
                val winner = if (state.mode == PlayMode.PASS_AND_PLAY) state.blackPlayerName else if (state.playerColor == Color.BLACK) "You" else state.activeBot.name
                state.copy(
                    whiteTimeMs = 0L,
                    gameActive = false,
                    engineThinking = false,
                    gameResult = "0-1",
                    resultReason = "Time out — $winner win${if (winner == "You") "" else "s"} on time",
                    showResultModal = true,
                    statusText = "Flag! Black wins"
                )
            } else state.copy(whiteTimeMs = left)
        } else {
            val left = (state.blackTimeMs - d).coerceAtLeast(0L)
            if (left == 0L) {
                val winner = if (state.mode == PlayMode.PASS_AND_PLAY) state.whitePlayerName else if (state.playerColor == Color.WHITE) "You" else state.activeBot.name
                state.copy(
                    blackTimeMs = 0L,
                    gameActive = false,
                    engineThinking = false,
                    gameResult = "1-0",
                    resultReason = "Time out — $winner win${if (winner == "You") "" else "s"} on time",
                    showResultModal = true,
                    statusText = "Flag! White wins"
                )
            } else state.copy(blackTimeMs = left)
        }
    }

    fun checkGameEnd(state: PlayState, pos: ChessPosition): Pair<String, String>? {
        return when {
            pos.isCheckmate() -> {
                val winner = pos.sideToMove.opposite()
                val res = if (winner == Color.WHITE) "1-0" else "0-1"
                val text = when {
                    state.mode == PlayMode.PASS_AND_PLAY ->
                        "Checkmate — ${if (winner == Color.WHITE) state.whitePlayerName else state.blackPlayerName} wins"
                    winner == state.playerColor -> "Checkmate — You win!"
                    else -> "Checkmate — ${if (state.mode == PlayMode.BOTS) state.activeBot.name else "ARCHON"} wins"
                }
                res to text
            }
            pos.isStalemate() -> "1/2-1/2" to "Draw by stalemate"
            pos.isInsufficientMaterial() -> "1/2-1/2" to "Draw by insufficient material"
            pos.halfmoveClock >= 100 -> "1/2-1/2" to "Draw by 50-move rule"
            else -> null
        }
    }

    fun computeCaptured(position: ChessPosition): CapturedSummary {
        val startCounts = mapOf(
            PieceType.QUEEN to 1,
            PieceType.ROOK to 2,
            PieceType.BISHOP to 2,
            PieceType.KNIGHT to 2,
            PieceType.PAWN to 8
        )
        val wCount = mutableMapOf<PieceType, Int>()
        val bCount = mutableMapOf<PieceType, Int>()
        var wMat = 0
        var bMat = 0
        for (sq in 0..63) {
            val p = position.pieceAt(sq) ?: continue
            if (p.type == PieceType.KING) continue
            val pts = piecePoints(p.type)
            if (p.color == Color.WHITE) {
                wCount[p.type] = (wCount[p.type] ?: 0) + 1
                wMat += pts
            } else {
                bCount[p.type] = (bCount[p.type] ?: 0) + 1
                bMat += pts
            }
        }
        val order = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)
        val whiteCaptured = ArrayList<PieceType>()
        val blackCaptured = ArrayList<PieceType>()
        for (pt in order) {
            repeat((startCounts[pt]!! - (bCount[pt] ?: 0)).coerceAtLeast(0)) { whiteCaptured.add(pt) }
            repeat((startCounts[pt]!! - (wCount[pt] ?: 0)).coerceAtLeast(0)) { blackCaptured.add(pt) }
        }
        return CapturedSummary(whiteCaptured, blackCaptured, wMat - bMat)
    }

    fun piecePoints(pt: PieceType): Int = when (pt) {
        PieceType.PAWN -> 1
        PieceType.KNIGHT -> 3
        PieceType.BISHOP -> 3
        PieceType.ROOK -> 5
        PieceType.QUEEN -> 9
        PieceType.KING -> 0
    }

    fun formatClockMs(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        if (clamped < 10_000L) {
            val tenths = clamped / 100L
            return "%d.%d".format(tenths / 10L, tenths % 10L)
        }
        val totalSec = (clamped + 999L) / 1000L
        return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
    }
}
