package com.archon.chess.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.net.GamePlatform
import com.archon.chess.pgn.InputKind
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.theme.ArchonColors

/**
 * Reusable PGN/FEN paster, Chess.com/Lichess importer, and Saved Games list
 * embedded directly inside the Review tab.
 */
@Composable
fun PasteImportPanel(vm: ArchonViewModel, modifier: Modifier = Modifier) {
    val pasteInput by vm.pasteInput.collectAsState()
    val outcome by vm.parseOutcome.collectAsState()
    val importedGames by vm.importedGames.collectAsState()
    val importBusy by vm.importBusy.collectAsState()
    val savedGames by vm.savedGames.collectAsState()

    val clipboard = LocalClipboardManager.current
    var platform by remember { mutableStateOf(GamePlatform.CHESS_COM) }
    var username by remember { mutableStateOf("") }

    val pgnPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFromPgnUri(uri)
    }

    val badgeColor = when (outcome.kind) {
        InputKind.FEN, InputKind.SINGLE_PGN, InputKind.MULTI_PGN, InputKind.BARE_MOVELIST -> ArchonColors.AccentEmerald
        InputKind.INVALID -> ArchonColors.Danger
        InputKind.EMPTY -> ArchonColors.TextMuted
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(ArchonColors.Bg),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Import PGN or FEN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Chess.com • Lichess • bare moves • multi-PGN", style = MaterialTheme.typography.bodySmall)
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = badgeColor.copy(alpha = 0.16f),
                modifier = Modifier.border(1.dp, badgeColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            ) {
                Text(
                    text = outcome.badgeText,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pasteInput,
                    onValueChange = vm::onPasteInputChanged,
                    placeholder = { Text("Paste Chess.com / Lichess PGN, bare moves, or FEN…", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        color = ArchonColors.TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val text = clipboard.getText()?.text
                            if (!text.isNullOrBlank()) vm.onPasteInputChanged(text)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste", fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = { pgnPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(".pgn File", fontSize = 13.sp)
                    }
                }

                Button(
                    onClick = vm::analyzeCurrentPaste,
                    enabled = outcome.kind != InputKind.EMPTY && outcome.kind != InputKind.INVALID,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ArchonColors.AccentEmerald,
                        contentColor = Color(0xFF052016)
                    )
                ) {
                    Icon(
                        if (outcome.kind == InputKind.FEN) Icons.Rounded.PlayArrow else Icons.Rounded.Assessment,
                        null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (outcome.kind == InputKind.FEN) "Open FEN in Analysis" else "Analyze & Review",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (outcome.kind == InputKind.MULTI_PGN && outcome.games.isNotEmpty()) {
            Text("Select a game from paste (${outcome.games.size})", style = MaterialTheme.typography.titleSmall)
            for (game in outcome.games) {
                GlassCard(
                    elevated = true,
                    onClick = { vm.startGameReview(game, source = "Multi-PGN") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(game.summaryTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${game.moves.size} plies • ${game.result} • ${game.event}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Text("Review", color = ArchonColors.Accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CloudDownload, null, tint = ArchonColors.Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import by Username", style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GamePlatform.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        placeholder = { Text("${platform.label} username", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Button(
                        onClick = { vm.fetchOnlineGames(platform, username) },
                        enabled = !importBusy && username.isNotBlank()
                    ) {
                        if (importBusy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text("Fetch")
                    }
                }
            }
        }

        if (importedGames.isNotEmpty()) {
            Text("Fetched Games (${importedGames.size})", style = MaterialTheme.typography.titleSmall)
            for (game in importedGames) {
                GlassCard(
                    elevated = true,
                    onClick = { vm.startGameReview(game, source = platform.label) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(game.summaryTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${game.date} • ${game.result} • ${game.moves.size / 2} moves", style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Review", color = ArchonColors.AccentEmerald, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Rounded.History, null, tint = ArchonColors.TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Saved Games & History (${savedGames.size})", style = MaterialTheme.typography.titleMedium)
        }
        if (savedGames.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                Text("No saved games yet. Paste a PGN or play a match!", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            for (rec in savedGames) {
                GlassCard(
                    onClick = { vm.loadSavedGameForReview(rec) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val accText = if (rec.whiteAccuracy != null && rec.blackAccuracy != null) {
                                "W ${"%.1f".format(rec.whiteAccuracy)}% • B ${"%.1f".format(rec.blackAccuracy)}%"
                            } else "Tap to review"
                            Text(
                                "${rec.result} • ${rec.source} • $accText",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { vm.deleteSavedGame(rec.id) }) {
                            Icon(Icons.Rounded.Delete, "Delete", tint = ArchonColors.TextMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
