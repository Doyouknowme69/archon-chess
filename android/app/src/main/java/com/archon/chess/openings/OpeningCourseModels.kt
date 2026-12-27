package com.archon.chess.openings

import androidx.compose.runtime.Immutable
import com.archon.chess.analysis.EcoCategory
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.Color

enum class OpeningCategory(val label: String, val pluralLabel: String) {
    OPENING("Opening", "Openings"),
    GAMBIT("Gambit", "Gambits"),
    TRAP("Trap", "Traps")
}

enum class OpeningFilterOption(val label: String) {
    ALL("All"),
    OPENINGS("Openings"),
    GAMBITS("Gambits"),
    TRAPS("Traps"),
    VIRAL("Viral")
}

enum class OpeningBrowseTab(val label: String) {
    CURATED("Curated (78)"),
    ENCYCLOPEDIA("Encyclopedia (3,865)")
}

@Immutable
data class OpeningStep(
    val uci: String,
    val note: String
)

@Immutable
data class OpeningLine(
    val id: String,
    val title: String,
    val summary: String,
    val steps: List<OpeningStep>,
    val plan: String = ""
)

@Immutable
data class EcoBranchOption(
    val uci: String,
    val san: String,
    val label: String,
    val eco: String,
    val lineCount: Int,
    val movesUci: List<String>
)

@Immutable
data class OpeningCourse(
    val id: String,
    val title: String,
    val eco: String,
    val side: Color,
    val category: OpeningCategory,
    val difficulty: String,
    val tagline: String,
    val accentHex: Long,
    val lines: List<OpeningLine>,
    val isViral: Boolean = false
)

enum class OpeningMode(val label: String) {
    LEARN("Learn"),
    PRACTICE("Practice")
}

enum class PracticeStyle(val label: String) {
    STRICT_DRILL("Strict Drill"),
    LIVE_SPARRING("Live Sparring")
}

enum class PracticeRatingPreset(val label: String, val elo: Int) {
    BEGINNER("600–1000", 800),
    CLUB("1100–1500", 1300),
    ADVANCED("1600–2000", 1800),
    MASTER("2100–2600", 2350)
}

@Immutable
data class OpeningTrainerState(
    val activeCourse: OpeningCourse? = null,
    val activeLine: OpeningLine? = null,
    val mode: OpeningMode = OpeningMode.LEARN,
    val practiceStyle: PracticeStyle = PracticeStyle.STRICT_DRILL,
    val practiceElo: Int = 1300,
    val sparringStarted: Boolean = false,
    val engineThinking: Boolean = false,
    val position: ChessPosition = ChessPosition.startpos(),
    val movesUci: List<String> = emptyList(),
    val movesSan: List<String> = emptyList(),
    val stepIndex: Int = 0,
    val attempts: Int = 0,
    val correctAttempts: Int = 0,
    val streak: Int = 0,
    val showHint: Boolean = false,
    val lineCompleted: Boolean = false,
    val quizAllBranches: Boolean = false,
    val ecoNextBranches: List<EcoBranchOption> = emptyList(),
    val feedback: String = "Select an opening course to begin.",
    val browseTab: OpeningBrowseTab = OpeningBrowseTab.CURATED,
    val selectedSide: Color = Color.WHITE,
    val selectedCategory: OpeningCategory? = null,
    val selectedFilter: OpeningFilterOption = OpeningFilterOption.ALL,
    val searchQuery: String = "",
    val ecoVolumeFilter: Char? = null,
    val ecoSideFilter: Color? = null,
    val ecoCategoryFilter: EcoCategory? = null
) {
    val accuracyPct: Int
        get() = if (attempts == 0) 100 else ((correctAttempts * 100) / attempts)
}
