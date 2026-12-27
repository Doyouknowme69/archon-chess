package com.archon.chess.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.analysis.ExpectedPoints
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.EvalScore
import com.archon.chess.engine.Squares
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.board.EvalBar
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun AnalysisScreen(vm: ArchonViewModel) {
    val st by vm.analysisState.collectAsState()
    val settings by vm.settings.collectAsState()
    val clipboard = LocalClipboardManager.current

    val topLine = st.lines.firstOrNull()
    val whiteEval = if (topLine == null) {
        EvalScore(0)
    } else if (st.position.sideToMove == ChessColor.WHITE) {
        topLine.eval
    } else {
        topLine.eval.negated()
    }
    val whiteEp = ExpectedPoints.fromScore(whiteEval)

    val pvColors = listOf(Color(0xCC34D399), Color(0xAA38BDF8), Color(0x99A78BFA))
    val pvArrows = st.lines.take(3).mapIndexedNotNull { idx, line ->
        val uci = line.firstMoveUci ?: return@mapIndexedNotNull null
        if (uci.length < 4) return@mapIndexedNotNull null
        val f = Squares.parse(uci.substring(0, 2))
        val t = Squares.parse(uci.substring(2, 4))
        if (f == Squares.NONE || t == Squares.NONE) null else BoardArrow(f, t, pvColors[idx], 0.16f - idx * 0.025f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Opening + Syzygy header with back button to Home
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.selectTab(AppTab.HOME) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ArchonColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                val title = if (st.openingEco.isNotBlank()) "${st.openingEco} • ${st.openingName}" else st.openingName
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Syzygy: ${st.syzygyStatus}", style = MaterialTheme.typography.labelSmall, color = ArchonColors.TextMuted)
            }
            if (topLine != null) {
                Text(
                    "d${topLine.depth} • ${"%,d".format(topLine.nps)} NPS",
                    fontSize = 11.sp,
                    color = ArchonColors.Gold,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Board + Eval Bar
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val boardSize = (maxWidth - 34.dp).coerceAtLeast(180.dp)
            Row(
                modifier = Modifier.fillMaxWidth().height(boardSize),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EvalBar(whiteEp = whiteEp, labelScore = whiteEval, flipped = st.flipped)
                ChessBoardCanvas(
                    position = st.position,
                    boardTheme = settings.boardTheme,
                    flipped = st.flipped,
                    showCoordinates = settings.showCoordinates,
                    interactive = true,
                    arrowDrawMode = st.arrowMode,
                    hapticsEnabled = settings.hapticsEnabled,
                    lastMoveUci = st.movesUci.lastOrNull(),
                    engineArrows = pvArrows,
                    userArrows = st.userArrows,
                    onMoveAttempt = vm::onAnalysisMove,
                    onToggleUserArrow = vm::toggleAnalysisUserArrow,
                    modifier = Modifier.size(boardSize)
                )
            }
        }

        // Controls
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = vm::toggleAnalysisRun,
                colors = ButtonDefaults.buttonColors(containerColor = if (st.isRunning) ArchonColors.Danger else ArchonColors.Accent)
            ) {
                Icon(if (st.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (st.isRunning) "Stop" else "Analyze")
            }
            IconButton(onClick = vm::undoAnalysisMove, enabled = st.movesUci.isNotEmpty()) {
                Icon(Icons.AutoMirrored.Rounded.Undo, "Undo", tint = ArchonColors.TextPrimary)
            }
            IconButton(onClick = vm::resetAnalysisBoard) {
                Icon(Icons.Rounded.Refresh, "Reset", tint = ArchonColors.TextSecondary)
            }
            IconButton(onClick = vm::toggleAnalysisFlip) {
                Icon(Icons.Rounded.SwapVert, "Flip", tint = ArchonColors.TextSecondary)
            }
            IconButton(onClick = vm::toggleAnalysisArrowMode) {
                Icon(Icons.Rounded.Draw, "Arrows", tint = if (st.arrowMode) ArchonColors.AccentAmber else ArchonColors.TextMuted)
            }
        }

        // WDL bar for PV #1
        if (topLine != null) {
            val w = topLine.wdl.win.coerceAtLeast(0)
            val d = topLine.wdl.draw.coerceAtLeast(0)
            val l = topLine.wdl.loss.coerceAtLeast(0)
            val sum = (w + d + l).coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                ) {
                    if (w > 0) Box(modifier = Modifier.weight(w.toFloat() / sum).fillMaxHeight().background(Color(0xFFF1F5F9)))
                    if (d > 0) Box(modifier = Modifier.weight(d.toFloat() / sum).fillMaxHeight().background(Color(0xFF64748B)))
                    if (l > 0) Box(modifier = Modifier.weight(l.toFloat() / sum).fillMaxHeight().background(Color(0xFF1F2937)))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("W ${w / 10.0}%", fontSize = 10.sp, color = ArchonColors.TextSecondary)
                    Text("D ${d / 10.0}%", fontSize = 10.sp, color = ArchonColors.TextMuted)
                    Text("L ${l / 10.0}%", fontSize = 10.sp, color = ArchonColors.TextSecondary)
                }
            }
        }

        // Multi-PV Selector & Lines
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Live Multi-PV Lines", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (pv in 1..3) {
                            FilterChip(
                                selected = st.multiPv == pv,
                                onClick = { vm.setAnalysisMultiPv(pv) },
                                label = { Text("$pv", fontSize = 11.sp) }
                            )
                        }
                    }
                }
                if (st.lines.isEmpty()) {
                    Text("Tap Analyze to inspect top candidate lines.", style = MaterialTheme.typography.bodySmall)
                } else {
                    for (line in st.lines) {
                        val scoreStr = line.eval.displayText(whitePerspective = true, stm = st.position.sideToMove)
                        val pvText = line.pvUci.take(8).joinToString(" ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .clickable { line.firstMoveUci?.let(vm::playAnalysisUci) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                scoreStr,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = pvColors.getOrElse(line.multipv - 1) { ArchonColors.Accent },
                                modifier = Modifier.width(50.dp)
                            )
                            Text(
                                pvText,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = ArchonColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }

        // Offline ECO + Optional Online Lichess Explorer
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Book, null, tint = ArchonColors.AccentAmber, modifier = Modifier.size(16.dp))
                        Text(
                            if (st.onlineExplorerMoves.isNotEmpty()) "Lichess Opening Explorer" else "Offline ECO Opening Explorer",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Text(
                        if (st.onlineCloudStatus.isNotBlank()) st.onlineCloudStatus else if (settings.lichessToken.isNotBlank()) "Online" else "Offline ECO",
                        fontSize = 10.sp,
                        color = ArchonColors.TextMuted
                    )
                }
                if (st.onlineExplorerMoves.isNotEmpty()) {
                    for (om in st.onlineExplorerMoves.take(6)) {
                        val wPct = (om.whiteWins * 100 / om.total)
                        val dPct = (om.draws * 100 / om.total)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .clickable { vm.playAnalysisUci(om.uci) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(om.san, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ArchonColors.TextPrimary)
                            Text("W ${wPct}% • D ${dPct}% (${om.total} games)", fontSize = 11.sp, color = ArchonColors.TextSecondary)
                        }
                    }
                } else if (st.explorerMoves.isEmpty()) {
                    Text("No further ECO theory lines from this position.", style = MaterialTheme.typography.bodySmall)
                } else {
                    for (em in st.explorerMoves.take(6)) {
                        val sanLabel = st.position.parseUci(em.uci)?.let { st.position.toSan(it) } ?: em.uci
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .clickable { vm.playAnalysisUci(em.uci) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("$sanLabel  (${em.sampleEco})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = ArchonColors.TextPrimary)
                            Text(
                                "${em.lineCount} lines • ${em.sampleOpening}",
                                fontSize = 11.sp,
                                color = ArchonColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // Lichess 7-Piece Tablebase Card (auto-shows when pieces <= 7)
        if (st.onlineTablebase != null) {
            val tb = st.onlineTablebase!!
            Card(
                colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.Gold.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "Lichess 7-Piece Tablebase • ${tb.category.uppercase()}${tb.dtz?.let { " (DTZ $it)" } ?: ""}",
                        style = MaterialTheme.typography.titleSmall,
                        color = ArchonColors.Gold
                    )
                    for (tm in tb.topMoves.take(5)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ArchonColors.SurfaceElevated)
                                .clickable { vm.playAnalysisUci(tm.uci) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(tm.san, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = ArchonColors.TextPrimary)
                            Text("${tm.category}${tm.dtz?.let { " • DTZ $it" } ?: ""}", fontSize = 11.sp, color = ArchonColors.TextSecondary)
                        }
                    }
                }
            }
        }

        // FEN copy/paste bar
        val fen = st.position.toFen()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(ArchonColors.Surface)
                .border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                fen,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = ArchonColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { clipboard.setText(AnnotatedString(fen)) }) {
                Icon(Icons.Rounded.ContentCopy, "Copy FEN", tint = ArchonColors.Accent, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = {
                clipboard.getText()?.text?.let { vm.openFenInAnalysis(it) }
            }) {
                Icon(Icons.Rounded.ContentPaste, "Paste FEN", tint = ArchonColors.AccentEmerald, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
