package com.archon.chess.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.engine.Color as ChessColor
import com.archon.chess.engine.Squares
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.BOT_PRESETS
import com.archon.chess.ui.TimeControlPreset
import com.archon.chess.ui.board.BoardArrow
import com.archon.chess.ui.board.ChessBoardCanvas
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun PlayBotsScreen(vm: ArchonViewModel) {
    val st by vm.playState.collectAsState()
    val settings by vm.settings.collectAsState()
    val brainBusy by vm.brainBusy.collectAsState()

    val hintArrows = buildList {
        val h = st.hintMoveUci
        if (h != null && h.length >= 4) {
            val f = Squares.parse(h.substring(0, 2))
            val t = Squares.parse(h.substring(2, 4))
            if (f != Squares.NONE && t != Squares.NONE) {
                add(BoardArrow(f, t, Color(0xCC34D399), 0.16f))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top opponent bar + clock
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                val activeElo = if (st.useCustomElo) st.customElo else st.activeBot.elo
                Text(
                    "${st.activeBot.name} ($activeElo)",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(st.statusText, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Accent)
            }
            if (st.timeControl != TimeControlPreset.UNLIMITED) {
                val oppSec = if (st.playerColor == ChessColor.WHITE) st.blackTimeSec else st.whiteTimeSec
                val mySec = if (st.playerColor == ChessColor.WHITE) st.whiteTimeSec else st.blackTimeSec
                Column(horizontalAlignment = Alignment.End) {
                    Text("Bot ${formatClock(oppSec)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ArchonColors.TextSecondary)
                    Text("You ${formatClock(mySec)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ArchonColors.AccentEmerald)
                }
            }
        }

        // Board
        ChessBoardCanvas(
            position = st.position,
            boardTheme = settings.boardTheme,
            flipped = st.flipped,
            showCoordinates = settings.showCoordinates,
            interactive = st.gameActive && !st.engineThinking && st.position.sideToMove == st.playerColor,
            hapticsEnabled = settings.hapticsEnabled,
            lastMoveUci = st.movesUci.lastOrNull(),
            engineArrows = hintArrows,
            onMoveAttempt = vm::onPlayerBotMove,
            modifier = Modifier.fillMaxWidth()
        )

        // Action row
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::requestHint, enabled = st.gameActive && !st.engineThinking) {
                Icon(Icons.Rounded.Lightbulb, "Hint", tint = ArchonColors.AccentAmber)
            }
            IconButton(onClick = vm::takebackBotMove, enabled = st.movesUci.size >= 2 && !st.engineThinking) {
                Icon(Icons.AutoMirrored.Rounded.Undo, "Takeback", tint = ArchonColors.TextPrimary)
            }
            IconButton(onClick = vm::togglePlayFlip) {
                Icon(Icons.Rounded.SwapVert, "Flip", tint = ArchonColors.TextSecondary)
            }
            Button(
                onClick = vm::startNewBotGame,
                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Accent)
            ) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (st.gameActive) "Restart" else "New Game")
            }
            if (st.gameActive) {
                OutlinedButton(onClick = vm::resignBotGame) { Text("Resign", fontSize = 12.sp) }
            }
        }

        if (st.coachMessage != null) {
            Card(colors = CardDefaults.cardColors(containerColor = ArchonColors.SurfaceElevated), shape = RoundedCornerShape(12.dp)) {
                Text(st.coachMessage!!, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall, color = ArchonColors.AccentEmerald)
            }
        }

        // Post-game actions: Review Game & Save to ARCHON Memory (archon.exp)
        if (st.gameResult != null || st.movesUci.size >= 6) {
            Card(colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface), shape = RoundedCornerShape(14.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = vm::reviewCurrentBotGame,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Accent)
                        ) {
                            Icon(Icons.Rounded.Assessment, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Review Game", fontSize = 12.sp)
                        }
                        Button(
                            onClick = vm::saveBotGameToMemory,
                            enabled = !brainBusy,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.AccentEmerald)
                        ) {
                            Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Teach ARCHON", fontSize = 12.sp)
                        }
                    }
                    st.lastSavedMemoryCount?.let { count ->
                        Text("Saved $count corrections to archon.exp — ARCHON won't repeat them!", style = MaterialTheme.typography.bodySmall, color = ArchonColors.AccentEmerald)
                    }
                }
            }
        }

        // Bot selector & Elo slider
        Card(colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select Bot Opponent", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BOT_PRESETS) { preset ->
                        FilterChip(
                            selected = !st.useCustomElo && st.activeBot.id == preset.id,
                            onClick = { vm.selectBotPreset(preset) },
                            label = { Text("${preset.name} ${preset.elo}", fontSize = 12.sp) }
                        )
                    }
                }

                Text("Custom Elo: ${if (st.useCustomElo) st.customElo else st.activeBot.elo}", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = (if (st.useCustomElo) st.customElo else st.activeBot.elo).toFloat(),
                    onValueChange = { vm.setCustomBotElo(it.toInt()) },
                    valueRange = 400f..2800f
                )

                Text("Time Control & Side", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TimeControlPreset.entries) { tc ->
                        FilterChip(
                            selected = st.timeControl == tc,
                            onClick = { vm.selectTimeControl(tc) },
                            label = { Text(tc.label, fontSize = 12.sp) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = st.playerColor == ChessColor.BLACK,
                            onClick = vm::togglePlayerColor,
                            label = { Text(if (st.playerColor == ChessColor.WHITE) "Play White" else "Play Black", fontSize = 12.sp) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Live Coach Hints", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = settings.liveCoachEnabled,
                        onCheckedChange = { enabled -> vm.updateSettings { it.copy(liveCoachEnabled = enabled) } }
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

private fun formatClock(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
