package com.archon.chess.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.mistakes.MistakeTimeFormatter
import com.archon.chess.net.GamePlatform
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.theme.ArchonColors
import com.archon.chess.ui.theme.BoardTheme
import kotlin.math.roundToInt

@Composable
fun BrainSettingsScreen(vm: ArchonViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val nnueInfo by vm.nnueInfo.collectAsState()
    val expCount by vm.expCount.collectAsState()
    val benchNps by vm.benchmarkNps.collectAsState()
    val busy by vm.brainBusy.collectAsState()
    val syncProg by vm.syncProgress.collectAsState()
    val autoProg by vm.autoLearnProgress.collectAsState()
    val autoLogs by vm.autoLearnLogs.collectAsState()

    var syncPlatform by remember(settings.syncPlatform) {
        mutableStateOf(if (settings.syncPlatform == "CHESS_COM") GamePlatform.CHESS_COM else GamePlatform.LICHESS)
    }
    var syncUsername by remember(settings.syncUsername) { mutableStateOf(settings.syncUsername) }
    var syncCount by remember(settings.syncGameCount) { mutableIntStateOf(settings.syncGameCount) }
    var autoBatch by remember(settings.autoLearnBatchSize) { mutableIntStateOf(settings.autoLearnBatchSize) }
    var lichessTokenInput by remember(settings.lichessToken) { mutableStateOf(settings.lichessToken) }
    var syzygyInput by remember(settings.syzygyPath) { mutableStateOf(settings.syzygyPath) }

    val nnuePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCustomNnue(uri)
    }
    val syzygyTreePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val path = uri.path?.substringAfter(":", "")?.let { rel ->
                if (rel.startsWith("/")) rel else "/sdcard/$rel"
            } ?: ""
            if (path.isNotBlank()) {
                syzygyInput = path
                vm.setSyzygyFolderPath(path)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ArchonColors.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { vm.selectTab(AppTab.HOME) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ArchonColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Brain & Auto-Learner", style = MaterialTheme.typography.headlineSmall)
                Text("Autonomous GM learning, mistake sync & NNUE tuning.", style = MaterialTheme.typography.bodySmall)
            }
        }

        // 1. AUTONOMOUS ONLINE SELF-LEARNING CARD
        GlassCard(accentBorder = ArchonColors.Gold.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = ArchonColors.Gold, modifier = Modifier.size(20.dp))
                    Text("Auto-Learn From Online GM Games", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Fetches top Chess.com & Lichess GM games automatically (no login). Reinforces good opening patterns and blunder refutations into archon.exp + Colab corpus.",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Batch:", style = MaterialTheme.typography.bodySmall)
                    listOf(5, 10, 20).forEach { n ->
                        FilterChip(selected = autoBatch == n, onClick = { autoBatch = n; vm.updateSettings { it.copy(autoLearnBatchSize = n) } }, label = { Text("$n", fontSize = 12.sp) })
                    }
                }
                if (autoProg.running) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        LinearProgressIndicator(
                            progress = { autoProg.fraction },
                            color = ArchonColors.Gold,
                            trackColor = ArchonColors.SurfaceElevated,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                        )
                        Text(autoProg.statusText, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Gold)
                    }
                } else if (autoProg.error != null) {
                    Text(autoProg.error!!, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Danger)
                } else if (autoProg.statusText.isNotBlank()) {
                    Text(autoProg.statusText, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Emerald)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { if (autoProg.running) vm.stopAutoLearn() else vm.startAutoLearnNow(autoBatch) },
                        enabled = autoProg.running || !busy,
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (autoProg.running) ArchonColors.Danger else ArchonColors.Gold,
                            contentColor = if (autoProg.running) Color.White else Color(0xFF241B08)
                        )
                    ) {
                        Icon(if (autoProg.running) Icons.Rounded.Stop else Icons.Rounded.Psychology, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (autoProg.running) "Pause / Stop" else "Study Now", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            vm.buildAutoCorpusShareIntent()?.let { intent ->
                                context.startActivity(Intent.createChooser(intent, "Export Auto-Learned Corpus"))
                            }
                        },
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Corpus", fontSize = 12.sp)
                    }
                }
                ToggleRow("Auto-Study on Wi-Fi (12h)", settings.autoLearnWifiEnabled, vm::setAutoLearnWifiEnabled)

                if (autoLogs.isNotEmpty()) {
                    HorizontalDivider(color = ArchonColors.SurfaceBorder)
                    Text("Recent Self-Learning Log", style = MaterialTheme.typography.titleSmall)
                    for (log in autoLogs.take(4)) {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(log.summary, fontSize = 11.5.sp, color = ArchonColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(MistakeTimeFormatter.formatLocalDateTime(log.timestampMs), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // 2. PERSONAL MISTAKES SYNC
        GlassCard(accentBorder = ArchonColors.Emerald.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CloudDownload, null, tint = ArchonColors.Emerald, modifier = Modifier.size(20.dp))
                        Text("Personal Mistake Sync", style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(onClick = { vm.selectTab(AppTab.MISTAKES) }, modifier = Modifier.height(32.dp)) {
                        Icon(Icons.Rounded.TrackChanges, null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("View", fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GamePlatform.entries.forEach { p ->
                        FilterChip(selected = syncPlatform == p, onClick = { syncPlatform = p }, label = { Text(p.label, fontSize = 12.sp) })
                    }
                }
                OutlinedTextField(
                    value = syncUsername,
                    onValueChange = { syncUsername = it },
                    label = { Text("${syncPlatform.label} Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Games:", style = MaterialTheme.typography.bodySmall)
                    listOf(5, 10, 20).forEach { n ->
                        FilterChip(selected = syncCount == n, onClick = { syncCount = n }, label = { Text("$n", fontSize = 12.sp) })
                    }
                }
                if (syncProg.running) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(progress = { syncProg.fraction }, color = ArchonColors.Emerald, trackColor = ArchonColors.SurfaceElevated, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                        Text(syncProg.statusText, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Gold)
                    }
                } else if (syncProg.error != null) {
                    Text(syncProg.error!!, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Danger)
                } else if (syncProg.statusText.isNotBlank()) {
                    Text(syncProg.statusText, style = MaterialTheme.typography.bodySmall, color = ArchonColors.Emerald)
                }
                Button(
                    onClick = { vm.syncAndLearnOnlineMistakes(syncPlatform, syncUsername, syncCount) },
                    enabled = !busy && syncUsername.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                ) {
                    if (syncProg.running) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color(0xFF071E13))
                    else Icon(Icons.Rounded.Psychology, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sync & Learn Mistakes", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = {
                        vm.buildMistakeShareIntent()?.let { intent ->
                            context.startActivity(Intent.createChooser(intent, "Export Mined Mistake PGN"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Mined Mistake PGN (Colab)", fontSize = 12.sp)
                }
            }
        }

        // 3. OPTIONAL LICHESS TOKEN & CLOUD EVAL
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Key, null, tint = ArchonColors.Info, modifier = Modifier.size(18.dp))
                    Text("Optional Online Services", style = MaterialTheme.typography.titleMedium)
                }
                Text("Never required. Add a read-only Lichess token (lip_...) to unlock Lichess Opening Explorer; otherwise falls back cleanly to 3,865 offline ECO lines.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = lichessTokenInput,
                    onValueChange = { lichessTokenInput = it },
                    label = { Text("Lichess Token (lip_...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                Button(onClick = { vm.updateSettings { it.copy(lichessToken = lichessTokenInput.trim()) } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Save Token", fontSize = 12.sp)
                }
                ToggleRow("Lichess Cloud Eval in Analysis", settings.cloudEvalEnabled) { en -> vm.updateSettings { it.copy(cloudEvalEnabled = en) } }
            }
        }

        // 4. ACTIVE NNUE BRAIN
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Active NNUE Brain", style = MaterialTheme.typography.titleMedium)
                Text(nnueInfo, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = ArchonColors.TextSecondary)
                if (benchNps != null) {
                    Text("Last Benchmark: ${"%,d".format(benchNps)} NPS (depth 7)", style = MaterialTheme.typography.bodySmall, color = ArchonColors.Emerald, fontWeight = FontWeight.Medium)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = vm::runBenchmark,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Gold, contentColor = Color(0xFF241B08))
                    ) {
                        Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Benchmark", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = { nnuePicker.launch(arrayOf("*/*")) }, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import .nnue", fontSize = 12.sp)
                    }
                }
                ToggleRow("Use NNUE Evaluation", settings.useNnue) { en -> vm.updateSettings { it.copy(useNnue = en) } }
            }
        }

        // 5. LOCAL MISTAKE MEMORY (archon.exp)
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mistake Memory (archon.exp)", style = MaterialTheme.typography.titleMedium)
                Text("${"%,d".format(expCount)} learned positions stored on device.", style = MaterialTheme.typography.bodyMedium, color = ArchonColors.Emerald)
                ToggleRow("Apply Learned Corrections", settings.useExp) { en -> vm.updateSettings { it.copy(useExp = en) } }
                OutlinedButton(onClick = vm::learnFromSavedLossesNow, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Learn From Saved Losses Now", fontSize = 13.sp)
                }
            }
        }

        // 6. ENGINE RESOURCES
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Memory, null, tint = ArchonColors.Info, modifier = Modifier.size(18.dp))
                    Text("Engine Resources (6 GB Safe)", style = MaterialTheme.typography.titleMedium)
                }
                Text("Search Threads: ${settings.threads} (default 2)", style = MaterialTheme.typography.bodySmall)
                Slider(value = settings.threads.toFloat(), onValueChange = { v -> vm.updateSettings { it.copy(threads = v.roundToInt().coerceIn(1, 4)) } }, valueRange = 1f..4f, steps = 2)
                Text("Hash Table: ${settings.hashMb} MB (default 32 MB)", style = MaterialTheme.typography.bodySmall)
                Slider(value = settings.hashMb.toFloat(), onValueChange = { v -> vm.updateSettings { it.copy(hashMb = ((v / 16f).roundToInt() * 16).coerceIn(16, 256)) } }, valueRange = 16f..256f, steps = 14)
            }
        }

        // 7. BOARD & FEEDBACK
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Board & Feedback", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BoardTheme.entries) { theme ->
                        FilterChip(selected = settings.boardTheme == theme, onClick = { vm.setBoardTheme(theme) }, label = { Text(theme.label) })
                    }
                }
                ToggleRow("Sound Effects", settings.soundEnabled) { en -> vm.updateSettings { it.copy(soundEnabled = en) } }
                ToggleRow("Haptic Feedback", settings.hapticsEnabled) { en -> vm.updateSettings { it.copy(hapticsEnabled = en) } }
                ToggleRow("Board Coordinates", settings.showCoordinates) { en -> vm.updateSettings { it.copy(showCoordinates = en) } }
            }
        }

        // 8. OPTIONAL SYZYGY
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Optional Syzygy Tablebases", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = syzygyInput, onValueChange = { syzygyInput = it }, placeholder = { Text("/sdcard/syzygy", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { syzygyTreePicker.launch(null) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Folder", fontSize = 12.sp)
                    }
                    Button(onClick = { vm.setSyzygyFolderPath(syzygyInput) }, modifier = Modifier.weight(1f)) { Text("Apply Path", fontSize = 12.sp) }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
