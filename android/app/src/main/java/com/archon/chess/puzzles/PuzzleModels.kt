package com.archon.chess.puzzles

import androidx.compose.runtime.Immutable
import com.archon.chess.engine.ChessPosition

enum class PuzzleSource(val label: String) {
    OFFLINE("Offline"),
    LICHESS_DAILY("Lichess Daily"),
    CHESS_COM_DAILY("Chess.com Daily"),
    CHESS_COM_RANDOM("Chess.com Random"),
    MISTAKE_DRILL("Your Mistake")
}

enum class PuzzleMode(val label: String) {
    RATED("Rated"),
    RUSH("Rush"),
    DAILY("Daily"),
    MISTAKES("Mistakes")
}

enum class RushVariant(val label: String, val durationSec: Int, val maxStrikes: Int) {
    BLITZ_3MIN("3-Min Blitz", 180, 3),
    SURVIVAL_3("Survival (3 Strikes)", 0, 3)
}

@Immutable
data class PuzzleItem(
    val id: String,
    val title: String,
    val fen: String,
    val solutionUci: List<String>,
    val rating: Int,
    val themes: List<String>,
    val explanation: String,
    val source: PuzzleSource = PuzzleSource.OFFLINE,
    val dateKey: String = ""
) {
    val sideToMoveIsWhite: Boolean
        get() = fen.split(' ').getOrNull(1) != "b"
}

@Immutable
data class PuzzleRushState(
    val active: Boolean = false,
    val finished: Boolean = false,
    val variant: RushVariant = RushVariant.BLITZ_3MIN,
    val score: Int = 0,
    val strikes: Int = 0,
    val remainingSec: Int = 180,
    val solvedIds: List<String> = emptyList(),
    val missedIds: List<String> = emptyList()
)

@Immutable
data class PuzzleUiState(
    val mode: PuzzleMode = PuzzleMode.RATED,
    val activePuzzle: PuzzleItem? = null,
    val position: ChessPosition = ChessPosition.startpos(),
    val stepIndex: Int = 0,
    val movesUci: List<String> = emptyList(),
    val selectedTheme: String = "All",
    val hintLevel: Int = 0, // 0 = none, 1 = piece highlight, 2 = full arrow
    val solved: Boolean = false,
    val failedAttempt: Boolean = false,
    val streak: Int = 0,
    val feedback: String = "Find the winning move.",
    val rush: PuzzleRushState = PuzzleRushState(),
    val lichessDaily: PuzzleItem? = null,
    val chessComDaily: PuzzleItem? = null,
    val dailyLoading: Boolean = false,
    val dailyError: String? = null
)
