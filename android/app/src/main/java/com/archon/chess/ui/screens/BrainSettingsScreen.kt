package com.archon.chess.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.ui.ArchonViewModel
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Brain & Engine Settings", style = MaterialTheme.typography.headlineSmall)

        // Active NNUE Brain Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = ArchonColors.Accent, modifier = Modifier.size(18.dp))
                    Text("Active NNUE Brain", style = MaterialTheme.typography.titleMedium)
                }
                Text(nnueInfo, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = ArchonColors.TextSecondary)
                if (benchNps != null) {
                    Text(
                        "Last Benchmark: ${"%,d".format(benchNps)} NPS (depth 7, 1 thread)",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArchonColors.AccentEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = vm::runBenchmark,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Accent)
                    ) {
                        if (busy) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Benchmark", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { nnuePicker.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import .nnue", fontSize = 12.sp)
                    }
                }
                ToggleRow("Use NNUE Evaluation", settings.useNnue) { enabled ->
                    vm.updateSettings { it.copy(useNnue = enabled) }
                }
            }
        }

        // Instant On-Device Learning (archon.exp) + Colab Kit Export
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Psychology, null, tint = ArchonColors.AccentEmerald, modifier = Modifier.size(18.dp))
                    Text("Mistake Memory (archon.exp)", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "$expCount learned positions persisted on device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ArchonColors.AccentEmerald
                )
                ToggleRow("Apply Learned Corrections", settings.useExp) { enabled ->
                    vm.updateSettings { it.copy(useExp = enabled) }
                }
                Button(
                    onClick = vm::learnFromSavedLossesNow,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.AccentEmerald)
                ) {
                    Text("Learn From Saved Losses Now", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        vm.buildMistakeShareIntent()?.let { intent ->
                            context.startActivity(android.content.Intent.createChooser(intent, "Export Mistake PGNs"))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export Mistake PGNs for Colab Training", fontSize = 12.sp)
                }
            }
        }

        // Performance & Memory (safe 6GB RAM Android defaults)
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Memory, null, tint = ArchonColors.AccentAmber, modifier = Modifier.size(18.dp))
                    Text("Engine Resources (6 GB Safe)", style = MaterialTheme.typography.titleMedium)
                }
                Text("Search Threads: ${settings.threads} (default 2)", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.threads.toFloat(),
                    onValueChange = { v -> vm.updateSettings { it.copy(threads = v.roundToInt().coerceIn(1, 4)) } },
                    valueRange = 1f..4f,
                    steps = 2
                )
                Text("Hash Table: ${settings.hashMb} MB (default 32 MB)", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = settings.hashMb.toFloat(),
                    onValueChange = { v ->
                        val snapped = ((v / 16f).roundToInt() * 16).coerceIn(16, 256)
                        vm.updateSettings { it.copy(hashMb = snapped) }
                    },
                    valueRange = 16f..256f,
                    steps = 14
                )
            }
        }

        // Board & Feedback Preferences
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Board & Feedback", style = MaterialTheme.typography.titleMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BoardTheme.entries) { theme ->
                        FilterChip(
                            selected = settings.boardTheme == theme,
                            onClick = { vm.setBoardTheme(theme) },
                            label = { Text(theme.label) }
                        )
                    }
                }
                ToggleRow("Sound Effects", settings.soundEnabled) { enabled ->
                    vm.updateSettings { it.copy(soundEnabled = enabled) }
                }
                ToggleRow("Haptic Feedback", settings.hapticsEnabled) { enabled ->
                    vm.updateSettings { it.copy(hapticsEnabled = enabled) }
                }
                ToggleRow("Board Coordinates", settings.showCoordinates) { enabled ->
                    vm.updateSettings { it.copy(showCoordinates = enabled) }
                }
            }
        }

        // Optional Syzygy Tablebase Folder
        Card(
            colors = CardDefaults.cardColors(containerColor = ArchonColors.Surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ArchonColors.SurfaceBorder, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Optional Syzygy Tablebases", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = syzygyInput,
                    onValueChange = { syzygyInput = it },
                    placeholder = { Text("/sdcard/syzygy", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { syzygyTreePicker.launch(null) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Folder", fontSize = 12.sp)
                    }
                    Button(
                        onClick = { vm.setSyzygyFolderPath(syzygyInput) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Apply Path", fontSize = 12.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
