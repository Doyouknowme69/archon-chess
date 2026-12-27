package com.archon.chess.ui

import com.archon.chess.engine.ChessMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color
import com.archon.chess.engine.PieceType
import com.archon.chess.engine.STARTPOS_FEN
import kotlin.math.max

enum class PlayMode(val label: String) {
    BOTS("Bots"),
    ENGINE("Engine"),
    PASS_AND_PLAY("Pass & Play")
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
    BULLET_1_0("1+0", "Bullet", 60, 0),
    BULLET_2_1("2+1", "Bullet", 120, 1),
    BLITZ_3_0("3+0", "Blitz", 180, 0),
    BLITZ_3_2("3+2", "Blitz", 180, 2),
    BLITZ_5_0("5+0", "Blitz", 300, 0),
    BLITZ_5_3("5+3", "Blitz", 300, 3),
    RAPID_10_0("10+0", "Rapid", 600, 0),
    RAPID_10_5("10+5", "Rapid", 600, 5),
    RAPID_15_10("15+10", "Rapid", 900, 10),
    UNLIMITED("No Clock", "Unlimited", 0, 0);

    val initialMs: Long get() = initialSeconds * 1000L
    val incMs: Long get() = incSeconds * 1000L
}

data class BotPreset(
    val id: String,
    val name: String,
    val playstyleTag: String,
    val quote: String,
    val elo: Int,
    val accentHex: Long,
    val limitStrength: Boolean = true,
    val openingLine: String = "Let's enjoy a clean game of chess!",
    val captureLine: String = "Aha, I'll happily take that piece.",
    val lostPieceLine: String = "Ouch! Nice catch.",
    val checkLine: String = "Check! Watch your king.",
    val winLine: String = "GG! Want a rematch?",
    val loseLine: String = "Well played! You got me.",
    val drawLine: String = "Hard-fought draw!"
)

val BOT_PRESETS = listOf(
    BotPreset(
        id = "milo",
        name = "Milo",
        playstyleTag = "Casual",
        quote = "Learning the ropes — let's have fun!",
        elo = 600,
        accentHex = 0xFF2DD4BF,
        openingLine = "Ooh, classic opening! I'm still warming up.",
        captureLine = "Wait, was that free? Mine now!",
        lostPieceLine = "Whoa, I didn't see that hanging!",
        checkLine = "Beep boop — Check!",
        winLine = "Whoa I won?! Good game, friend!",
        loseLine = "Haha nice! Teach me that move next time.",
        drawLine = "A tie! We both played great!"
    ),
    BotPreset(
        id = "maya",
        name = "Maya",
        playstyleTag = "Club",
        quote = "Develop pieces, castle early, strike center.",
        elo = 1200,
        accentHex = 0xFF34D399,
        openingLine = "Solid fundamentals win club tournaments.",
        captureLine = "Always double-check defended squares!",
        lostPieceLine = "Respect — I overlooked that tactic.",
        checkLine = "Check! Time to test your king safety.",
        winLine = "Good match! Review the turning point together.",
        loseLine = "Sharp play! You earned that victory.",
        drawLine = "Balanced game — fair handshake."
    ),
    BotPreset(
        id = "vikram",
        name = "Vikram",
        playstyleTag = "Tactician",
        quote = "If there is a fork, I will find it.",
        elo = 1600,
        accentHex = 0xFF38BDF8,
        openingLine = "Keep your pieces loose — fireworks ahead!",
        captureLine = "Tactical shot landed. Count the tempo!",
        lostPieceLine = "Whoa! Clever counter-tactic.",
        checkLine = "Check! One slip and it's forced mate.",
        winLine = "Calculated to the end! Rematch?",
        loseLine = "Brutal tactics! Well deserved.",
        drawLine = "Both sides dodged the traps!"
    ),
    BotPreset(
        id = "elena",
        name = "Elena",
        playstyleTag = "Master",
        quote = "Quiet moves create unstoppable pressure.",
        elo = 2100,
        accentHex = 0xFFA78BFA,
        openingLine = "Show me your plan for the weak squares.",
        captureLine = "Small concessions add up to a winning edge.",
        lostPieceLine = "Well found. The position stays tense.",
        checkLine = "Check. Your king lacks shelter.",
        winLine = "Technique decides the endgame. GG.",
        loseLine = "Masterful play — I tip my crown.",
        drawLine = "A textbook theoretical draw."
    ),
    BotPreset(
        id = "kael",
        name = "Kael",
        playstyleTag = "Grandmaster",
        quote = "Every tempo has a price.",
        elo = 2500,
        accentHex = 0xFFEF4444,
        openingLine = "Precision only. Let's test your prep.",
        captureLine = "That concession is fatal.",
        lostPieceLine = "Unexpected resource. Impressive.",
        checkLine = "Check. Your defense is crumbling.",
        winLine = "Engine precision seals the point.",
        loseLine = "Exceptional game. You outplayed a GM.",
        drawLine = "Impenetrable defense. Respect."
    ),
    BotPreset(
        id = "archon",
        name = "ARCHON",
        playstyleTag = "Full NNUE",
        quote = "Unchained ARM NEON neural search.",
        elo = 2800,
        accentHex = 0xFFF5C451,
        limitStrength = false,
        openingLine = "NNUE evaluation online. Zero mercy.",
        captureLine = "Evaluation delta decisive.",
        lostPieceLine = "Interesting sacrifice. Calculating.",
        checkLine = "Check. Survival window narrowing.",
        winLine = "Checkmate achieved. Run Game Review.",
        loseLine = "Impressive upset — save to archon.exp!",
        drawLine = "Equilibrium holds. Well played."
    )
)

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
    val startFen: String = STARTPOS_FEN,
    val initialMovesUci: List<String> = emptyList(),
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val playerColor: Color = Color.WHITE,
    val sidePreference: SidePreference = SidePreference.WHITE,
    val activeBot: BotPreset = BOT_PRESETS[1],
    val customElo: Int = 1800,
    val selectedOpeningId: String = "std",
    val customFenInput: String = "",
    val showLiveEvalBar: Boolean = false,
    val liveEvalWhite: com.archon.chess.engine.EvalScore = com.archon.chess.engine.EvalScore(0),
    val timeControl: TimeControlPreset = TimeControlPreset.RAPID_10_0,
    val orientationMode: OrientationMode = OrientationMode.FACE_TO_FACE,
    val whitePlayerName: String = "White",
    val blackPlayerName: String = "Black",
    val whiteTimeMs: Long = 600_000L,
    val blackTimeMs: Long = 600_000L,
    val paused: Boolean = false,
    val gameActive: Boolean = false,
    val engineThinking: Boolean = false,
    val statusText: String = "Pick an opponent and start playing",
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

data class CapturedSummary(
    val whiteCaptured: List<PieceType>, // Black pieces captured by White
    val blackCaptured: List<PieceType>, // White pieces captured by Black
    val whiteMaterialDiff: Int          // Positive = White up in pawns/points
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
 * Pure, deterministic state machine for Bots, Engine, and Pass & Play.
 * Shared by [ArchonViewModel] and JVM JUnit tests.
 */
object PlaySessionLogic {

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
        } else {
            state.flipped
        }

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
            else -> "${if (state.mode == PlayMode.BOTS) state.activeBot.name else "ARCHON"} is thinking..."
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
        return PlayMoveOutcome(
            state = updated,
            accepted = true,
            shouldTriggerEngine = triggerEngine,
            move = canonical,
            san = san,
            givesCheck = check
        )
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

        return PlayMoveOutcome(
            state = updated,
            accepted = true,
            shouldTriggerEngine = false,
            move = engineMove,
            san = san,
            givesCheck = check
        )
    }

    fun tickClock(state: PlayState, deltaMs: Long): PlayState {
        if (!state.gameActive || state.paused || state.timeControl == TimeControlPreset.UNLIMITED || state.gameResult != null) {
            return state
        }
        val d = max(0L, deltaMs)
        return if (state.position.sideToMove == Color.WHITE) {
            val left = (state.whiteTimeMs - d).coerceAtLeast(0L)
            if (left == 0L) {
                val winnerName = if (state.mode == PlayMode.PASS_AND_PLAY) state.blackPlayerName else if (state.playerColor == Color.BLACK) "You" else state.activeBot.name
                state.copy(
                    whiteTimeMs = 0L,
                    gameActive = false,
                    engineThinking = false,
                    gameResult = "0-1",
                    resultReason = "Time out — $winnerName win${if (winnerName == "You") "" else "s"} on time!",
                    showResultModal = true,
                    statusText = "Flag! Black wins"
                )
            } else state.copy(whiteTimeMs = left)
        } else {
            val left = (state.blackTimeMs - d).coerceAtLeast(0L)
            if (left == 0L) {
                val winnerName = if (state.mode == PlayMode.PASS_AND_PLAY) state.whitePlayerName else if (state.playerColor == Color.WHITE) "You" else state.activeBot.name
                state.copy(
                    blackTimeMs = 0L,
                    gameActive = false,
                    engineThinking = false,
                    gameResult = "1-0",
                    resultReason = "Time out — $winnerName win${if (winnerName == "You") "" else "s"} on time!",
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
                        "Checkmate — ${if (winner == Color.WHITE) state.whitePlayerName else state.blackPlayerName} wins!"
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
            val missingBlack = (startCounts[pt]!! - (bCount[pt] ?: 0)).coerceAtLeast(0)
            val missingWhite = (startCounts[pt]!! - (wCount[pt] ?: 0)).coerceAtLeast(0)
            repeat(missingBlack) { whiteCaptured.add(pt) }
            repeat(missingWhite) { blackCaptured.add(pt) }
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
            val totalTenths = clamped / 100L
            val secs = totalTenths / 10L
            val tenths = totalTenths % 10L
            return "%d.%d".format(secs, tenths)
        }
        val totalSec = (clamped + 999L) / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return "%d:%02d".format(mins, secs)
    }
}
