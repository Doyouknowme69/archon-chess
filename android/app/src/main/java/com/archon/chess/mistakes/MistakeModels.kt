package com.archon.chess.mistakes

import androidx.compose.runtime.Immutable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TimeTroubleTag(val label: String) {
    NORMAL("Normal"),
    TIME_TROUBLE("Time Trouble <30s"),
    PANIC("Panic <10s")
}

enum class MistakeFilter(val label: String) {
    ALL("All"),
    TIME_TROUBLE("Time Trouble"),
    OPENING("Opening"),
    MIDDLEGAME("Middlegame"),
    ENDGAME("Endgame"),
    CHESS_COM("Chess.com"),
    LICHESS("Lichess")
}

@Immutable
data class UserMistakeRecord(
    val id: Long = 0L,
    val gameKey: String,
    val platform: String,
    val opponent: String,
    val timeClass: String,
    val playedAtMs: Long,
    val remainingClockSec: Int?,
    val timeTroubleTag: TimeTroubleTag,
    val phase: String,
    val eco: String,
    val openingName: String,
    val motif: String,
    val fenBefore: String,
    val playedUci: String,
    val playedSan: String,
    val bestUci: String,
    val bestSan: String,
    val cpDrop: Int,
    val solved: Boolean = false
)

@Immutable
data class MistakeInsights(
    val totalCount: Int,
    val headline: String,
    val subline: String,
    val timeTroubleCount: Int,
    val topPhase: String,
    val topTimeClass: String
)

object MistakeTimeFormatter {
    private val DATE_TIME_FMT = DateTimeFormatter.ofPattern("d MMM • h:mm a z", Locale.ENGLISH)

    /**
     * Converts a UTC epoch millisecond timestamp into the device's local timezone
     * (e.g., `27 Dec • 7:24 PM IST`).
     */
    fun formatLocalDateTime(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (epochMs <= 0L) return "Date unavailable"
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).format(DATE_TIME_FMT)
    }

    /**
     * Parses PGN `[%clk H:MM:SS]` or `M:SS.d` strings into integer seconds.
     */
    fun parseClockSeconds(clockText: String?): Int? {
        if (clockText.isNullOrBlank()) return null
        val cleaned = clockText.trim()
        val parts = cleaned.split(':')
        return try {
            when (parts.size) {
                3 -> {
                    val h = parts[0].toInt()
                    val m = parts[1].toInt()
                    val s = parts[2].toDouble().toInt()
                    (h * 3600 + m * 60 + s).coerceAtLeast(0)
                }
                2 -> {
                    val m = parts[0].toInt()
                    val s = parts[1].toDouble().toInt()
                    (m * 60 + s).coerceAtLeast(0)
                }
                1 -> parts[0].toDouble().toInt().coerceAtLeast(0)
                else -> null
            }
        } catch (_: NumberFormatException) {
            null
        }
    }

    fun classifyTimeTrouble(remainingClockSec: Int?): TimeTroubleTag = when {
        remainingClockSec == null -> TimeTroubleTag.NORMAL
        remainingClockSec < 10 -> TimeTroubleTag.PANIC
        remainingClockSec < 30 -> TimeTroubleTag.TIME_TROUBLE
        else -> TimeTroubleTag.NORMAL
    }

    fun inferTimeClass(headers: Map<String, String>): String {
        val tc = headers["TimeControl"]?.trim().orEmpty()
        val event = headers["Event"]?.lowercase(Locale.ENGLISH).orEmpty()
        if ("bullet" in event) return "Bullet"
        if ("blitz" in event) return "Blitz"
        if ("rapid" in event) return "Rapid"
        if ("classical" in event) return "Classical"
        if ("daily" in event || "correspondence" in event) return "Daily"
        val base = tc.substringBefore('+').toIntOrNull() ?: return "Rapid"
        val inc = tc.substringAfter('+', "0").toIntOrNull() ?: 0
        val estimated = base + inc * 40
        return when {
            estimated < 180 -> "Bullet"
            estimated < 600 -> "Blitz"
            estimated < 1800 -> "Rapid"
            else -> "Classical"
        }
    }

    fun filterMistakes(
        all: List<UserMistakeRecord>,
        filter: MistakeFilter
    ): List<UserMistakeRecord> = when (filter) {
        MistakeFilter.ALL -> all
        MistakeFilter.TIME_TROUBLE -> all.filter { it.timeTroubleTag != TimeTroubleTag.NORMAL }
        MistakeFilter.OPENING -> all.filter { it.phase.equals("Opening", ignoreCase = true) }
        MistakeFilter.MIDDLEGAME -> all.filter { it.phase.equals("Middlegame", ignoreCase = true) }
        MistakeFilter.ENDGAME -> all.filter { it.phase.equals("Endgame", ignoreCase = true) }
        MistakeFilter.CHESS_COM -> all.filter { it.platform.equals("Chess.com", ignoreCase = true) }
        MistakeFilter.LICHESS -> all.filter { it.platform.equals("Lichess", ignoreCase = true) }
    }

    fun summarizeInsights(mistakes: List<UserMistakeRecord>): MistakeInsights {
        if (mistakes.isEmpty()) {
            return MistakeInsights(
                totalCount = 0,
                headline = "No mistakes synced yet",
                subline = "Sync your Lichess or Chess.com games to spot patterns and drill blunders.",
                timeTroubleCount = 0,
                topPhase = "-",
                topTimeClass = "-"
            )
        }
        val timeTroubleCount = mistakes.count { it.timeTroubleTag != TimeTroubleTag.NORMAL }
        val topPhase = mistakes.groupingBy { it.phase }.eachCount().maxByOrNull { it.value }?.key ?: "Middlegame"
        val topTimeClass = mistakes.groupingBy { it.timeClass }.eachCount().maxByOrNull { it.value }?.key ?: "Blitz"
        val topMotif = mistakes.mapNotNull { it.motif.takeIf { m -> m.isNotBlank() } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val pctTrouble = (timeTroubleCount * 100) / mistakes.size

        val headline = if (pctTrouble >= 40) {
            "Most blunders occur in $topTimeClass under 30s"
        } else {
            "Most mistakes happen in the $topPhase ($topTimeClass)"
        }
        val subline = buildString {
            append("${mistakes.size} mistakes logged • $timeTroubleCount under clock pressure ($pctTrouble%)")
            if (!topMotif.isNullOrBlank()) append(" • Top motif: $topMotif")
        }
        return MistakeInsights(
            totalCount = mistakes.size,
            headline = headline,
            subline = subline,
            timeTroubleCount = timeTroubleCount,
            topPhase = topPhase,
            topTimeClass = topTimeClass
        )
    }
}
