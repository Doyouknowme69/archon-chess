package com.archon.chess.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.engine.Squares
import com.archon.chess.puzzles.OfflinePuzzleRepository
import com.archon.chess.puzzles.PuzzleItem
import com.archon.chess.puzzles.PuzzleMode
import com.archon.chess.puzzles.RushVariant
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun PuzzlesScreen(vm: ArchonViewModel) {
    val st by vm.puzzleState.collectAsState()
    val settings by vm.settings.collectAsState()
    val mistakes by vm.userMistakes.collectAsState()
    val active = st.activePuzzle

    val hintStepUci = active?.solutionUci?.getOrNull(st.stepIndex)
    val hintFrom = if (st.hintLevel >= 1 && hintStepUci != null && hintStepUci.length >= 4) {
        Squares.parse(hintStepUci.substring(0, 2))
    } else Squares.NONE
    val hintTo = if (st.hintLevel >= 2 && hintStepUci != null && hintStepUci.length >= 4) {
        Squares.parse(hintStepUci.substring(2, 4))
    } else Squares.NONE
    val hintArrows = remember(hintFrom, hintTo) {
        if (hintFrom != Squares.NONE && hintTo != Squares.NONE) {
            listOf(BoardArrow(hintFrom, hintTo, Color(0xCCE6B85C), 0.16f))
        } else emptyList()
    }

    val playerIsWhite = active?.sideToMoveIsWhite ?: true
    val interactive = active != null && !st.solved && (!st.rush.finished) && (st.mode != PuzzleMode.RUSH || st.rush.active)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Editorial header + Puzzle Elo / Streak pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Puzzles", style = MaterialTheme.typography.headlineSmall)
                Text("54 offline • Lichess & Chess.com live", style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Elo ${settings.puzzleElo}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ArchonColors.Gold)
                Text("Streak ${st.streak}", fontSize = 11.sp, color = ArchonColors.Emerald)
            }
        }

        // 4-Mode Segmented Selector: Rated | Rush | Daily | Mistakes
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(ArchonColors.Surface)
                .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PuzzleMode.entries.forEach { mode ->
                val sel = st.mode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) ArchonColors.Gold.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { vm.selectPuzzleMode(mode) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        mode.label,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (sel) ArchonColors.Gold else ArchonColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Mode-specific controls above the board
        when (st.mode) {
            PuzzleMode.RATED -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(OfflinePuzzleRepository.themes) { theme ->
                        FilterChip(
                            selected = st.selectedTheme == theme,
                            onClick = { vm.setPuzzleTheme(theme) },
                            label = { Text(theme, fontSize = 11.sp) }
                        )
                    }
                }
            }
            PuzzleMode.RUSH -> {
                GlassCard(
                    accentBorder = if (st.rush.active) ArchonColors.Emerald.copy(alpha = 0.45f) else ArchonColors.SurfaceBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                RushVariant.entries.forEach { v ->
                                    FilterChip(
                                        selected = st.rush.variant == v,
                                        onClick = { vm.startPuzzleRush(v) },
                                        label = { Text(v.label, fontSize = 11.sp) }
                                    )
                                }
                            }
                            Text(
                                "Best ${if (st.rush.variant == RushVariant.BLITZ_3MIN) settings.puzzleRushBlitzBest else settings.puzzleRushSurvivalBest}",
                                fontSize = 11.sp,
                                color = ArchonColors.Gold,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (st.rush.active || st.rush.finished) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Score ${st.rush.score}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ArchonColors.Emerald
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    repeat(st.rush.variant.maxStrikes) { i ->
                                        val alive = i < (st.rush.variant.maxStrikes - st.rush.strikes)
                                        Icon(
                                            if (alive) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            null,
                                            tint = if (alive) ArchonColors.Danger else ArchonColors.TextMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (st.rush.variant.durationSec > 0) {
                                    val m = st.rush.remainingSec / 60
                                    val s = st.rush.remainingSec % 60
                                    Text(
                                        "%d:%02d".format(m, s),
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = if (st.rush.remainingSec <= 20) ArchonColors.Danger else ArchonColors.TextPrimary
                                    )
                                }
                            }
                            if (st.rush.variant.durationSec > 0) {
                                LinearProgressIndicator(
                                    progress = { st.rush.remainingSec.toFloat() / st.rush.variant.durationSec.toFloat() },
                                    color = if (st.rush.remainingSec <= 20) ArchonColors.Danger else ArchonColors.Emerald,
                                    trackColor = ArchonColors.SurfaceElevated,
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                                )
                            }
                        } else {
                            Button(
                                onClick = { vm.startPuzzleRush(st.rush.variant) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                            ) {
                                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Start ${st.rush.variant.label}", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            PuzzleMode.DAILY -> {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DailySourceTile(
                        title = "Lichess Daily",
                        item = st.lichessDaily,
                        selected = active?.id == st.lichessDaily?.id && active != null,
                        onClick = { st.lichessDaily?.let { vm.loadPuzzle(it, PuzzleMode.DAILY) } },
                        modifier = Modifier.weight(1f)
                    )
                    DailySourceTile(
                        title = "Chess.com Daily",
                        item = st.chessComDaily,
                        selected = active?.id == st.chessComDaily?.id && active != null,
                        onClick = { st.chessComDaily?.let { vm.loadPuzzle(it, PuzzleMode.DAILY) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::refreshDailyPuzzles, enabled = !st.dailyLoading, modifier = Modifier.weight(1f)) {
                        if (st.dailyLoading) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Refresh Daily", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = vm::fetchRandomChessComPuzzle, enabled = !st.dailyLoading, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Random Online", fontSize = 12.sp)
                    }
                }
                st.dailyError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Gold)
                }
            }
            PuzzleMode.MISTAKES -> {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Your Mistake Drills (${mistakes.size})", style = MaterialTheme.typography.titleSmall)
                            Text("Generated automatically from synced Lichess/Chess.com blunders.", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { vm.selectTab(AppTab.MISTAKES) }) {
                            Text("Full Hub", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Active Puzzle Board
        if (active != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(active.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${active.source.label} • ${active.rating} • ${active.themes.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArchonColors.Gold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (playerIsWhite) Color(0xFFE5E7EB) else Color(0xFF1F242E))
                        .border(1.dp, ArchonColors.SurfaceBorderStrong, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (playerIsWhite) "White to move" else "Black to move",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (playerIsWhite) Color(0xFF111318) else ArchonColors.TextPrimary
                    )
                }
            }

            ChessBoardCanvas(
                position = st.position,
                boardTheme = settings.boardTheme,
                flipped = !playerIsWhite,
                showCoordinates = settings.showCoordinates,
                interactive = interactive,
                hapticsEnabled = settings.hapticsEnabled,
                lastMoveUci = st.movesUci.lastOrNull(),
                hintFromSq = if (st.hintLevel == 1) hintFrom else Squares.NONE,
                hintToSq = if (st.hintLevel >= 2) hintTo else Squares.NONE,
                engineArrows = hintArrows,
                onMoveAttempt = vm::onPuzzleUserMove,
                modifier = Modifier.fillMaxWidth()
            )

            // Coach Feedback / Rush Summary Card
            GlassCard(
                accentBorder = when {
                    st.solved -> ArchonColors.Emerald.copy(alpha = 0.55f)
                    st.failedAttempt -> ArchonColors.Danger.copy(alpha = 0.45f)
                    else -> ArchonColors.SurfaceBorder
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st.solved) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = ArchonColors.Emerald, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = ArchonColors.Gold, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            if (st.rush.finished) "Rush Complete — ${st.rush.score} Solved!" else st.feedback,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st.mode != PuzzleMode.RUSH) {
                            OutlinedButton(
                                onClick = vm::advancePuzzleHint,
                                enabled = !st.solved,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Lightbulb, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    when (st.hintLevel) {
                                        0 -> "Hint"
                                        1 -> "Show Arrow"
                                        else -> "Arrow Shown"
                                    },
                                    fontSize = 12.sp
                                )
                            }
                            Button(
                                onClick = vm::nextPuzzle,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                            ) {
                                Icon(Icons.Rounded.SkipNext, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Next Puzzle", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (st.rush.finished) {
                            Button(
                                onClick = { vm.startPuzzleRush(st.rush.variant) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Play Again", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(st.feedback, style = MaterialTheme.typography.bodyMedium)
                    if (st.mode == PuzzleMode.MISTAKES) {
                        Button(onClick = { vm.selectTab(AppTab.BRAIN) }) {
                            Text("Sync Lichess / Chess.com Games")
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun DailySourceTile(
    title: String,
    item: PuzzleItem?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ArchonColors.Gold.copy(alpha = 0.14f) else ArchonColors.Surface)
            .border(1.dp, if (selected) ArchonColors.Gold.copy(alpha = 0.6f) else ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
            .clickable(enabled = item != null, onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextPrimary, maxLines = 1)
        Text(
            if (item != null) "Cached • ${item.rating}" else "Tap Refresh",
            fontSize = 10.5.sp,
            color = if (item != null) ArchonColors.Emerald else ArchonColors.TextMuted
        )
    }
}
