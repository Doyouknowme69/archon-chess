package com.archon.chess.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archon.chess.mistakes.MistakeFilter
import com.archon.chess.mistakes.MistakeTimeFormatter
import com.archon.chess.mistakes.TimeTroubleTag
import com.archon.chess.ui.AppTab
import com.archon.chess.ui.ArchonViewModel
import com.archon.chess.ui.board.GlassCard
import com.archon.chess.ui.theme.ArchonColors

@Composable
fun YourMistakesScreen(vm: ArchonViewModel) {
    val context = LocalContext.current
    val mistakes by vm.userMistakes.collectAsState()
    var activeFilter by remember { mutableStateOf(MistakeFilter.ALL) }

    val filtered = remember(mistakes, activeFilter) {
        MistakeTimeFormatter.filterMistakes(mistakes, activeFilter)
    }
    val insights = remember(mistakes) { MistakeTimeFormatter.summarizeInsights(mistakes) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(ArchonColors.Bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { vm.selectTab(AppTab.HOME) }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = ArchonColors.TextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Your Mistakes", style = MaterialTheme.typography.headlineSmall)
                    Text("Local timezone timestamps & clock pressure analytics", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Insights Summary Card
        item {
            GlassCard(accentBorder = ArchonColors.Gold.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(insights.headline, style = MaterialTheme.typography.titleMedium, color = ArchonColors.Gold)
                    Text(insights.subline, style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { vm.selectTab(AppTab.BRAIN) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                        ) {
                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Games", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = {
                                vm.buildMistakeShareIntent()?.let { intent ->
                                    context.startActivity(Intent.createChooser(intent, "Export Mistakes PGN"))
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PGN", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Filter chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MistakeFilter.entries) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label, fontSize = 11.5.sp) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (mistakes.isEmpty()) "No synced mistakes yet. Tap Sync Games to pull Lichess or Chess.com games."
                        else "No mistakes match the '${activeFilter.label}' filter.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { m ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "vs ${m.opponent} • ${m.platform} ${m.timeClass}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (m.solved) {
                                Icon(Icons.Rounded.CheckCircle, "Drilled", tint = ArchonColors.Emerald, modifier = Modifier.size(16.dp))
                            }
                        }

                        // Exact local timezone date & time + clock pressure badge
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                MistakeTimeFormatter.formatLocalDateTime(m.playedAtMs),
                                style = MaterialTheme.typography.labelSmall
                            )
                            if (m.remainingClockSec != null) {
                                val clockColor = when (m.timeTroubleTag) {
                                    TimeTroubleTag.PANIC -> ArchonColors.Danger
                                    TimeTroubleTag.TIME_TROUBLE -> ArchonColors.Gold
                                    TimeTroubleTag.NORMAL -> ArchonColors.TextMuted
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(clockColor.copy(alpha = 0.14f))
                                        .border(1.dp, clockColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Rounded.Timer, null, tint = clockColor, modifier = Modifier.size(11.dp))
                                    Text(
                                        "${m.remainingClockSec}s${if (m.timeTroubleTag != TimeTroubleTag.NORMAL) " • ${if (m.timeTroubleTag == TimeTroubleTag.PANIC) "Panic" else "Low"}" else ""}",
                                        fontSize = 10.sp,
                                        color = clockColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Played ${m.playedSan} (−${m.cpDrop} cp) → Best ${m.bestSan}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ArchonColors.TextPrimary
                                )
                                Text(
                                    listOfNotNull(m.phase, m.eco.takeIf { it.isNotBlank() }, m.openingName.takeIf { it.isNotBlank() }, m.motif.takeIf { it.isNotBlank() }).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { vm.drillUserMistake(m) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ArchonColors.Emerald, contentColor = Color(0xFF071E13))
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Drill Now", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}
