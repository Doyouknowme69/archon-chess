package com.archon.chess.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.analysis.GameReviewReport
import com.archon.chess.analysis.MoveClass
import com.archon.chess.analysis.ReviewDepthMode
import com.archon.chess.analysis.ReviewedMove
import com.archon.chess.engine.ChessPosition
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.Squares
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.EvalBar
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.board.InteractiveEvalGraph
import com.archon.chess.ui.board.SquareBadge
import com.archon.chess.ui.theme.ArchonColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GameReviewScreen(vm: ArchonViewModel) {
    val state by vm.reviewState.collectAsState()
    val progress by vm.reviewProgress.collectAsState()
    val settings by vm.settings.collectAsState()
    val showImport by vm.showReviewImport.collectAsState()
    val report = state.report

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (progress.running) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Analyzing Game (${state.reviewDepthMode.label})…", style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(progress.statusText, style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = vm::cancelReview) { Text("Cancel") }
                    }
                }
            }
            return@Column
        }

        if (report == null || showImport) {
            if (report != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Back to Active Review", style = MaterialTheme.typography.titleSmall, color = ArchonColors.Emerald)
                    IconButton(onClick = { vm.toggleReviewImport(false) }) {
                        Icon(Icons.Rounded.Close, "Close Import", tint = ArchonColors.TextPrimary)
                    }
                }
            }
            // Fast / Deep Review depth toggle
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Engine Depth:", style = MaterialTheme.typography.labelSmall)
                ReviewDepthMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.reviewDepthMode == mode,
                        onClick = { vm.setReviewDepthMode(mode) },
                        label = { Text(mode.label, fontSize = 11.5.sp) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.selectTab(AppTab.MISTAKES) }, modifier = Modifier.weight(1f)) {
                    Text("Your Mistakes", fontSize = 12.sp)
                }
                OutlinedButton(onClick = { vm.selectTab(AppTab.BRAIN) }, modifier = Modifier.weight(1f)) {
                    Text("Auto-Learner", fontSize = 12.sp)
                }
            }
            PasteImportPanel(vm = vm, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            return@Column
        }

        // Opening header + Fast/Deep re-run + Import button
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(report.game.summaryTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val ecoLabel = report.opening?.let { "${it.eco} • ${it.name}" } ?: "Opening"
                val evalSource = if (report.usedServerEvals) " • Cloud Evals" else " • ${report.depthMode.label}"
                Text(ecoLabel + evalSource, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { vm.toggleReviewImport(true) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Import", fontSize = 11.sp)
            }
        }

        // Crisp White & Black Accuracy Summary Strip
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccuracyMiniCard("White", report.whiteAccuracy, report.whiteEstimatedElo, isLight = true, modifier = Modifier.weight(1f))
            AccuracyMiniCard("Black", report.blackAccuracy, report.blackEstimatedElo, isLight = false, modifier = Modifier.weight(1f))
        }

        // Board + Animated Eval Bar
        val activeReviewed = if (state.currentPly in 1..report.reviewedMoves.size) report.reviewedMoves[state.currentPly - 1] else null
        val displayPos = when {
            state.previewActive && state.previewPosition != null -> state.previewPosition!!
            state.drillActive -> ChessPosition.fromFen(report.retryQueue.getOrNull(state.drillIndex)?.fenBefore ?: report.game.startFen) ?: ChessPosition.startpos()
            activeReviewed != null -> ChessPosition.fromFen(activeReviewed.fenAfter) ?: ChessPosition.startpos()
            else -> ChessPosition.fromFen(report.game.startFen) ?: ChessPosition.startpos()
        }
        val evalPt = report.evalGraph.getOrNull(state.currentPly) ?: report.evalGraph.firstOrNull()
        val lastUci = if (!state.drillActive && !state.previewActive) activeReviewed?.uci else null
        val badge = if (!state.drillActive && !state.previewActive && activeReviewed != null && activeReviewed.uci.length >= 4) {
            val dest = Squares.parse(activeReviewed.uci.substring(2, 4))
            SquareBadge(dest, activeReviewed.moveClass)
        } else null
        val engineArrows = buildList {
            if (!state.drillActive && activeReviewed != null && activeReviewed.bestMoveUci.length >= 4 && activeReviewed.bestMoveUci != activeReviewed.uci) {
                val f = Squares.parse(activeReviewed.bestMoveUci.substring(0, 2))
                val t = Squares.parse(activeReviewed.bestMoveUci.substring(2, 4))
                if (f != Squares.NONE && t != Squares.NONE) {
                    add(BoardArrow(f, t, Color(0xCC38C985), 0.15f))
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val boardSize = (maxWidth - 36.dp).coerceAtLeast(180.dp)
            Row(
                modifier = Modifier.fillMaxWidth().height(boardSize),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EvalBar(
                    whiteEp = evalPt?.whiteEp ?: 0.5,
                    labelScore = evalPt?.whiteEval ?: EvalScore(0),
                    flipped = state.flipped
                )
                ChessBoardCanvas(
                    position = displayPos,
                    boardTheme = settings.boardTheme,
                    flipped = state.flipped,
                    showCoordinates = settings.showCoordinates,
                    interactive = state.drillActive,
                    arrowDrawMode = state.arrowMode,
                    hapticsEnabled = settings.hapticsEnabled,
                    lastMoveUci = lastUci,
                    engineArrows = engineArrows,
                    userArrows = state.userArrows,
                    badge = badge,
                    onMoveAttempt = { mv -> if (state.drillActive) vm.submitDrillMove(mv) },
                    onToggleUserArrow = vm::toggleReviewUserArrow,
                    modifier = Modifier.size(boardSize)
                )
            }
        }

        // Playback Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.reviewJumpToPly(0) }) { Icon(Icons.Rounded.FastRewind, "Start", tint = ArchonColors.TextPrimary) }
            IconButton(onClick = { vm.reviewStep(-1) }) { Icon(Icons.Rounded.SkipPrevious, "Prev", tint = ArchonColors.TextPrimary) }
            IconButton(onClick = { vm.reviewStep(1) }) { Icon(Icons.Rounded.SkipNext, "Next", tint = ArchonColors.TextPrimary) }
            IconButton(onClick = { vm.reviewJumpToPly(report.reviewedMoves.size) }) { Icon(Icons.Rounded.FastForward, "End", tint = ArchonColors.TextPrimary) }
            IconButton(onClick = vm::toggleReviewFlip) { Icon(Icons.Rounded.SwapVert, "Flip", tint = ArchonColors.TextSecondary) }
            IconButton(onClick = vm::toggleReviewGraph) {
                Icon(Icons.Rounded.BarChart, "Graph", tint = if (state.showEvalGraph) ArchonColors.Gold else ArchonColors.TextMuted)
            }
            IconButton(onClick = vm::toggleReviewArrowMode) {
                Icon(Icons.Rounded.Draw, "Arrows", tint = if (state.arrowMode) ArchonColors.Emerald else ArchonColors.TextMuted)
            }
        }

        // Key Moments quick-jump chips
        if (report.keyMoments.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Key Moments", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(report.keyMoments, key = { "km_${it.ply}" }) { km ->
                        val isMate = km.evalAfterWhite.isMate && km.evalAfterWhite.mateInMoves == 0
                        val badgeColor = Color(km.moveClass.colorHex)
                        val moveNo = (km.ply + 1) / 2
                        val dot = if (km.ply % 2 == 1) "." else "..."
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .border(1.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .clickable { vm.reviewJumpToPly(km.ply) }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(if (isMate) "#" else km.moveClass.glyph, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                            Text("$moveNo$dot${km.san}", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = ArchonColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // Horizontal Scrollable Move Strip with colored badges
        val listState = rememberLazyListState()
        LaunchedEffect(state.currentPly) {
            if (state.currentPly > 0) listState.animateScrollToItem((state.currentPly - 1).coerceAtLeast(0))
        }
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(report.reviewedMoves) { idx, rm ->
                val selected = (state.currentPly == idx + 1)
                val bg = if (selected) ArchonColors.Gold.copy(alpha = 0.22f) else ArchonColors.Surface
                val label = if (idx % 2 == 0) "${idx / 2 + 1}.${rm.san}" else rm.san
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(1.dp, if (selected) ArchonColors.Gold else ArchonColors.SurfaceBorder, RoundedCornerShape(8.dp))
                        .clickable { vm.reviewJumpToPly(idx + 1) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.size(8.dp).background(Color(rm.moveClass.colorHex), CircleShape))
                    Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = ArchonColors.TextPrimary)
                }
            }
        }

        // Toggleable Interactive Eval Graph
        if (state.showEvalGraph) {
            InteractiveEvalGraph(
                points = report.evalGraph,
                currentPly = state.currentPly,
                onSelectPly = vm::reviewJumpToPly
            )
        }

        // Swipeable Coach Card / Report Card Pager
        val pagerState = rememberPagerState(pageCount = { 2 })
        HorizontalPager(state = pagerState, pageSpacing = 10.dp) { page ->
            if (page == 0) {
                CoachCard(
                    activeMove = activeReviewed,
                    drillFeedback = state.drillFeedback,
                    previewActive = state.previewActive,
                    retryCount = report.retryQueue.size,
                    onShowBestLine = { if (state.previewActive) vm.stopBestLinePreview() else vm.showBestLinePreview() },
                    onRetryMistakes = vm::startRetryMistakesDrill
                )
            } else {
                ReportCard(
                    report = report,
                    currentMode = state.reviewDepthMode,
                    onReReview = { mode -> vm.reReviewCurrentGame(mode) }
                )
            }
        }
        Text(
            text = if (pagerState.currentPage == 0) "Swipe left for full Report Card •••" else "••• Swipe right for Coach Card",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AccuracyMiniCard(
    side: String,
    accuracy: Double,
    estimatedElo: Int,
    isLight: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ArchonColors.Surface)
            .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(if (isLight) Color(0xFFF4F5F7) else Color(0xFF1F242E), CircleShape)
                    .border(1.dp, ArchonColors.SurfaceBorderStrong, CircleShape)
            )
            Column {
                Text(side, fontSize = 11.sp, color = ArchonColors.TextMuted)
                Text("Est. $estimatedElo", fontSize = 10.5.sp, color = ArchonColors.TextSecondary)
            }
        }
        Text("${"%.1f".format(accuracy)}%", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = ArchonColors.Gold)
    }
}

@Composable
private fun CoachCard(
    activeMove: ReviewedMove?,
    drillFeedback: String?,
    previewActive: Boolean,
    retryCount: Int,
    onShowBestLine: () -> Unit,
    onRetryMistakes: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeMove == null) {
                Text("Coach Ready", style = MaterialTheme.typography.titleMedium)
                Text("Tap any move, Key Moment, or scrub the Eval Graph to inspect explanations.", style = MaterialTheme.typography.bodySmall)
            } else {
                val clsColor = Color(activeMove.moveClass.colorHex)
                val isMate = activeMove.evalAfterWhite.isMate && activeMove.evalAfterWhite.mateInMoves == 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier.size(34.dp).background(clsColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isMate) "#" else activeMove.moveClass.glyph, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${activeMove.san} — ${activeMove.coach.headline}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Accuracy ${"%.1f".format(activeMove.moveAccuracy)}% • ${activeMove.phase.label} • ${activeMove.evalAfterWhite.displayText(true)}${activeMove.clockText?.let { " • $it" } ?: ""}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Text(drillFeedback ?: activeMove.coach.explanation, style = MaterialTheme.typography.bodyMedium)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onShowBestLine,
                    enabled = activeMove != null && (previewActive || activeMove.bestPvUci.isNotEmpty()),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(if (previewActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (previewActive) "Stop Preview" else "Show Best Line", fontSize = 12.sp)
                }
                Button(
                    onClick = onRetryMistakes,
                    enabled = retryCount > 0,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                ) {
                    Icon(Icons.Rounded.School, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry Mistakes ($retryCount)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ReportCard(
    report: GameReviewReport,
    currentMode: ReviewDepthMode,
    onReReview: (ReviewDepthMode) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("Game Report Card", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MetricCol("White", "${"%.1f".format(report.whiteAccuracy)}%", "Est. ${report.whiteEstimatedElo}")
                MetricCol("Black", "${"%.1f".format(report.blackAccuracy)}%", "Est. ${report.blackEstimatedElo}")
            }
            val displayClasses = listOf(
                MoveClass.BRILLIANT,
                MoveClass.GREAT,
                MoveClass.BEST,
                MoveClass.EXCELLENT,
                MoveClass.GOOD,
                MoveClass.BOOK,
                MoveClass.INACCURACY,
                MoveClass.MISTAKE,
                MoveClass.MISS,
                MoveClass.BLUNDER
            )
            for (mc in displayClasses) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${report.whiteCounts[mc] ?: 0}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.width(28.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(9.dp).background(Color(mc.colorHex), CircleShape))
                        Text(mc.displayName, style = MaterialTheme.typography.bodySmall, color = ArchonColors.TextPrimary)
                    }
                    Text("${report.blackCounts[mc] ?: 0}", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, modifier = Modifier.width(28.dp))
                }
            }
            if (report.whitePhaseGrades.isNotEmpty()) {
                val phasesText = report.whitePhaseGrades.joinToString("  •  ") { "${it.phase.label}: ${it.letter}" }
                Text("White Phases — $phasesText", style = MaterialTheme.typography.labelSmall)
            }
            if (report.blackPhaseGrades.isNotEmpty()) {
                val phasesText = report.blackPhaseGrades.joinToString("  •  ") { "${it.phase.label}: ${it.letter}" }
                Text("Black Phases — $phasesText", style = MaterialTheme.typography.labelSmall)
            }
            Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReviewDepthMode.entries.forEach { mode ->
                    FilterChip(
                        selected = currentMode == mode && report.depthMode == mode,
                        onClick = { onReReview(mode) },
                        label = { Text("Re-run ${mode.label}", fontSize = 11.sp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricCol(label: String, value: String, sub: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = ArchonColors.Gold)
        Text(sub, style = MaterialTheme.typography.bodySmall)
    }
}
