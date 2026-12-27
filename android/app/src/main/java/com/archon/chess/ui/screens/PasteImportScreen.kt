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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.net.GamePlatform
import com.archon.chess.pgn.InputKind
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun PasteImportScreen(vm: ArchonViewModel) {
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ARCHON Chess", style = MaterialTheme.typography.headlineSmall)
                    Text("Offline ARM NEON NNUE • Instant Review", style = MaterialTheme.typography.bodySmall)
                }
                val badgeColor = when (outcome.kind) {
                    InputKind.FEN, InputKind.SINGLE_PGN, InputKind.MULTI_PGN, InputKind.BARE_MOVELIST -> ArchonColors.AccentEmerald
                    InputKind.INVALID -> ArchonColors.Danger
                    InputKind.EMPTY -> ArchonColors.TextMuted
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
        }

        // PGN / FEN Paster Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteInput,
                        onValueChange = vm::onPasteInputChanged,
                        placeholder = { Text("Paste Chess.com / Lichess PGN, bare moves, or FEN…", fontSize = 13.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp),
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
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Accent)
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
        }

        // Multi-game selector when pasting multi-game PGN
        if (outcome.kind == InputKind.MULTI_PGN && outcome.games.isNotEmpty()) {
            item {
                Text("Select a game from paste (${outcome.games.size})", style = MaterialTheme.typography.titleSmall)
            }
            items(outcome.games) { game ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ArchonColors.SurfaceElevated),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.startGameReview(game, source = "Multi-PGN") }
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

        // Chess.com & Lichess Username Importer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
                shape = RoundedCornerShape(16.dp)
            ) {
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
                            if (importBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Fetch")
                            }
                        }
                    }
                }
            }
        }

        if (importedGames.isNotEmpty()) {
            item {
                Text("Fetched Games (${importedGames.size})", style = MaterialTheme.typography.titleSmall)
            }
            items(importedGames) { game ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ArchonColors.SurfaceElevated),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.startGameReview(game, source = platform.label) }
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

        // Saved Games & Review History
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Rounded.History, null, tint = ArchonColors.TextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Saved Games & History (${savedGames.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (savedGames.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No saved games yet. Paste a PGN or play a bot!", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(savedGames, key = { it.id }) { rec ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.loadSavedGameForReview(rec) }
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
        item { Spacer(Modifier.height(16.dp)) }
    }
}
